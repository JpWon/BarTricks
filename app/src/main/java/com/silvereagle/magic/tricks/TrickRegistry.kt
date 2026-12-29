package com.silvereagle.magic.tricks

/**
 * Scalable 15-slot trick registry built for Phase 2 expansion
 * (shake-to-wake + speech-recognition routing to any slot 1..15).
 */
data class TrickSlot(
    val slotNumber: Int,
    val defaultLabel: String,
    val voiceCueExample: String,
    val implemented: Boolean
)

object TrickRegistry {

    val defaultSlots: List<TrickSlot> = listOf(
        TrickSlot(1, "Silver Eagle Into Phone", "silver dollar", implemented = true),
        TrickSlot(2, "Magnetic / Telekinetic Coin", "magnet", implemented = false),
        TrickSlot(3, "X-Ray / Metal Detector", "which hand", implemented = false),
        TrickSlot(4, "Digital Coin Melt / Morph", "melt", implemented = false),
        TrickSlot(5, "Coin-to-Photo Reveal", "take a picture", implemented = false),
        TrickSlot(6, "Custom Trick Slot 6", "trick six", implemented = false),
        TrickSlot(7, "Thought-of-Card Reveal", "seven of hearts", implemented = false),
        TrickSlot(8, "Custom Trick Slot 8", "trick eight", implemented = false),
        TrickSlot(9, "Custom Trick Slot 9", "trick nine", implemented = false),
        TrickSlot(10, "Custom Trick Slot 10", "trick ten", implemented = false),
        TrickSlot(11, "Custom Trick Slot 11", "trick eleven", implemented = false),
        TrickSlot(12, "Custom Trick Slot 12", "trick twelve", implemented = false),
        TrickSlot(13, "Custom Trick Slot 13", "trick thirteen", implemented = false),
        TrickSlot(14, "Custom Trick Slot 14", "trick fourteen", implemented = false),
        TrickSlot(15, "Custom Trick Slot 15", "trick fifteen", implemented = false)
    )

    fun findBySlot(slotNumber: Int): TrickSlot =
        defaultSlots.firstOrNull { it.slotNumber == slotNumber } ?: defaultSlots.first()

    /**
     * Future voice-trigger matcher: returns the matching trick slot for a spoken phrase.
     */
    fun matchVoiceCue(transcript: String): TrickSlot? {
        val normalized = transcript.lowercase().trim()
        if (normalized.isEmpty()) return null
        return defaultSlots.firstOrNull { slot ->
            normalized.contains(slot.voiceCueExample.lowercase()) ||
                normalized.contains("trick ${slot.slotNumber}")
        }
    }
}
