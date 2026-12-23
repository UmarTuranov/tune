package app.tune.analytics

import android.content.Context
import androidx.core.os.bundleOf
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * What people do in Tune, sent to Firebase Analytics. Events carry counts, formats and
 * sources only: never song titles, search text or links.
 */
object Analytics {

    private var firebase: FirebaseAnalytics? = null

    fun init(context: Context) {
        firebase = FirebaseAnalytics.getInstance(context)
    }

    /**--------------------------------------------------------------------------------------------
     * Screens
     *-------------------------------------------------------------------------------------------*/

    fun screen(name: String) = log(
        FirebaseAnalytics.Event.SCREEN_VIEW,
        FirebaseAnalytics.Param.SCREEN_NAME to name,
        FirebaseAnalytics.Param.SCREEN_CLASS to name
    )

    /**--------------------------------------------------------------------------------------------
     * Playback
     *-------------------------------------------------------------------------------------------*/

    /** A saved song starts; [source] is where the tap came from (library, playlist, wave...). */
    fun playSaved(source: String, queueSize: Int, shuffle: Boolean) = log(
        "play_saved",
        "source" to source,
        "queue_size" to queueSize.toLong(),
        "shuffle" to shuffle.toString()
    )

    /** A song plays without being saved; [linkMs] is how long the stream link took. */
    fun streamStarted(linkMs: Long, cached: Boolean) = log(
        "stream_start",
        "link_ms" to linkMs,
        "cached" to cached.toString()
    )

    fun streamFailed() = log("stream_failed")

    /**--------------------------------------------------------------------------------------------
     * Saving songs
     *-------------------------------------------------------------------------------------------*/

    /** [via] is share (from YouTube), link (pasted), search, for_you, player or menu. */
    fun saveStarted(via: String, format: String) = log("song_save_start", "via" to via, "format" to format)

    fun saveFinished(format: String, seconds: Long, alreadySaved: Boolean) = log(
        "song_save_done",
        "format" to format,
        "seconds" to seconds,
        "already_saved" to alreadySaved.toString()
    )

    /** [reason] is the error type, not its message, which may hold a link. */
    fun saveFailed(format: String, reason: String) = log("song_save_failed", "format" to format, "reason" to reason)

    /**--------------------------------------------------------------------------------------------
     * Discovery
     *-------------------------------------------------------------------------------------------*/

    fun search(resultCount: Int) = log(FirebaseAnalytics.Event.SEARCH, "result_count" to resultCount.toLong())

    fun searchFailed() = log("search_failed")

    fun forYouRefreshed(count: Int) = log("for_you_refresh", "item_count" to count.toLong())

    fun forYouHidden() = log("for_you_hide")

    /**--------------------------------------------------------------------------------------------
     * Library
     *-------------------------------------------------------------------------------------------*/

    fun favorite(added: Boolean) = log(if (added) "favorite_add" else "favorite_remove")

    fun songDeleted() = log("song_delete")

    fun openInYouTube() = log("open_youtube")

    fun shareLink() = log("share_link")

    fun shareFile() = log("share_file")

    /** [length]: minutes, or end_of_song. */
    fun sleepTimer(length: String) = log("sleep_timer", "length" to length)

    /** [result]: synced, plain, missing or failed. */
    fun lyricsShown(result: String) = log("lyrics_show", "result" to result)

    /**--------------------------------------------------------------------------------------------
     * Storage
     *-------------------------------------------------------------------------------------------*/

    fun exportToMusic(saved: Int, failed: Int) = log(
        "export_music",
        "saved" to saved.toLong(),
        "failed" to failed.toLong()
    )

    /** [updated]: the last backup file was rewritten from the library's reminder. */
    fun backupCreated(songCount: Int, updated: Boolean) = log(
        "backup_create",
        "song_count" to songCount.toLong(),
        "kind" to if (updated) "update" else "new"
    )

    /** The backup went to the share sheet, e.g. for Telegram's Saved Messages. */
    fun backupSent(songCount: Int) = log("backup_send", "song_count" to songCount.toLong())

    fun restoreStarted(songCount: Int, downloads: Int) = log(
        "backup_restore",
        "song_count" to songCount.toLong(),
        "downloads" to downloads.toLong()
    )

    /** [fromIdea] marks a playlist saved from a suggested idea. */
    fun playlistCreated(songCount: Int, fromIdea: Boolean) = log(
        "playlist_create",
        "song_count" to songCount.toLong(),
        "from_idea" to fromIdea.toString()
    )

    fun librarySize(count: Int) {
        val bucket = when {
            count == 0 -> "0"
            count < 10 -> "1-9"
            count < 50 -> "10-49"
            count < 200 -> "50-199"
            else -> "200+"
        }
        firebase?.setUserProperty("library_size", bucket)
    }

    /**--------------------------------------------------------------------------------------------
     * Sound and updates
     *-------------------------------------------------------------------------------------------*/

    /** Settings are user properties, not events: a dragged slider would send one per step. */
    fun soundSettings(equalizerOn: Boolean, crossfadeSeconds: Int) {
        firebase?.setUserProperty("equalizer", if (equalizerOn) "on" else "off")
        firebase?.setUserProperty("crossfade_s", crossfadeSeconds.toString())
    }

    fun equalizerPreset(name: String) = log("equalizer_preset", "preset" to name)

    fun updateDownload(version: String) = log("update_download", "version" to version)

    fun updateInstall(version: String) = log("update_install", "version" to version)

    fun updateFailed(version: String) = log("update_failed", "version" to version)

    private fun log(event: String, vararg params: Pair<String, Any>) {
        firebase?.logEvent(event, bundleOf(*params))
    }
}
