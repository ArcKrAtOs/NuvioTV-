package com.nuvio.tv.ui.screens.player

import androidx.compose.runtime.Immutable

/** The buttons of the player's control bar, in the default order. Ids are what gets saved. */
enum class PlayerButton(val id: String, val inMoreByDefault: Boolean = false) {
    PLAY_PAUSE("play_pause"),
    NEXT_EPISODE("next_episode"),
    SUBTITLES("subtitles"),
    AUDIO("audio"),
    CHAPTERS("chapters"),
    SKIP_MARKS("skip_marks"),
    SOURCES("sources"),
    DISC_TITLES("disc_titles"),
    EPISODES("episodes"),
    PARTY("party"),
    USENET_MONITOR("usenet_monitor"),
    SPEED("speed", true),
    ASPECT("aspect", true),
    ENGINE("engine", true),
    EXTERNAL("external", true),
    STREAM_INFO("stream_info", true),
    REPORT("report", true)
}

@Immutable
data class PlayerButtonEntry(val button: PlayerButton, val visible: Boolean, val inMore: Boolean)

/** Order, visibility and place of each button. Play/pause always stays visible on the bar. */
@Immutable
data class PlayerButtonLayout(val entries: List<PlayerButtonEntry>) {

    fun shown(inMore: Boolean): List<PlayerButton> =
        entries.filter { it.visible && it.inMore == inMore }.map { it.button }

    fun toggleVisible(button: PlayerButton) = change(button) { it.copy(visible = !it.visible) }

    fun toggleInMore(button: PlayerButton) = change(button) { it.copy(inMore = !it.inMore) }

    /** Moves past the neighbour in the same place, so each step changes what is on screen. */
    fun move(button: PlayerButton, delta: Int): PlayerButtonLayout {
        val from = entries.indexOfFirst { it.button == button }
        val place = entries[from].inMore
        var to = from + delta
        while (to in entries.indices && entries[to].inMore != place) to += delta
        if (to !in entries.indices) return this
        return PlayerButtonLayout(entries.toMutableList().apply { add(to, removeAt(from)) })
    }

    private fun change(button: PlayerButton, edit: (PlayerButtonEntry) -> PlayerButtonEntry): PlayerButtonLayout {
        if (button == PlayerButton.PLAY_PAUSE) return this
        return PlayerButtonLayout(entries.map { if (it.button == button) edit(it) else it })
    }

    fun encode(): String = entries.joinToString(";") {
        "${it.button.id},${if (it.visible) 1 else 0},${if (it.inMore) 1 else 0}"
    }

    companion object {
        val DEFAULT = PlayerButtonLayout(PlayerButton.entries.map { PlayerButtonEntry(it, true, it.inMoreByDefault) })

        /** Unknown entries are dropped and buttons added since the save keep their defaults. */
        fun decode(value: String?): PlayerButtonLayout {
            val saved = value.orEmpty().split(';').mapNotNull { row ->
                val parts = row.split(',')
                val button = PlayerButton.entries.firstOrNull { it.id == parts[0] }
                if (parts.size != 3 || button == null) return@mapNotNull null
                val fixed = button == PlayerButton.PLAY_PAUSE
                PlayerButtonEntry(button, fixed || parts[1] == "1", !fixed && parts[2] == "1")
            }.distinctBy { it.button }
            val missing = DEFAULT.entries.filter { default -> saved.none { it.button == default.button } }
            return PlayerButtonLayout(saved + missing)
        }
    }
}
