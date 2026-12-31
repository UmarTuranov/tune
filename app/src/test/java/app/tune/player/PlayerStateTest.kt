package app.tune.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerStateTest {

    @Test
    fun `progress is the played share of the song`() {
        assertEquals(0.25f, PlayerState(positionMs = 50_000, durationMs = 200_000).progress, 0f)
    }

    @Test
    fun `an unknown length reads as the start, not the end`() {
        assertEquals(0f, PlayerState(positionMs = 60_000, durationMs = 0).progress, 0f)
    }

    @Test
    fun `a position past the end stays at the end`() {
        assertEquals(1f, PlayerState(positionMs = 201_000, durationMs = 200_000).progress, 0f)
    }
}
