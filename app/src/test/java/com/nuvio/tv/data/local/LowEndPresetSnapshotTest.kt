package com.nuvio.tv.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LowEndPresetSnapshotTest {
    @Test
    fun `a snapshot survives being stored`() {
        val snapshot = LowEndPresetSnapshot(true, false, true, false, true)

        assertEquals(snapshot, LowEndPresetSnapshot.decode(snapshot.encode()))
    }

    @Test
    fun `a missing or damaged value reads as preset off`() {
        assertNull(LowEndPresetSnapshot.decode(null))
        assertNull(LowEndPresetSnapshot.decode("true,false"))
        assertNull(LowEndPresetSnapshot.decode("true,x,true,false,true"))
    }
}
