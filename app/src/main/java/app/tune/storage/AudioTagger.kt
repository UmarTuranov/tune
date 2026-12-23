package app.tune.storage

import android.content.Context
import android.util.Log
import app.tune.data.Song
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "AudioTagger"
private const val TIMEOUT_SECONDS = 60L

/**
 * Writes the title, artist and cover into a copy of the song, using the FFmpeg that ships
 * for yt-dlp. Downloads carry no tags, so without this other players would show only the
 * file name. Ogg (Opus) cannot hold a cover this way and gets the text tags only.
 */
class AudioTagger(private val context: Context) {

    /** Returns false when FFmpeg is missing or fails; the caller then copies the file as is. */
    fun tag(song: Song, source: File, target: File): Boolean {
        val ffmpeg = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (!ffmpeg.exists()) return false
        val cover = song.artworkPath?.let(::File)?.takeIf { it.exists() && source.extension != "opus" }
        val command = buildList {
            add(ffmpeg.absolutePath)
            addAll(listOf("-hide_banner", "-nostdin", "-y", "-i", source.absolutePath))
            if (cover != null) addAll(listOf("-i", cover.absolutePath, "-map", "0:a", "-map", "1"))
            addAll(listOf("-c", "copy"))
            if (cover != null) addAll(listOf("-disposition:v:0", "attached_pic"))
            if (source.extension == "mp3") addAll(listOf("-id3v2_version", "3"))
            addAll(listOf("-metadata", "title=${song.title}", "-metadata", "artist=${song.artist}"))
            add(target.absolutePath)
        }
        return runCatching {
            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .apply { environment()["LD_LIBRARY_PATH"] = libraryPath() }
                .start()
            // FFmpeg blocks once its output pipe fills, so it has to be drained.
            process.inputStream.bufferedReader().use { it.readText() }
            val finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) process.destroy()
            finished && process.exitValue() == 0 && target.length() > 0
        }.onFailure { Log.w(TAG, "Tagging failed", it) }.getOrDefault(false)
    }

    private fun libraryPath(): String {
        val packages = File(context.noBackupFilesDir, "youtubedl-android/packages")
        return listOf("python/usr/lib", "ffmpeg/usr/lib").joinToString(":") { File(packages, it).absolutePath }
    }
}
