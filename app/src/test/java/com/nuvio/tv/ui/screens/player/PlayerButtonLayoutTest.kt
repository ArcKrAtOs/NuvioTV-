package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PlayerButtonLayoutTest {
    private val default = PlayerButtonLayout.DEFAULT

    @Test
    fun `changes survive storage and unknown or missing buttons are handled`() {
        val changed = default.toggleVisible(PlayerButton.AUDIO).toggleInMore(PlayerButton.SPEED)
            .move(PlayerButton.SOURCES, -1)
        assertEquals(changed, PlayerButtonLayout.decode(changed.encode()))
        assertEquals(default, PlayerButtonLayout.decode(null))
        val partial = PlayerButtonLayout.decode("episodes,0,0;gone,1,0")
        assertEquals(PlayerButton.entries.size, partial.entries.size)
        assertFalse(PlayerButton.EPISODES in partial.shown(inMore = false))
    }

    @Test
    fun `play stays on the bar and moves stay within a place`() {
        assertEquals(default, default.toggleVisible(PlayerButton.PLAY_PAUSE))
        assertEquals(default, default.toggleInMore(PlayerButton.PLAY_PAUSE))
        assertEquals(default, default.move(PlayerButton.SPEED, -1))
        assertEquals(
            listOf(PlayerButton.ASPECT, PlayerButton.SPEED),
            default.move(PlayerButton.SPEED, 1).shown(inMore = true).take(2)
        )
    }
}
