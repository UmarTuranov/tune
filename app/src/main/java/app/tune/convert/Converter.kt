package app.tune.convert

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import app.tune.analytics.Analytics
import app.tune.data.Song
import app.tune.data.TuneDao
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**------------------------------------------------------------------------------------------------
 * Models
 *-----------------------------------------------------------------------------------------------*/

enum class AudioFormat(val extension: String, val label: String) {
    M4A("m4a", "AAC"),
    MP3("mp3", "MP3"),
    OPUS("opus", "Opus");

    val analyticsName: String get() = name.lowercase()
}

sealed interface ConversionStage {
    data object Preparing : ConversionStage
    data class Downloading(val progress: Float, val etaSeconds: Long) : ConversionStage
    data object Converting : ConversionStage
    data class Done(val songId: Long, val alreadyExisted: Boolean) : ConversionStage
    data class Failed(val message: String) : ConversionStage
}

@Immutable
data class ConversionTask(
    val id: String,
    val url: String,
    val format: AudioFormat,
    val title: String? = null,
    val artist: String? = null,
    val thumbnailUrl: String? = null,
    val stage: ConversionStage = ConversionStage.Preparing
) {
    val isActive: Boolean
        get() = stage !is ConversionStage.Done && stage !is ConversionStage.Failed
}

/**------------------------------------------------------------------------------------------------
 * Converter
 *-----------------------------------------------------------------------------------------------*/

/**
 * Turns a video link into a song in the library: yt-dlp downloads the audio, FFmpeg converts it.
 * Each conversion runs in a [ConversionWorker]; this class keeps the tasks the UI shows.
 */
