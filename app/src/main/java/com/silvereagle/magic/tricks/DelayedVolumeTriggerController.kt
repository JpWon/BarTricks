package com.silvereagle.magic.tricks

/**
 * Pure-Kotlin state machine for the Volume Up delayed appear/vanish stealth trigger.
 *
 * - Pressing Volume Up while ARMED schedules a delayed appearance (default 5 seconds).
 * - Pressing Volume Up while ACTIVE schedules a delayed disappearance (default 5 seconds).
 * - Pressing Volume Up again before the delay finishes cancels the pending timer cleanly.
 * - Any external trigger (Volume Down, screen tap/exit, pause, calibration) can call [cancel]
 *   so stale timers never fire unexpectedly.
 */
class DelayedVolumeTriggerController(
    private val scheduler: Scheduler
) {
    enum class PendingAction { NONE, APPEAR, DISAPPEAR }

    fun interface Cancellable {
        fun cancel()
    }

    fun interface Scheduler {
        fun schedule(delayMs: Long, action: () -> Unit): Cancellable
    }

    var pendingAction: PendingAction = PendingAction.NONE
        private set

    private var pendingHandle: Cancellable? = null

    fun onVolumeUpPressed(
        isArmed: Boolean,
        isActive: Boolean,
        delayMs: Long,
        onAppear: () -> Unit,
        onDisappear: () -> Unit
    ): PendingAction {
        if (pendingAction != PendingAction.NONE) {
            cancel()
            return PendingAction.NONE
        }

        val safeDelayMs = delayMs.coerceAtLeast(0L)
        return when {
            isArmed -> {
                pendingAction = PendingAction.APPEAR
                pendingHandle = scheduler.schedule(safeDelayMs) {
                    if (pendingAction == PendingAction.APPEAR) {
                        pendingAction = PendingAction.NONE
                        pendingHandle = null
                        onAppear()
                    }
                }
                PendingAction.APPEAR
            }

            isActive -> {
                pendingAction = PendingAction.DISAPPEAR
                pendingHandle = scheduler.schedule(safeDelayMs) {
                    if (pendingAction == PendingAction.DISAPPEAR) {
                        pendingAction = PendingAction.NONE
                        pendingHandle = null
                        onDisappear()
                    }
                }
                PendingAction.DISAPPEAR
            }

            else -> PendingAction.NONE
        }
    }

    fun cancel() {
        pendingHandle?.cancel()
        pendingHandle = null
        pendingAction = PendingAction.NONE
    }
}
