package app.tune.share

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.tune.MainActivity
import app.tune.data.Song
import app.tune.storage.AudioTagger
import app.tune.storage.mimeType
import app.tune.storage.readableName
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SHARE_DIR = "share"

/** Sends "Title — Artist" and the short YouTube link through the system share sheet. */
fun shareYouTubeLink(context: Context, title: String, artist: String, videoId: String) {
    val text = "$title — $artist\nhttps://youtu.be/$videoId"
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text)
    // Tune takes shared YouTube links itself; offering it here would just save the song.
    val chooser = Intent.createChooser(send, "Поделиться ссылкой")
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

/**
 * Sends the song file itself. Files are stored under their YouTube id, so a tagged copy
 * named "Artist - Title" goes out instead; the previous copies are cleared first.
 * Returns false when the file is gone.
 */
suspend fun shareAudioFile(context: Context, song: Song): Boolean {
    val source = File(song.filePath)
    if (!source.exists()) return false
    val copy = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, SHARE_DIR).apply {
            deleteRecursively()
            mkdirs()
        }
        val target = File(dir, "${readableName(song)}.${source.extension}")
        // Tagged, a messenger shows the title, artist and cover instead of a bare file.
        if (!AudioTagger(context).tag(song, source, target)) source.copyTo(target, overwrite = true)
        target
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
    val send = Intent(Intent.ACTION_SEND)
        .setType(mimeType(source.extension))
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val chooser = Intent.createChooser(send, "Поделиться песней")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(chooser)
    return true
}
