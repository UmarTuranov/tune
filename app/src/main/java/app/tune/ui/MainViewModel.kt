package app.tune.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tune.TuneApp
import app.tune.analytics.Analytics
import app.tune.convert.AudioFormat
import app.tune.convert.extractUrl
import app.tune.data.Playlist
import app.tune.data.PlaylistSummary
import app.tune.data.Song
import app.tune.lyrics.Lyrics
import app.tune.player.NowPlaying
import app.tune.share.shareBackup
import app.tune.storage.BackupNudge
import app.tune.storage.BackupRecord
import app.tune.storage.LibraryBackup
import app.tune.storage.RestorePlan
import app.tune.storage.StorageReport
import app.tune.ui.components.songCountLabel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TuneApp
    private val dao = app.database.dao()

    val converter = app.converter
    val player = app.player
    val sound = app.sound
    val recommender = app.recommender
    val search = app.search
    val preview = app.preview
    val updater = app.updater
    val exporter = app.exporter
    val sleepTimer = app.sleepTimer

    /** The text for the player; [durationMs] tells same-named songs apart, 0 when unknown. */
    suspend fun lyricsFor(song: NowPlaying, durationMs: Long): Lyrics? {
        val result = runCatching { app.lyrics.load(song.mediaId, song.title, song.artist, durationMs) }
        Analytics.lyricsShown(
            when {
                result.isFailure -> "failed"
                result.getOrNull() == null -> "missing"
                result.getOrNull()?.synced == true -> "synced"
                else -> "plain"
            }
        )
        return result.getOrThrow()
    }

    /**--------------------------------------------------------------------------------------------
     * Library
     *-------------------------------------------------------------------------------------------*/

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val songs: StateFlow<List<Song>> = dao.observeSongs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val visibleSongs: StateFlow<List<Song>> = combine(songs, _query) { songs, query ->
        if (query.isBlank()) songs
        else songs.filter { it.title.contains(query, true) || it.artist.contains(query, true) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val playlists: StateFlow<List<PlaylistSummary>> = dao.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setQuery(value: String) {
        _query.value = value
    }

    fun playlistSongs(playlistId: Long): Flow<List<Song>> = dao.observePlaylistSongs(playlistId)

    fun toggleFavorite(song: Song) {
        Analytics.favorite(added = !song.isFavorite)
        io { dao.setFavorite(song.id, !song.isFavorite) }
    }

    fun rename(song: Song, title: String, artist: String) = io { dao.rename(song.id, title.trim(), artist.trim()) }

    fun delete(song: Song) {
        Analytics.songDeleted()
        player.remove(song.id)
        io {
            dao.deleteSong(song.id)
            File(song.filePath).delete()
            song.artworkPath?.let { File(it).delete() }
        }
    }

    fun deleteAll(songs: List<Song>) = songs.forEach(::delete)

    suspend fun storageReport(): StorageReport = withContext(Dispatchers.IO) {
        StorageReport.of(dao.allSongs(), File(getApplication<Application>().filesDir, "music"))
    }

    /**--------------------------------------------------------------------------------------------
     * Playlists
     *-------------------------------------------------------------------------------------------*/

    fun createPlaylist(name: String, songIds: List<Long> = emptyList(), fromIdea: Boolean = false) = io {
        Analytics.playlistCreated(songIds.size, fromIdea)
        val id = dao.insertPlaylist(Playlist(name = name.trim()))
        if (songIds.isNotEmpty()) dao.appendToPlaylist(id, songIds)
    }

    fun renamePlaylist(id: Long, name: String) = io { dao.renamePlaylist(id, name.trim()) }

    fun deletePlaylist(id: Long) = io { dao.deletePlaylist(id) }

    fun addToPlaylist(playlistId: Long, songIds: List<Long>) = io { dao.appendToPlaylist(playlistId, songIds) }

    fun removeFromPlaylist(playlistId: Long, songId: Long) = io { dao.removeFromPlaylist(playlistId, songId) }

    /**--------------------------------------------------------------------------------------------
     * Converter
     *-------------------------------------------------------------------------------------------*/

    private val prefs = application.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _format = MutableStateFlow(
        AudioFormat.entries.firstOrNull { it.name == prefs.getString(KEY_FORMAT, null) } ?: AudioFormat.M4A
    )
    val format: StateFlow<AudioFormat> = _format.asStateFlow()

    fun setFormat(format: AudioFormat) {
        _format.value = format
        prefs.edit().putString(KEY_FORMAT, format.name).apply()
    }

    /** [via] says where the save started, for analytics: share, link, search, for_you, player or menu. */
    fun convert(url: String, via: String) {
        Analytics.saveStarted(via, _format.value.analyticsName)
        converter.convert(url.trim(), _format.value)
    }

    /**
     * A shared link waits here until the UI has switched to Search, so a recreated screen
     * (theme change, rotation) does not jump there again.
     */
    private val _pendingShare = MutableStateFlow(false)
    val pendingShare: StateFlow<Boolean> = _pendingShare.asStateFlow()

    fun onShareShown() {
        _pendingShare.value = false
    }

    fun onSharedText(text: String) {
        val url = extractUrl(text) ?: return
        convert(url, via = "share")
        _pendingShare.value = true
    }

    /**--------------------------------------------------------------------------------------------
     * Backup
     *-------------------------------------------------------------------------------------------*/

    val backupNudge: StateFlow<BackupNudge?> = combine(songs, app.backups.record, app.backups::nudge)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The backup is behind, whether or not its card was hidden: a badge on the library menu. */
    val backupBehind: StateFlow<BackupNudge?> =
        combine(songs, app.backups.record) { songs, record -> app.backups.nudge(songs, record, includeSnoozed = true) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun snoozeBackup(nudge: BackupNudge) = app.backups.snooze(nudge)

    val backupRecord: StateFlow<BackupRecord> = app.backups.record

    /**
     * Updates the last backup the way it was made: rewrites the file in place, or sends a
     * fresh copy to the app again. [onChoose] when the file can no longer be written.
     */
    fun updateBackup(onDone: (String) -> Unit, onChoose: () -> Unit) {
        val record = app.backups.record.value
        if (!record.isFile) return sendBackup()
        val uri = app.backups.writableUri() ?: return onChoose()
        writeBackup(uri, onDone, updated = true)
    }

    /** Opens the share sheet with the backup: Telegram's Saved Messages, mail, a chat. */
    fun sendBackup() {
        viewModelScope.launch {
            val backup = withContext(Dispatchers.IO) { LibraryBackup.from(dao) }
            app.backups.shareStarted(backup.songs.mapTo(HashSet()) { it.sourceId })
            Analytics.backupSent(backup.songs.size)
            shareBackup(getApplication(), backup.toJson())
        }
    }

    /** Writes the backup to [uri]; [onDone] gets the message to show. */
    fun writeBackup(uri: Uri, onDone: (String) -> Unit, updated: Boolean = false) {
        viewModelScope.launch {
            val message = withContext(Dispatchers.IO) {
                runCatching {
                    val backup = LibraryBackup.from(dao)
                    val resolver = getApplication<Application>().contentResolver
                    checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(backup.toJson().toByteArray()) }
                    app.backups.rememberFile(uri, backup.songs.mapTo(HashSet()) { it.sourceId })
                    Analytics.backupCreated(backup.songs.size, updated)
                    val where = app.backups.record.value.place.orEmpty().substringBefore(" · ")
                    "${if (updated) "Копия обновлена" else "Копия сохранена"}: $where"
                }.getOrElse { "Не удалось сохранить копию" }
            }
            onDone(message)
        }
    }

    /** Reads a picked file; [onResult] gets the plan to confirm, or null when it is not a backup. */
    fun readBackup(uri: Uri, onResult: (RestorePlan?) -> Unit) {
        viewModelScope.launch {
            val plan = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val text = checkNotNull(resolver.openInputStream(uri)).use { it.bufferedReader().readText() }
                    LibraryBackup.parse(text)?.let { backup ->
                        app.backups.rememberFile(uri, backup.songs.mapTo(HashSet()) { it.sourceId })
                        app.restorer.plan(backup)
                    }
                }.getOrNull()
            }
            onResult(plan)
        }
    }

    fun restore(plan: RestorePlan) = app.restorer.start(plan, _format.value)

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    private companion object {
        const val KEY_FORMAT = "audio_format"
    }
}
