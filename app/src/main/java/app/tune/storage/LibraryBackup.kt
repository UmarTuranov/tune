package app.tune.storage

import app.tune.data.Song
import app.tune.data.TuneDao
import org.json.JSONArray
import org.json.JSONObject

private const val FORMAT = "tune-backup"
private const val VERSION = 1

/**
 * What a library is without its audio: the songs' YouTube ids and the user's names, marks
 * and playlists. A few kilobytes; restoring downloads the songs again.
 */
data class LibraryBackup(val songs: List<BackupSong>, val playlists: List<BackupPlaylist>) {

    fun toJson(): String = JSONObject()
        .put("format", FORMAT)
        .put("version", VERSION)
        .put("createdAt", System.currentTimeMillis())
        .put("songs", JSONArray(songs.map { it.toJson() }))
        .put("playlists", JSONArray(playlists.map { it.toJson() }))
        .toString(2)

    companion object {

        suspend fun from(dao: TuneDao): LibraryBackup {
            val songs = dao.allSongs()
            val sourceById = songs.associate { it.id to it.sourceId }
            val playlists = dao.allPlaylists().map { playlist ->
                val songIds = dao.playlistSongIds(playlist.id).mapNotNull(sourceById::get)
                BackupPlaylist(playlist.name, playlist.createdAt, songIds)
            }
            return LibraryBackup(songs.map(BackupSong::of), playlists)
        }

        /** Null when the text is not a Tune backup. */
        fun parse(text: String): LibraryBackup? = runCatching {
            val json = JSONObject(text)
            if (json.optString("format") != FORMAT) return null
            LibraryBackup(
                songs = json.getJSONArray("songs").objects().map(BackupSong::of),
                playlists = json.optJSONArray("playlists")?.objects()?.map(BackupPlaylist::of).orEmpty()
            )
        }.getOrNull()
    }
}

data class BackupSong(
    val sourceId: String,
    val title: String,
    val artist: String,
    val isFavorite: Boolean,
    val playCount: Int,
    val lastPlayedAt: Long?,
    val addedAt: Long
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", sourceId)
        .put("title", title)
        .put("artist", artist)
        .put("favorite", isFavorite)
        .put("playCount", playCount)
        .put("lastPlayedAt", lastPlayedAt ?: JSONObject.NULL)
        .put("addedAt", addedAt)

    companion object {
        fun of(song: Song) = BackupSong(
            song.sourceId, song.title, song.artist, song.isFavorite, song.playCount, song.lastPlayedAt, song.addedAt
        )

        fun of(json: JSONObject) = BackupSong(
            sourceId = json.getString("id"),
            title = json.getString("title"),
            artist = json.optString("artist"),
            isFavorite = json.optBoolean("favorite"),
            playCount = json.optInt("playCount"),
            lastPlayedAt = json.optLong("lastPlayedAt").takeIf { !json.isNull("lastPlayedAt") && it > 0 },
            addedAt = json.optLong("addedAt", System.currentTimeMillis())
        )
    }
}

data class BackupPlaylist(val name: String, val createdAt: Long, val sourceIds: List<String>) {

    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("createdAt", createdAt)
        .put("songs", JSONArray(sourceIds))

    companion object {
        fun of(json: JSONObject) = BackupPlaylist(
            name = json.getString("name"),
            createdAt = json.optLong("createdAt", System.currentTimeMillis()),
            sourceIds = json.optJSONArray("songs")?.let { list -> List(list.length()) { list.getString(it) } }.orEmpty()
        )
    }
}

private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
