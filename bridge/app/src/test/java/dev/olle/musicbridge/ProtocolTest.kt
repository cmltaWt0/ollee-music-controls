package dev.olle.musicbridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {
    private fun pick(players: List<String>, last: String?, vararg playing: String, pinned: String? = null) =
        pickPlayer(players, pinned, last) { it in playing }

    @Test fun noPlayers() = assertNull(pick(emptyList(), "a"))
    @Test fun firstWhenNothingKnown() = assertEquals("a", pick(listOf("a", "b"), null))
    @Test fun resumesLastPaused() = assertEquals("b", pick(listOf("a", "b"), "b"))
    @Test fun playingBeatsLastPaused() = assertEquals("a", pick(listOf("a", "b"), "b", "a"))
    @Test fun lastWinsWhenBothPlay() = assertEquals("b", pick(listOf("a", "b"), "b", "a", "b"))
    @Test fun forgetsPlayerThatIsGone() = assertEquals("a", pick(listOf("a"), "b"))
    @Test fun pinnedBeatsPlaying() = assertEquals("b", pick(listOf("a", "b"), "a", "a", pinned = "b"))
    @Test fun ignoresPinnedThatIsGone() = assertEquals("a", pick(listOf("a"), null, pinned = "b"))

    @Test fun switchingWraps() {
        assertEquals("b", nextPlayer(listOf("a", "b"), "a"))
        assertEquals("a", nextPlayer(listOf("a", "b"), "b"))
        assertEquals("a", nextPlayer(listOf("a", "b"), "gone"))
        assertNull(nextPlayer(emptyList<String>(), "a"))
    }

    @Test fun states() {
        assertEquals("S1L", Protocol.state(NowPlaying(playing = true, laptop = true, title = "")))
        assertEquals("S0P", Protocol.state(NowPlaying(playing = false, laptop = false, title = "")))
        assertEquals("S-", Protocol.state(null))
    }

    @Test fun titles() {
        assertEquals(listOf("THey Jude"), Protocol.title("Hey Jude"))
        assertEquals(listOf("T" + "a".repeat(19), "Ub"), Protocol.title("a".repeat(19) + "b"))
        assertEquals(emptyList<String>(), Protocol.title(" \n"))
        val long = Protocol.title("x".repeat(200))
        assertEquals(2, long.size)
        assertTrue(long.all { it.length <= 20 })
    }
}
