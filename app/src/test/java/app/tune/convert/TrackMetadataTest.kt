package app.tune.convert

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackMetadataTest {

    private fun parsed(title: String, channel: String?) = TrackMetadata.parse(title, channel)

    /**--------------------------------------------------------------------------------------------
     * New downloads
     *-------------------------------------------------------------------------------------------*/

    @Test
    fun `strips stacked bracket noise`() {
        assertEquals(
            TrackMetadata("Never Gonna Give You Up", "Rick Astley"),
            parsed("Rick Astley - Never Gonna Give You Up (Official Video) (4K Remaster)", "Rick Astley")
        )
        assertEquals(
            TrackMetadata("Together Forever", "Rick Astley"),
            parsed("Rick Astley - Together Forever (Official Video) [4K Remaster]", "Rick Astley")
        )
        assertEquals(
            TrackMetadata("Another Day In Paradise", "Phil Collins"),
            parsed("Phil Collins - Another Day In Paradise (Official HD Music Video)", "Phil Collins")
        )
    }

    @Test
    fun `strips unbracketed noise after a tilde and splits on a wide gap`() {
        assertEquals(
            TrackMetadata("Forever Young", "Alphaville"),
            parsed("Alphaville   Forever Young ~ Official Video", "Alphaville (official)")
        )
    }

    @Test
    fun `keeps meaningful brackets`() {
        assertEquals(
            TrackMetadata("(I Just) Died In Your Arms", "Cutting Crew"),
            parsed("Cutting Crew - (I Just) Died In Your Arms (Official Music Video)", "Cutting Crew")
        )
        assertEquals(
            TrackMetadata("Gangsta's Paradise (feat. L.V.)", "Coolio"),
            parsed("Coolio - Gangsta's Paradise (feat. L.V.) [Official Music Video]", "Tommy Boy")
        )
    }

    @Test
    fun `takes the title from quotes`() {
        assertEquals(
            TrackMetadata("Полковнику никто не пишет", "Би-2"),
            parsed("Би-2 «Полковнику никто не пишет» (Официальный клип)", "Би-2")
        )
    }

    @Test
    fun `drops pipe promo and hashtags`() {
        assertEquals(
            TrackMetadata("Blinding Lights", "The Weeknd"),
            parsed("The Weeknd - Blinding Lights | After Hours 2020 #music #weeknd", "TheWeekndVEVO")
        )
    }

    @Test
    fun `russian premiere tail`() {
        assertEquals(
            TrackMetadata("Песня", "Артист"),
            parsed("Артист — Песня (Премьера клипа, 2024)", "Артист")
        )
        assertEquals(
            TrackMetadata("Песня", "Артист"),
            parsed("Артист - Песня | Премьера клипа", "Артист")
        )
    }

    @Test
    fun `falls back to the cleaned channel name`() {
        assertEquals(TrackMetadata("Diamonds", "Rihanna"), parsed("Diamonds (Official Video)", "RihannaVEVO"))
        assertEquals(TrackMetadata("Song", "Artist"), parsed("Song", "Artist - Topic"))
        assertEquals(TrackMetadata("Song", "Неизвестный артист"), parsed("Song", null))
    }

    /**--------------------------------------------------------------------------------------------
     * Songs already in the library
     *-------------------------------------------------------------------------------------------*/

    @Test
    fun `tidies an old title when the artist matches`() {
        assertEquals(
            TrackMetadata("Forever Young", "Alphaville"),
            TrackMetadata.tidy("Alphaville   Forever Young ~ Official Video", "Alphaville (official)")
        )
    }

    @Test
    fun `keeps a user typed artist`() {
        assertEquals(
            TrackMetadata("Intro - Live", "My Band"),
            TrackMetadata.tidy("Intro - Live", "My Band")
        )
    }

    @Test
    fun `leaves clean songs alone`() {
        assertEquals(
            TrackMetadata("Stayin' Alive", "Bee Gees"),
            TrackMetadata.tidy("Stayin' Alive", "Bee Gees")
        )
    }

    @Test
    fun `channel tells which half is the artist`() {
        assertEquals(
            TrackMetadata("Numb", "Linkin Park"),
            parsed("Numb [Official Music Video] - Linkin Park", "Linkin Park")
        )
        assertEquals(
            TrackMetadata("Numb", "Linkin Park"),
            parsed("Linkin Park - Numb (Official Video)", "Linkin Park")
        )
    }
}
