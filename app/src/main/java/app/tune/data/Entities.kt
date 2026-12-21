package app.tune.data

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**------------------------------------------------------------------------------------------------
 * Songs
 *-----------------------------------------------------------------------------------------------*/

@Immutable
@Entity(tableName = "songs", indices = [Index(value = ["source_id"], unique = true)])
data class Song(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "source_id") val sourceId: String,
    val title: String,
    val artist: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "file_path") val filePath: String,
    @ColumnInfo(name = "artwork_path") val artworkPath: String?,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean = false,
    @ColumnInfo(name = "added_at") val addedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "play_count", defaultValue = "0") val playCount: Int = 0,
    @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long? = null
)

/**------------------------------------------------------------------------------------------------
 * Playlists
 *-----------------------------------------------------------------------------------------------*/

@Immutable
@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlist_id", "song_id"],
    indices = [Index("song_id")],
    foreignKeys = [
        ForeignKey(
            entity = Playlist::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Song::class,
            parentColumns = ["id"],
            childColumns = ["song_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class PlaylistSong(
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    @ColumnInfo(name = "song_id") val songId: Long,
    val position: Int
)

/** Playlist with the data its cover and subtitle need. */
@Immutable
data class PlaylistSummary(
    @Embedded val playlist: Playlist,
    @ColumnInfo(name = "song_count") val songCount: Int,
    @ColumnInfo(name = "total_ms") val totalMs: Long,
    @ColumnInfo(name = "covers") val coversRaw: String?
) {
    val covers: List<String>
        get() = coversRaw?.split(COVER_SEPARATOR)?.filter { it.isNotBlank() }?.take(4).orEmpty()

    companion object {
        const val COVER_SEPARATOR = "|"
    }
}
