package app.tune.storage

import android.os.StatFs
import androidx.compose.runtime.Immutable
import app.tune.data.Song
import java.io.File
import java.util.Locale

private const val DAY_MS = 24L * 60 * 60 * 1000
private const val STALE_AFTER_MS = 30 * DAY_MS

@Immutable
data class SongSize(val song: Song, val bytes: Long)

/** How much the library takes, and the songs that could go to free some of it. */
@Immutable
data class StorageReport(val usedBytes: Long, val freeBytes: Long, val totalBytes: Long, val stale: List<SongSize>) {

    companion object {
        /**
         * Songs not played for a month count as stale, the biggest first. Favorites and songs
         * added recently never do: they were kept or got here on purpose.
         */
        fun of(songs: List<Song>, musicDir: File, now: Long = System.currentTimeMillis()): StorageReport {
            val sizes = songs.map { song ->
                val artwork = song.artworkPath?.let { File(it).length() } ?: 0
                SongSize(song, File(song.filePath).length() + artwork)
            }
            val cutoff = now - STALE_AFTER_MS
            val stale = sizes
                .filter { (song) -> !song.isFavorite && song.addedAt < cutoff && (song.lastPlayedAt ?: 0) < cutoff }
                .sortedByDescending { it.bytes }
            val disk = StatFs(musicDir.apply { mkdirs() }.absolutePath)
            return StorageReport(sizes.sumOf { it.bytes }, disk.availableBytes, disk.totalBytes, stale)
        }
    }
}

/** "340 МБ", "1,2 ГБ". */
fun formatBytes(bytes: Long): String {
    val mb = bytes / 1_048_576.0
    return when {
        mb < 1 -> "меньше 1 МБ"
        mb < 1024 -> "${mb.toInt()} МБ"
        else -> String.format(Locale.forLanguageTag("ru"), "%.1f ГБ", mb / 1024)
    }
}
