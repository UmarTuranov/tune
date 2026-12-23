package app.tune.storage

import android.content.Context
import android.util.Log
import app.tune.analytics.Analytics
import app.tune.convert.AudioFormat
import app.tune.convert.Converter
import app.tune.data.Playlist
import app.tune.data.Song
import app.tune.data.TuneDao
import app.tune.youtube.YouTubeTrack
import app.tune.youtube.isYouTubeVideoId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

private const val TAG = "LibraryRestorer"

/** What a backup would bring back, for the confirmation. */
data class RestorePlan(val backup: LibraryBackup, val toDownload: Int, val present: Int, val unavailable: Int)

/**
 * Brings a backup back: songs already here get their names and marks at once, missing
 * ones are downloaded again. Each downloaded song picks up its marks and playlist places
 * as it arrives, even after a restart: what is still to come waits in a small file.
 */
class LibraryRestorer(
    context: Context,
    private val dao: TuneDao,
    private val converter: Converter,
    private val scope: CoroutineScope
) {

    private val pendingFile = File(context.filesDir, "pending_restore.json")
    private val mutex = Mutex()

    /** Called once at launch: a restore cut short by a restart picks up the songs downloaded since. */
    fun watch() {
        scope.launch(Dispatchers.IO) {
            dao.observeSongs().collect { songs -> mutex.withLock { applyPending(songs) } }
        }
    }

    suspend fun plan(backup: LibraryBackup): RestorePlan {
        val library = dao.allSongs().mapTo(HashSet()) { it.sourceId }
        val missing = backup.songs.filter { it.sourceId !in library }
        val downloadable = missing.count { isYouTubeVideoId(it.sourceId) }
        return RestorePlan(backup, downloadable, backup.songs.size - missing.size, missing.size - downloadable)
    }

    fun start(plan: RestorePlan, format: AudioFormat) {
        scope.launch(Dispatchers.IO) {
            mutex.withLock {
                val pending = merge(readPending(), plan.backup)
                writePending(pending)
                createMissingPlaylists(pending.playlists)
                val songs = dao.allSongs()
                val library = songs.mapTo(HashSet()) { it.sourceId }
                val queued = converter.tasks.value.map { it.url }.toSet()
                plan.backup.songs
                    .filter { it.sourceId !in library && isYouTubeVideoId(it.sourceId) }
                    .map { YouTubeTrack.urlOf(it.sourceId) }
                    .filter { it !in queued }
                    .forEach { converter.convert(it, format) }
                applyPending(songs)
            }
            Analytics.restoreStarted(plan.backup.songs.size, plan.toDownload)
        }
    }

    private suspend fun createMissingPlaylists(playlists: List<BackupPlaylist>) {
        val existing = dao.allPlaylists().mapTo(HashSet()) { it.name }
        playlists.filter { it.name !in existing }.forEach {
            dao.insertPlaylist(Playlist(name = it.name, createdAt = it.createdAt))
        }
    }

    /** Applies what has arrived; what is complete leaves the pending file. */
    private suspend fun applyPending(songs: List<Song>) {
        val pending = readPending() ?: return
        val bySource = songs.associateBy { it.sourceId }
        val arrived = pending.songs.filter { it.sourceId in bySource }
        arrived.forEach { saved ->
            val song = bySource.getValue(saved.sourceId)
            dao.restoreSong(
                song.id, saved.title, saved.artist, saved.isFavorite, saved.playCount, saved.lastPlayedAt, saved.addedAt
            )
        }
        val playlists = dao.allPlaylists().associateBy { it.name }
        pending.playlists.forEach { saved ->
            val playlist = playlists[saved.name] ?: return@forEach
            val ordered = saved.sourceIds.mapNotNull { bySource[it]?.id }
            val current = dao.playlistSongIds(playlist.id)
            // Songs added by hand since stay, after the restored ones.
            val wanted = ordered + current.filterNot { it in ordered }
            if (wanted != current) dao.replacePlaylistSongs(playlist.id, wanted)
        }
        val left = LibraryBackup(
            songs = pending.songs - arrived.toSet(),
            playlists = pending.playlists.filterNot { playlist -> playlist.sourceIds.all { it in bySource } }
        )
        when {
            left.songs.isEmpty() && left.playlists.isEmpty() -> pendingFile.delete()
            left != pending -> writePending(left)
        }
    }

    private fun merge(current: LibraryBackup?, incoming: LibraryBackup): LibraryBackup {
        if (current == null) return incoming
        val incomingIds = incoming.songs.mapTo(HashSet()) { it.sourceId }
        val incomingNames = incoming.playlists.mapTo(HashSet()) { it.name }
        return LibraryBackup(
            songs = current.songs.filterNot { it.sourceId in incomingIds } + incoming.songs,
            playlists = current.playlists.filterNot { it.name in incomingNames } + incoming.playlists
        )
    }

    private fun readPending(): LibraryBackup? =
        pendingFile.takeIf { it.exists() }?.let { runCatching { LibraryBackup.parse(it.readText()) }.getOrNull() }

    private fun writePending(backup: LibraryBackup) {
        runCatching { pendingFile.writeText(backup.toJson()) }.onFailure { Log.w(TAG, "Could not save restore", it) }
    }
}
