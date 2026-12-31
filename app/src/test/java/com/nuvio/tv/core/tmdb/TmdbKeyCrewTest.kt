package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbCrewMember
import org.junit.Assert.assertEquals
import org.junit.Test

class TmdbKeyCrewTest {
    @Test
    fun `composers and cinematographers are picked once each, two per role`() {
        fun crew(id: Int, job: String) = TmdbCrewMember(id = id, name = "p$id", job = job)
        val picked = selectKeyCrew(
            listOf(
                crew(1, "Director of Photography"), crew(2, "Original Music Composer"), crew(2, "Composer"),
                crew(3, "Composer"), crew(4, "Composer"), crew(5, "Editor")
            )
        )

        assertEquals(listOf(2 to "Composer", 3 to "Composer", 1 to "Cinematographer"), picked.map { it.first.id to it.second })
    }
}
