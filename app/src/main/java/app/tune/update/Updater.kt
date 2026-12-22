package app.tune.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import app.tune.BuildConfig
import app.tune.analytics.Analytics
import app.tune.isAppVisible
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**------------------------------------------------------------------------------------------------
 * Models
 *-----------------------------------------------------------------------------------------------*/

@Immutable
data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class ReadyToInstall(val release: Release, val apk: File) : UpdateState
    data class Failed(val release: Release, val message: String) : UpdateState
}

/**------------------------------------------------------------------------------------------------
 * Updater
 *-----------------------------------------------------------------------------------------------*/

/**
 * Updates the app from GitHub Releases: a newer tag than the installed version
 * with an APK built for this phone's CPU is offered, downloaded and handed to the system installer.
 */
class Updater(
    private val context: Context,
    private val notifications: UpdateNotifications,
    private val scope: CoroutineScope
) {

    private val updatesDir = File(context.cacheDir, "updates")
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private var awaitingInstallPermission = false
    private var installWhenReady = false

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** [force] ignores a skipped version; [onResult] gets a short message when there is nothing to offer. */
    fun check(force: Boolean = false, onResult: (String) -> Unit = {}) {
        scope.launch {
            val release = runCatching { withContext(Dispatchers.IO) { fetchLatest() } }.getOrElse { error ->
                Log.w(TAG, "Update check failed", error)
                onResult("Не удалось проверить обновления")
                return@launch
            }
            if (release == null || compareVersions(release.version, BuildConfig.VERSION_NAME) <= 0) {
                clearOldDownloads()
                onResult("У вас последняя версия")
                return@launch
            }
            val skipped = prefs.getString(KEY_SKIPPED, null) == release.version
            // A check on every launch must not wipe out a download in progress or its error.
            if (_state.value !is UpdateState.Idle) return@launch
            // Downloaded in the background while the app was closed: straight to installing.
            val apk = apkFile(release).takeIf { it.length() == release.apkSize }
            when {
                apk != null -> {
                    _state.value = UpdateState.ReadyToInstall(release, apk)
                    if (installWhenReady) install()
                }
                force || !skipped -> _state.value = UpdateState.Available(release)
            }
        }
    }

    /** Hides the offer until the next launch. */
    fun later() {
        UpdateWorker.cancel(context)
        _state.value = UpdateState.Idle
    }

    /** Never offers this version again; a newer one will still show up. */
    fun skip() {
        val release = (_state.value as? UpdateState.Available)?.release
        if (release != null) prefs.edit().putString(KEY_SKIPPED, release.version).apply()
        UpdateWorker.cancel(context)
        _state.value = UpdateState.Idle
    }

    fun download() {
        val release = when (val current = _state.value) {
            is UpdateState.Available -> current.release
            is UpdateState.Failed -> current.release
            else -> return
        }
        _state.value = UpdateState.Downloading(release, 0f)
        Analytics.updateDownload(release.version)
        notifications.dismiss()
        UpdateWorker.enqueue(context, release)
    }

    /**
     * The download itself, run by [UpdateWorker] so it survives leaving the app. Returns
     * the APK, or null when it failed; installs right away if Tune is on screen.
     */
    suspend fun perform(release: Release): File? {
        _state.value = UpdateState.Downloading(release, 0f)
        val apk = try {
            withContext(Dispatchers.IO) { downloadApk(release) }
        } catch (error: CancellationException) {
            // "Cancel" in the notification: the sheet should not stay stuck on downloading.
            if (_state.value is UpdateState.Downloading) _state.value = UpdateState.Idle
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Update download failed", error)
            Analytics.updateFailed(release.version)
            _state.value = UpdateState.Failed(release, "Не удалось скачать обновление. Проверьте интернет")
            return null
        }
        _state.value = UpdateState.ReadyToInstall(release, apk)
        // From the background Android would block the installer screen; the notification takes over.
        if (isAppVisible()) withContext(Dispatchers.Main) { install() }
        return apk
    }

    /**
     * "Tap to install" on the notification. A cold start has no state yet, so the install
     * waits for the launch [check] to find the downloaded APK.
     */
    fun installFromNotification() {
        if (_state.value is UpdateState.ReadyToInstall) install() else installWhenReady = true
    }

    /** Opens the system installer; Android asks once to allow installs from this app. */
    fun install() {
        val apk = (_state.value as? UpdateState.ReadyToInstall)?.apk ?: return
        installWhenReady = false
        notifications.dismiss()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            awaitingInstallPermission = true
            context.startActivity(settings)
            return
        }
        (_state.value as? UpdateState.ReadyToInstall)?.let { Analytics.updateInstall(it.release.version) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Called when the app comes back: continues only if we sent the user to grant the permission. */
    fun resumeAfterPermission() {
        if (!awaitingInstallPermission) return
        awaitingInstallPermission = false
        install()
    }

    private fun fetchLatest(): Release? {
        val json = openConnection("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest")
            .inputStream.bufferedReader().use { JSONObject(it.readText()) }
        val assets = json.getJSONArray("assets")
        val abi = Build.SUPPORTED_ABIS.firstOrNull { abi ->
            (0 until assets.length()).any { assets.getJSONObject(it).getString("name").contains(abi) }
        } ?: return null
        val asset = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .first { it.getString("name").contains(abi) && it.getString("name").endsWith(".apk") }
        return Release(
            version = json.getString("tag_name").removePrefix("v"),
            notes = json.optString("body").trim(),
            apkUrl = asset.getString("browser_download_url"),
            apkSize = asset.getLong("size")
        )
    }

    /**
     * A 66 MB file over a phone connection stalls now and then. An interrupted download
     * resumes where it stopped (HTTP Range) and only gives up after a few tries in a row
     * that brought no new bytes.
     */
    private suspend fun downloadApk(release: Release): File {
        updatesDir.mkdirs()
        val target = apkFile(release)
        if (target.length() == release.apkSize) return target

        val partial = File(updatesDir, "${target.name}.part")
        if (partial.length() > release.apkSize) partial.delete()
        var failedTries = 0
        while (partial.length() < release.apkSize) {
            val before = partial.length()
            try {
                appendFromServer(release, partial)
            } catch (error: IOException) {
                if (partial.length() > before) failedTries = 0
                if (++failedTries >= MAX_FAILED_TRIES) throw error
                Log.w(TAG, "Update download interrupted at ${partial.length()} bytes, resuming", error)
                delay(RETRY_DELAY_MS * failedTries)
            }
        }
        check(partial.length() == release.apkSize) { "Incomplete download" }
        check(partial.renameTo(target)) { "Could not save the update" }
        return target
    }

    private fun appendFromServer(release: Release, partial: File) {
        val offset = partial.length()
        val connection = openConnection(release.apkUrl, accept = "application/octet-stream")
        if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
        // A server that ignores Range sends the whole file again: start over then.
        val append = offset > 0 && connection.responseCode == HttpURLConnection.HTTP_PARTIAL
        connection.inputStream.use { input ->
            FileOutputStream(partial, append).use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER)
                var copied = if (append) offset else 0L
                var lastReported = -1f
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    val progress = (copied.toFloat() / release.apkSize).coerceAtMost(1f)
                    if (progress - lastReported >= 0.01f) {
                        lastReported = progress
                        _state.value = UpdateState.Downloading(release, progress)
                    }
                }
            }
        }
    }

    private fun apkFile(release: Release) = File(updatesDir, "tune-${release.version}.apk")

    private fun clearOldDownloads() {
        updatesDir.listFiles()?.forEach { it.delete() }
    }

    private fun openConnection(url: String, accept: String = "application/vnd.github+json"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "Tune-Android")
        }

    private companion object {
        const val TAG = "TuneUpdater"
        const val KEY_SKIPPED = "skipped_version"
        const val DEFAULT_BUFFER = 64 * 1024
        const val MAX_FAILED_TRIES = 5
        const val RETRY_DELAY_MS = 2_000L
    }
}

/** Compares "1.10.2" with "1.9" numerically, part by part. */
fun compareVersions(a: String, b: String): Int {
    val left = a.split('.').map { it.toIntOrNull() ?: 0 }
    val right = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(left.size, right.size)) {
        val diff = left.getOrElse(i) { 0 } - right.getOrElse(i) { 0 }
        if (diff != 0) return diff
    }
    return 0
}
