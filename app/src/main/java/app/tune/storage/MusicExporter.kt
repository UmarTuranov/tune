package app.tune.storage

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import app.tune.analytics.Analytics
import app.tune.convert.Converter
import app.tune.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "MusicExporter"
private const val FOLDER = "Tune"
private val unsafeFileChars = Regex("""[\\/:*?"<>|\n\r\t]""")

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val done: Int, val total: Int) : ExportState
    data class Finished(val saved: Int, val skipped: Int, val failed: Int) : ExportState
}

/**
 * Copies songs into Music/Tune, where every player and file manager sees them and where
 * they outlive Tune itself. A file of the same name already there is left alone.
 */
class MusicExporter(
    private val context: Context,
    private val converter: Converter,
    private val scope: CoroutineScope
) {

    private val tagger = AudioTagger(context)
    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state.asStateFlow()

    /** Android 8 and 9 need the storage permission to write to Music; newer ones do not. */
    val needsPermission: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED

    fun export(songs: List<Song>) {
        if (_state.value is ExportState.Running || songs.isEmpty()) return
        _state.value = ExportState.Running(0, songs.size)
        scope.launch(Dispatchers.IO) {
            // FFmpeg lives in the unpacked engine.
            runCatching { converter.ensureEngine() }
            var saved = 0
            var skipped = 0
            var failed = 0
            songs.forEachIndexed { index, song ->
                when (runCatching { exportOne(song) }.onFailure { Log.w(TAG, "Export failed", it) }.getOrNull()) {
                    true -> saved++
                    false -> skipped++
                    null -> failed++
                }
                _state.value = ExportState.Running(index + 1, songs.size)
            }
            Analytics.exportToMusic(saved, failed)
            _state.value = ExportState.Finished(saved, skipped, failed)
        }
    }

    fun acknowledge() {
        if (_state.value is ExportState.Finished) _state.value = ExportState.Idle
    }

    /** True when written, false when it was already there; throws when it could not be. */
    private fun exportOne(song: Song): Boolean {
        val source = File(song.filePath)
        check(source.exists()) { "No file for ${song.id}" }
        val name = "${readableName(song)}.${source.extension}"
        if (alreadyExported(name)) return false
        val tagged = File(context.cacheDir, "export.${source.extension}")
        val file = if (tagger.tag(song, source, tagged)) tagged else source
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) writeToMediaStore(file, name, song)
            else writeToFolder(file, name)
        } finally {
            tagged.delete()
        }
        return true
    }

    private fun alreadyExported(name: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return File(legacyFolder(), name).exists()
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} = ? AND ${MediaStore.Audio.Media.DISPLAY_NAME} = ?"
        val args = arrayOf("${Environment.DIRECTORY_MUSIC}/$FOLDER/", name)
        return context.contentResolver.query(collection(), projection, selection, args, null)
            ?.use { it.count > 0 } == true
    }

    private fun writeToMediaStore(file: File, name: String, song: Song) {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.TITLE, song.title)
            put(MediaStore.Audio.Media.ARTIST, song.artist)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType(file.extension))
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$FOLDER")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = checkNotNull(resolver.insert(collection(), values)) { "MediaStore refused $name" }
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
    }

    private fun writeToFolder(file: File, name: String) {
        val target = File(legacyFolder().apply { mkdirs() }, name)
        file.copyTo(target)
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
    }

    private fun collection() = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    @Suppress("DEPRECATION")
    private fun legacyFolder() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), FOLDER)
}

/** "Artist - Title", safe as a file name everywhere. */
fun readableName(song: Song): String {
    val name = if (song.artist.isBlank()) song.title else "${song.artist} - ${song.title}"
    return name.replace(unsafeFileChars, " ").trim().take(120).ifBlank { song.sourceId }
}

fun mimeType(extension: String): String = when (extension.lowercase()) {
    "mp3" -> "audio/mpeg"
    "m4a" -> "audio/mp4"
    "opus", "ogg" -> "audio/ogg"
    else -> "audio/*"
}