class Converter(
    private val context: Context,
    private val dao: TuneDao,
    private val scope: CoroutineScope
) {

    private val musicDir = File(context.filesDir, "music").apply { mkdirs() }

    /**
     * yt-dlp keeps YouTube's player code and solved challenges here. Without it every run
     * downloads the player again and re-solves it in QuickJS, some 20 s on a phone.
     */
    val ytDlpCacheDir: String = File(context.cacheDir, "yt-dlp").absolutePath
    private val engineMutex = Mutex()
    private var engineReady = false

    private val _tasks = MutableStateFlow<List<ConversionTask>>(emptyList())
    val tasks: StateFlow<List<ConversionTask>> = _tasks.asStateFlow()

    /** Unpacks Python, yt-dlp and FFmpeg, then refreshes yt-dlp once a day: YouTube breaks old versions. */
    fun warmUp() {
        scope.launch(Dispatchers.IO) { runCatching { ensureEngine() } }
    }

    fun convert(url: String, format: AudioFormat) {
        val task = ConversionTask(id = UUID.randomUUID().toString(), url = url, format = format)
        _tasks.update { listOf(task) + it }
        ConversionWorker.enqueue(context, task)
    }

    /** A failure may be YouTube outrunning yt-dlp: with a newer one installed, try once more. */
    private suspend fun runUpdatingOnFailure(task: ConversionTask) {
        try {
            run(task)
        } catch (error: Exception) {
            if (error is CancellationException || !error.mayBeOutdatedEngine()) throw error
            val updated = engineMutex.withLock { updateYtDlp() }
            if (!updated) throw error
            currentCoroutineContext().ensureActive()
            run(task)
        }
    }

    fun cancel(taskId: String) {
        ConversionWorker.cancel(context, taskId)
        YoutubeDL.getInstance().destroyProcessById(taskId)
        dismiss(taskId)
    }

    /**
     * Called by [ConversionWorker]; returns the finished task, or null if the user dismissed it.
     * yt-dlp blocks its thread, so on cancellation its process is killed rather than waited for.
     */
    suspend fun perform(taskId: String, url: String, format: AudioFormat): ConversionTask? {
        // After the system killed the app, WorkManager restarts the work with an empty task list.
        if (_tasks.value.none { it.id == taskId }) {
            _tasks.update { listOf(ConversionTask(id = taskId, url = url, format = format)) + it }
        }
        val startedAt = SystemClock.elapsedRealtime()
        supervisorScope {
            val task = ConversionTask(id = taskId, url = url, format = format)
            val work = async(Dispatchers.IO) { runUpdatingOnFailure(task) }
            try {
                work.await()
                val done = _tasks.value.firstOrNull { it.id == taskId }?.stage as? ConversionStage.Done
                if (done != null) {
                    val seconds = (SystemClock.elapsedRealtime() - startedAt) / 1000
                    Analytics.saveFinished(format.analyticsName, seconds, done.alreadyExisted)
                }
            } catch (cancelled: CancellationException) {
                YoutubeDL.getInstance().destroyProcessById(taskId)
                dismiss(taskId)
                throw cancelled
            } catch (error: Exception) {
                Analytics.saveFailed(format.analyticsName, error.javaClass.simpleName)
                updateTask(taskId) { copy(stage = ConversionStage.Failed(error.readableMessage())) }
            }
        }
        return _tasks.value.firstOrNull { it.id == taskId }
    }

    fun dismiss(taskId: String) {
        _tasks.update { tasks -> tasks.filterNot { it.id == taskId } }
    }

    fun clearFinished() {
        _tasks.update { tasks -> tasks.filter { it.isActive } }
    }

    /**
     * Runs [block] with the fast YouTube client, then once more with yt-dlp's own choice of
     * clients if that fails. A cancelled caller, whose process was killed, does not retry.
     */
    suspend fun <T> withFastClient(block: suspend (extractorArgs: String?) -> T): T =
        try {
            block(FAST_YOUTUBE_CLIENT)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            currentCoroutineContext().ensureActive()
            block(null)
        }

    private fun YoutubeDLRequest.withClient(extractorArgs: String?): YoutubeDLRequest = apply {
        addOption("--cache-dir", ytDlpCacheDir)
        extractorArgs?.let { addOption("--extractor-args", it) }
    }

    private suspend fun run(task: ConversionTask) {
        ensureEngine()
        engineMutex.withLock { refreshYtDlpIfStale() }
        val ytdl = YoutubeDL.getInstance()

        val info = withFastClient { args ->
            ytdl.getInfo(YoutubeDLRequest(task.url).addOption("--no-playlist").withClient(args))
        }
        val sourceId = info.id ?: task.url
        val metadata = TrackMetadata.parse(rawTitle = info.title ?: info.fulltitle.orEmpty(), uploader = info.uploader)
        updateTask(task.id) {
            copy(title = metadata.title, artist = metadata.artist, thumbnailUrl = info.thumbnail)
        }

        dao.findBySource(sourceId)?.takeIf { File(it.filePath).exists() }?.let { existing ->
            updateTask(task.id) { copy(stage = ConversionStage.Done(existing.id, alreadyExisted = true)) }
            return
        }

        // A run killed midway leaves its download and a half-converted file behind; yt-dlp
        // would take those as done and fail. No song points at them, so start clean.
        musicDir.listFiles { file -> file.name.startsWith("$sourceId.") }?.forEach { it.delete() }

        updateTask(task.id) { copy(stage = ConversionStage.Downloading(0f, -1)) }
        withFastClient { args -> download(task, args) }

        val audio = File(musicDir, "$sourceId.${task.format.extension}")
        check(audio.exists()) { "Файл не создан" }
        val artwork = File(musicDir, "$sourceId.jpg").takeIf { it.exists() }

        val songId = dao.insertSong(
            Song(
                sourceId = sourceId,
                title = metadata.title,
                artist = metadata.artist,
                durationMs = info.duration * 1000L,
                filePath = audio.absolutePath,
                artworkPath = artwork?.absolutePath
            )
        )
        updateTask(task.id) { copy(stage = ConversionStage.Done(songId, alreadyExisted = false)) }
    }

    private fun download(task: ConversionTask, extractorArgs: String?) {
        val request = YoutubeDLRequest(task.url).apply {
            addOption("--no-playlist")
            withClient(extractorArgs)
            addOption("--no-mtime")
            addOption("-f", "bestaudio/best")
            addOption("-x")
            addOption("--audio-format", task.format.extension)
            addOption("--audio-quality", "0")
            addOption("--write-thumbnail")
            addOption("--convert-thumbnails", "jpg")
            addOption("-o", "${musicDir.absolutePath}/%(id)s.%(ext)s")
            addOption("--newline")
            addOption("--progress-template", PROGRESS_TEMPLATE)
        }
        YoutubeDL.getInstance().execute(request, task.id) { _, _, line ->
            val stage = when {
                // Only the audio step: yt-dlp now converts the cover before the download even starts.
                line.contains("[ExtractAudio]") -> ConversionStage.Converting
                else -> parseProgress(line) ?: return@execute
            }
            updateTask(task.id) { if (this.stage is ConversionStage.Converting) this else copy(stage = stage) }
        }
    }

    suspend fun ensureEngine() = engineMutex.withLock {
        if (engineReady) return@withLock
        withContext(Dispatchers.IO) {
            YoutubeDL.getInstance().init(context)
            FFmpeg.getInstance().init(context)
            engineReady = true
            refreshYtDlpIfStale()
        }
    }

    /**
     * Keeps yt-dlp fresh: YouTube breaks old versions within weeks, and the one bundled in
     * the app is months old. A failed check (no network yet) is tried again soon, not tomorrow.
     */
    private fun refreshYtDlpIfStale() {
        val prefs = context.getSharedPreferences("engine", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_UPDATE, 0) < UPDATE_INTERVAL_MS) return
        if (now - prefs.getLong(KEY_LAST_ATTEMPT, 0) < RETRY_INTERVAL_MS) return
        updateYtDlp()
    }

    /** True when a newer yt-dlp was installed. */
    private fun updateYtDlp(): Boolean {
        val prefs = context.getSharedPreferences("engine", Context.MODE_PRIVATE)
        prefs.edit().putLong(KEY_LAST_ATTEMPT, System.currentTimeMillis()).apply()
        return runCatching { YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel._STABLE) }
            .onSuccess { prefs.edit().putLong(KEY_LAST_UPDATE, System.currentTimeMillis()).apply() }
            .getOrNull() == YoutubeDL.UpdateStatus.DONE
    }

    /**
     * Reads our own progress template. The library's parser expects yt-dlp's human text
     * with "ETA mm:ss" and stays at 0% whenever a yt-dlp update rewords that line.
     */
    private fun parseProgress(line: String): ConversionStage.Downloading? {
        val fields = line.substringAfter("$PROGRESS_MARK ", "").split(' ')
        if (fields.size < 4) return null
        val downloaded = fields[0].toDoubleOrNull() ?: return null
        val total = fields[1].toDoubleOrNull() ?: fields[2].toDoubleOrNull() ?: return null
        if (total <= 0) return null
        val eta = fields[3].toDoubleOrNull()?.toLong() ?: -1
        return ConversionStage.Downloading((downloaded / total).toFloat().coerceIn(0f, 1f), eta)
    }

    private fun updateTask(id: String, transform: ConversionTask.() -> ConversionTask) {
        _tasks.update { tasks -> tasks.map { if (it.id == id) it.transform() else it } }
    }

    /** Errors a newer yt-dlp can fix, unlike a private video or a missing network. */
    private fun Throwable.mayBeOutdatedEngine(): Boolean {
        val text = message.orEmpty()
        return listOf("Private video", "Unsupported URL", "Unable to resolve host", "network")
            .none { text.contains(it, ignoreCase = true) }
    }

    private fun Throwable.readableMessage(): String {
        val text = message.orEmpty()
        return when {
            text.contains("Unsupported URL", ignoreCase = true) -> "Ссылка не поддерживается"
            text.contains("Private video", ignoreCase = true) -> "Видео закрыто автором"
            text.contains("unavailable", ignoreCase = true) -> "Видео недоступно"
            text.contains("Unable to resolve host", ignoreCase = true) ||
                text.contains("network", ignoreCase = true) -> "Нет подключения к интернету"
            else -> text.lineSequence().lastOrNull { it.isNotBlank() }?.take(140) ?: "Не удалось конвертировать"
        }
    }

    private companion object {
        const val PROGRESS_MARK = "TUNE_PROGRESS"
        const val PROGRESS_TEMPLATE = "download:$PROGRESS_MARK %(progress.downloaded_bytes)s " +
            "%(progress.total_bytes)s %(progress.total_bytes_estimate)s %(progress.eta)s"
        const val KEY_LAST_UPDATE = "ytdlp_last_update"

        /**
         * The visionOS client hands out audio links that need no player code, so yt-dlp
         * skips downloading it and solving its challenge in QuickJS: ~4 s instead of ~25.
         */
        const val FAST_YOUTUBE_CLIENT = "youtube:player_client=visionos;player_skip=js"
        const val UPDATE_INTERVAL_MS = 24 * 60 * 60 * 1000L
        const val KEY_LAST_ATTEMPT = "ytdlp_last_attempt"
        const val RETRY_INTERVAL_MS = 15 * 60 * 1000L
    }
}

/** Pulls the first web link out of shared text such as "Look at this https://youtu.be/…". */
fun extractUrl(text: String): String? =
    Regex("""https?://\S+""").find(text)?.value?.trimEnd('.', ',', ')', ']')
