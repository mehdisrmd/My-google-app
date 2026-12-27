package com.example.util

/**
 * Batch 8 (#93/#94): the shared "wait, then a window to act" gate.
 *
 * Turning something protective OFF is never instant:
 *  1. The user requests it — a [waitMs] timer starts (persisted as a
 *     wall-clock request timestamp, so it survives process death and
 *     reboot).
 *  2. When the wait finishes, a [windowMs] window opens during which
 *     the action may actually be performed.
 *  3. If the window passes unused, the gate is [State.Expired]: the
 *     restriction is back, and the next attempt must start a fresh
 *     wait from zero.
 *
 * #93 (master protection toggle) uses wait 2h / window 1h.
 * #94 (each custom rule) uses wait 15m / window 15m, per item.
 */
object DelayedDisableGate {

    const val MASTER_WAIT_MS: Long = 2L * 60L * 60L * 1000L
    const val MASTER_WINDOW_MS: Long = 60L * 60L * 1000L
    const val RULE_WAIT_MS: Long = 15L * 60L * 1000L
    const val RULE_WINDOW_MS: Long = 15L * 60L * 1000L

    sealed class State {
        /** No request pending — the next attempt starts a fresh wait. */
        object Idle : State()

        /** Wait timer running; [remainingMs] until the window opens. */
        data class Waiting(val remainingMs: Long) : State()

        /** Window open; the action may be performed for [remainingMs] more. */
        data class WindowOpen(val remainingMs: Long) : State()

        /** Window passed unused — restriction is back; start over. */
        object Expired : State()
    }

    fun state(
        requestAtMs: Long,
        waitMs: Long,
        windowMs: Long,
        nowMs: Long
    ): State {
        if (requestAtMs <= 0L) return State.Idle
        // Clock moved backwards: never credit time that has not passed;
        // the full wait still stands.
        val elapsed = (nowMs - requestAtMs).coerceAtLeast(0L)
        return when {
            elapsed < waitMs -> State.Waiting(waitMs - elapsed)
            elapsed < waitMs + windowMs ->
                State.WindowOpen(waitMs + windowMs - elapsed)
            else -> State.Expired
        }
    }

    fun masterState(requestAtMs: Long, nowMs: Long): State =
        state(requestAtMs, MASTER_WAIT_MS, MASTER_WINDOW_MS, nowMs)

    fun ruleState(requestAtMs: Long, nowMs: Long): State =
        state(requestAtMs, RULE_WAIT_MS, RULE_WINDOW_MS, nowMs)

    /** True only while the action window is open. */
    fun canActNow(requestAtMs: Long, waitMs: Long, windowMs: Long, nowMs: Long): Boolean =
        state(requestAtMs, waitMs, windowMs, nowMs) is State.WindowOpen

    /**
     * Compact bilingual countdown, e.g. "1h 59m" / "۱۴ دقیقه ۵۹ ثانیه".
     * Seconds are shown only under 10 minutes so the last stretch ticks.
     */
    fun formatRemaining(remainingMs: Long, persian: Boolean): String {
        val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        fun num(value: Long): String =
            if (persian) JalaliCalendar.toPersianDigits(value.toString())
            else value.toString()
        return when {
            hours > 0L -> if (persian) "${num(hours)} ساعت و ${num(minutes)} دقیقه"
            else "${num(hours)}h ${num(minutes)}m"
            minutes >= 10L -> if (persian) "${num(minutes)} دقیقه" else "${num(minutes)}m"
            minutes > 0L -> if (persian) "${num(minutes)} دقیقه و ${num(seconds)} ثانیه"
            else "${num(minutes)}m ${num(seconds)}s"
            else -> if (persian) "${num(seconds)} ثانیه" else "${num(seconds)}s"
        }
    }
}
