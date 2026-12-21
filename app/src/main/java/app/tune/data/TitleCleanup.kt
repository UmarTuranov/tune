package app.tune.data

import android.content.Context
import app.tune.convert.TrackMetadata

/**
 * Re-tidies songs saved before the title parser learned new tricks. Runs once per
 * [VERSION]; raise it whenever [TrackMetadata] gets smarter.
 */
object TitleCleanup {

    private const val VERSION = 1
    private const val KEY_VERSION = "title_cleanup_version"

    suspend fun runOnce(context: Context, dao: TuneDao) {
        val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_VERSION, 0) >= VERSION) return
        dao.allSongs().forEach { song ->
            val tidy = TrackMetadata.tidy(song.title, song.artist)
            if (tidy.title != song.title || tidy.artist != song.artist) {
                dao.rename(song.id, tidy.title, tidy.artist)
            }
        }
        prefs.edit().putInt(KEY_VERSION, VERSION).apply()
    }
}
