package app.tune.widget

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File

/** The widget's copy of the player, kept by Glance for each placed widget. */
object WidgetState {

    private val TITLE = stringPreferencesKey("title")
    private val ARTIST = stringPreferencesKey("artist")
    private val ART = stringPreferencesKey("art")
    private val PLAYING = booleanPreferencesKey("playing")

    data class Shown(val title: String, val artist: String, val artPath: String?, val isPlaying: Boolean)

    fun write(prefs: MutablePreferences, snapshot: WidgetSnapshot?, art: File?) {
        prefs.clear()
        if (snapshot == null) return
        prefs[TITLE] = snapshot.title
        prefs[ARTIST] = snapshot.artist
        prefs[PLAYING] = snapshot.isPlaying
        art?.let { prefs[ART] = it.absolutePath }
    }

    /** Null while nothing is queued: the widget offers My wave then. */
    fun read(prefs: Preferences): Shown? {
        val title = prefs[TITLE] ?: return null
        return Shown(title, prefs[ARTIST].orEmpty(), prefs[ART], prefs[PLAYING] == true)
    }
}
