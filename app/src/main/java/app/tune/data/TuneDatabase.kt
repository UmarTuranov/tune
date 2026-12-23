package app.tune.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**------------------------------------------------------------------------------------------------
 * DAO
 *-----------------------------------------------------------------------------------------------*/

@Dao
interface TuneDao {

    @Query("SELECT * FROM songs ORDER BY added_at DESC")
    fun observeSongs(): Flow<List<Song>>

    @Query("SELECT * FROM songs ORDER BY added_at DESC")
    suspend fun allSongs(): List<Song>

    @Query("SELECT * FROM songs WHERE source_id = :sourceId LIMIT 1")
    suspend fun findBySource(sourceId: String): Song?

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun findSong(id: Long): Song?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSong(song: Song): Long

    @Query("UPDATE songs SET is_favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE songs SET title = :title, artist = :artist WHERE id = :id")
    suspend fun rename(id: Long, title: String, artist: String)

    @Query("DELETE FROM songs WHERE id = :id")
    suspend fun deleteSong(id: Long)

    @Query("UPDATE songs SET play_count = play_count + 1, last_played_at = :playedAt WHERE id = :id")
    suspend fun recordPlay(id: Long, playedAt: Long)

    /** A song from a backup gets back the name, favorite, plays and place it had. */
    @Query(
        """
        UPDATE songs SET title = :title, artist = :artist, is_favorite = :favorite,
            play_count = MAX(play_count, :playCount),
            last_played_at = COALESCE(:lastPlayedAt, last_played_at),
            added_at = :addedAt
        WHERE id = :id
        """
    )
    suspend fun restoreSong(
        id: Long,
        title: String,
        artist: String,
        favorite: Boolean,
        playCount: Int,
        lastPlayedAt: Long?,
        addedAt: Long
    )

    @Query(
        """
        SELECT p.*,
            (SELECT COUNT(*) FROM playlist_songs ps WHERE ps.playlist_id = p.id) AS song_count,
            (SELECT COALESCE(SUM(s.duration_ms), 0) FROM playlist_songs ps
                JOIN songs s ON s.id = ps.song_id WHERE ps.playlist_id = p.id) AS total_ms,
            (SELECT GROUP_CONCAT(artwork_path, '|') FROM (
                SELECT s.artwork_path FROM playlist_songs ps
                JOIN songs s ON s.id = ps.song_id
                WHERE ps.playlist_id = p.id AND s.artwork_path IS NOT NULL
                ORDER BY ps.position LIMIT 4)) AS covers
        FROM playlists p
        ORDER BY p.created_at DESC
        """
    )
    fun observePlaylists(): Flow<List<PlaylistSummary>>

    @Query(
        """
        SELECT s.* FROM songs s
        JOIN playlist_songs ps ON ps.song_id = s.id
        WHERE ps.playlist_id = :playlistId
        ORDER BY ps.position
        """
    )
    fun observePlaylistSongs(playlistId: Long): Flow<List<Song>>

    @Query("SELECT * FROM playlists ORDER BY created_at")
    suspend fun allPlaylists(): List<Playlist>

    @Query("SELECT song_id FROM playlist_songs WHERE playlist_id = :playlistId ORDER BY position")
    suspend fun playlistSongIds(playlistId: Long): List<Long>

    @Insert
    suspend fun insertPlaylist(playlist: Playlist): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlist_id = :playlistId")
    suspend fun lastPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistSong(entry: PlaylistSong)

    @Query("DELETE FROM playlist_songs WHERE playlist_id = :playlistId AND song_id = :songId")
    suspend fun removeFromPlaylist(playlistId: Long, songId: Long)

    @Query("DELETE FROM playlist_songs WHERE playlist_id = :playlistId")
    suspend fun clearPlaylist(playlistId: Long)

    @Transaction
    suspend fun replacePlaylistSongs(playlistId: Long, songIds: List<Long>) {
        clearPlaylist(playlistId)
        songIds.forEachIndexed { position, songId -> insertPlaylistSong(PlaylistSong(playlistId, songId, position)) }
    }

    @Transaction
    suspend fun appendToPlaylist(playlistId: Long, songIds: List<Long>) {
        var position = lastPosition(playlistId)
        songIds.forEach { songId ->
            insertPlaylistSong(PlaylistSong(playlistId, songId, ++position))
        }
    }
}

/**------------------------------------------------------------------------------------------------
 * Database
 *-----------------------------------------------------------------------------------------------*/

/** v2: play counts, so "For you" can follow what is actually listened to. */
private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE songs ADD COLUMN play_count INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE songs ADD COLUMN last_played_at INTEGER")
    }
}

@Database(entities = [Song::class, Playlist::class, PlaylistSong::class], version = 2)
abstract class TuneDatabase : RoomDatabase() {

    abstract fun dao(): TuneDao

    companion object {
        fun create(context: Context): TuneDatabase =
            Room.databaseBuilder(context, TuneDatabase::class.java, "tune.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
