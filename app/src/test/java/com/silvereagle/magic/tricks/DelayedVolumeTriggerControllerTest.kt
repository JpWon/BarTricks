package com.silvereagle.magic.tricks

import org.junit.Assert.assertEquals
import org.junit.Test

class DelayedVolumeTriggerControllerTest {

    private class FakeScheduler : DelayedVolumeTriggerController.Scheduler {
        var lastDelayMs: Long = -1L
        var scheduledAction: (() -> Unit)? = null
        var cancelledCount: Int = 0
        private var cancelled = false

        override fun schedule(
            delayMs: Long,
            action: () -> Unit
        ): DelayedVolumeTriggerController.Cancellable {
            lastDelayMs = delayMs
            scheduledAction = action
            cancelled = false
            return DelayedVolumeTriggerController.Cancellable {
                cancelled = true
                cancelledCount++
            }
        }

        fun fireIfActive() {
            if (!cancelled) {
                scheduledAction?.invoke()
            }
        }
    }

    @Test
    fun volumeUpWhileArmedSchedulesFiveSecondAppearanceAndThenDisappearance() {
        val scheduler = FakeScheduler()
        val controller = DelayedVolumeTriggerController(scheduler)
        var appearCount = 0
        var disappearCount = 0

        val pending1 = controller.onVolumeUpPressed(
            isArmed = true,
            isActive = false,
            delayMs = 5000L,
            onAppear = { appearCount++ },
            onDisappear = { disappearCount++ }
        )

        assertEquals(DelayedVolumeTriggerController.PendingAction.APPEAR, pending1)
        assertEquals(5000L, scheduler.lastDelayMs)
        assertEquals(0, appearCount)

        scheduler.fireIfActive()
        assertEquals(1, appearCount)
        assertEquals(0, disappearCount)
        assertEquals(DelayedVolumeTriggerController.PendingAction.NONE, controller.pendingAction)

        val pending2 = controller.onVolumeUpPressed(
            isArmed = false,
            isActive = true,
            delayMs = 5000L,
            onAppear = { appearCount++ },
            onDisappear = { disappearCount++ }
        )

        assertEquals(DelayedVolumeTriggerController.PendingAction.DISAPPEAR, pending2)
        assertEquals(5000L, scheduler.lastDelayMs)
        assertEquals(0, disappearCount)

        scheduler.fireIfActive()
        assertEquals(1, appearCount)
        assertEquals(1, disappearCount)
        assertEquals(DelayedVolumeTriggerController.PendingAction.NONE, controller.pendingAction)
    }

    @Test
    fun secondVolumeUpPressBeforeDelayExpiresCancelsPendingTrigger() {
        val scheduler = FakeScheduler()
        val controller = DelayedVolumeTriggerController(scheduler)
        var appearCount = 0

        controller.onVolumeUpPressed(
            isArmed = true,
            isActive = false,
            delayMs = 5000L,
            onAppear = { appearCount++ },
            onDisappear = {}
        )

        val afterSecondPress = controller.onVolumeUpPressed(
            isArmed = true,
            isActive = false,
            delayMs = 5000L,
            onAppear = { appearCount++ },
            onDisappear = {}
        )

        assertEquals(DelayedVolumeTriggerController.PendingAction.NONE, afterSecondPress)
        assertEquals(1, scheduler.cancelledCount)

        scheduler.fireIfActive()
        assertEquals(0, appearCount)
    }

    @Test
    fun externalCancelPreventsPendingDisappearanceFromFiring() {
        val scheduler = FakeScheduler()
        val controller = DelayedVolumeTriggerController(scheduler)
        var disappearCount = 0

        controller.onVolumeUpPressed(
            isArmed = false,
            isActive = true,
            delayMs = 5000L,
            onAppear = {},
            onDisappear = { disappearCount++ }
        )

        controller.cancel()
        assertEquals(DelayedVolumeTriggerController.PendingAction.NONE, controller.pendingAction)
        assertEquals(1, scheduler.cancelledCount)

        scheduler.fireIfActive()
        assertEquals(0, disappearCount)
    }
}
