package app.tune.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tune.TuneApp
import app.tune.analytics.Analytics
import app.tune.convert.AudioFormat
import app.tune.convert.extractUrl
import app.tune.data.Playlist
import app.tune.data.PlaylistSummary
import app.tune.data.Song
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

    /** [via] says where the save started, for analytics: share, link, search, for_you or player. */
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

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    private companion object {
        const val KEY_FORMAT = "audio_format"
    }
}
