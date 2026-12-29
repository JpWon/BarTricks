package com.silvereagle.magic.tricks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrickRegistryTest {

    @Test
    fun registryDefinesFifteenProgrammableSlots() {
        assertEquals(15, TrickRegistry.defaultSlots.size)
        assertTrue(TrickRegistry.findBySlot(1).implemented)
    }

    @Test
    fun voiceCueMatcherResolvesTrickSlot() {
        val matched = TrickRegistry.matchVoiceCue("I think you are thinking of the seven of hearts")
        assertNotNull(matched)
        assertEquals(7, matched?.slotNumber)
    }
}
