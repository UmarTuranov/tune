package app.tune.recommend

import app.tune.data.Song
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MixesTest {

    private val now = 100L * DAY

    private fun song(
        id: Long,
        artist: String = "Artist $id",
        plays: Int = 0,
        favorite: Boolean = false,
        addedDaysAgo: Int = 60
    ) = Song(
        id = id,
        sourceId = "s$id",
        title = "Song $id",
        artist = artist,
        durationMs = 1000,
        filePath = "",
        artworkPath = null,
        isFavorite = favorite,
        addedAt = now - addedDaysAgo * DAY,
        playCount = plays
    )

    @Test
    fun stationKeepsEverySongOnce() {
        val songs = (1L..20L).map { song(it) }
        val station = Mixes.station(songs, now, Random(1))
        assertEquals(songs.toSet(), station.toSet())
        assertEquals(songs.size, station.size)
    }

    @Test
    fun stationAvoidsSameArtistInARowWhenItCan() {
        val songs = (1L..6L).map { song(it, artist = if (it <= 3) "A" else "B") }
        val station = Mixes.station(songs, now, Random(7))
        station.zipWithNext().forEach { (a, b) -> assertFalse(a.artist == b.artist) }
    }

    @Test
    fun mixesNeedThreeSongs() {
        val songs = listOf(song(1, favorite = true), song(2, favorite = true))
        assertTrue(Mixes.build(songs, now).none { it.title == "Любимое" })
    }

    @Test
    fun artistMixAndFreshMixAppear() {
        val songs = (1L..3L).map { song(it, artist = "Queen", addedDaysAgo = 1) }
        val titles = Mixes.build(songs, now).map { it.title }
        assertTrue("Всё от Queen" in titles)
        assertTrue("Свежие находки" in titles)
    }

    @Test
    fun ideasSkipTakenNamesAndFavorites() {
        val songs = (1L..3L).map { song(it, artist = "Queen", favorite = true) }
        val ideas = Mixes.playlistIdeas(songs, existingNames = listOf("всё от queen"), now = now).map { it.title }
        assertFalse("Всё от Queen" in ideas)
        assertFalse("Любимое" in ideas)
    }

    @Test
    fun artistMixFindsArtistInTitleAndDuets() {
        val songs = listOf(
            song(1, artist = "Queen"),
            song(2, artist = "Queen & David Bowie"),
            song(3, artist = "Some Channel").copy(title = "Queen - Don't Stop Me Now"),
            song(4, artist = "Queensryche")
        )
        val queen = Mixes.build(songs, now).first { it.title == "Всё от Queen" }
        assertEquals(setOf(1L, 2L, 3L), queen.songs.map { it.id }.toSet())
    }

    @Test
    fun duetKeepsItsFullName() {
        val songs = (1L..3L).map { song(it, artist = "Simon & Garfunkel") }
        val titles = Mixes.build(songs, now).map { it.title }
        assertTrue("Всё от Simon & Garfunkel" in titles)
        assertFalse("Всё от Simon" in titles)
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
