package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch 8 (#93/#94): wait -> window -> expired-restart state machine.
 * #93 master toggle: 2h wait, 1h window. #94 custom rules: 15m/15m,
 * independent per item (each item carries its own request timestamp).
 */
class DelayedDisableGateTest {

    private val minute = 60_000L
    private val hour = 60 * minute
    private val t0 = 1_700_000_000_000L

    @Test
    fun `no request is idle`() {
        assertEquals(
            DelayedDisableGate.State.Idle,
            DelayedDisableGate.masterState(0L, t0)
        )
        assertEquals(
            DelayedDisableGate.State.Idle,
            DelayedDisableGate.ruleState(0L, t0)
        )
    }

    @Test
    fun `master - waiting during the 2h, cannot act`() {
        val s = DelayedDisableGate.stateElapsed(30 * minute, DelayedDisableGate.MASTER_WAIT_MS, DelayedDisableGate.MASTER_WINDOW_MS)
        assertEquals(DelayedDisableGate.State.Waiting(90 * minute), s)
        assertFalse(
            DelayedDisableGate.stateElapsed(
                119 * minute, DelayedDisableGate.MASTER_WAIT_MS,
                DelayedDisableGate.MASTER_WINDOW_MS
            ) is DelayedDisableGate.State.WindowOpen
        )
    }

    @Test
    fun `master - window opens at 2h and lasts 1h`() {
        assertEquals(
            DelayedDisableGate.State.WindowOpen(hour),
            DelayedDisableGate.stateElapsed(2 * hour, DelayedDisableGate.MASTER_WAIT_MS, DelayedDisableGate.MASTER_WINDOW_MS)
        )
        assertEquals(
            DelayedDisableGate.State.WindowOpen(minute),
            DelayedDisableGate.stateElapsed(2 * hour + 59 * minute, DelayedDisableGate.MASTER_WAIT_MS, DelayedDisableGate.MASTER_WINDOW_MS)
        )
        assertTrue(
            DelayedDisableGate.stateElapsed(
                2 * hour + 30 * minute, DelayedDisableGate.MASTER_WAIT_MS,
                DelayedDisableGate.MASTER_WINDOW_MS
            ) is DelayedDisableGate.State.WindowOpen
        )
    }

    @Test
    fun `master - unused window expires and restriction returns`() {
        assertEquals(
            DelayedDisableGate.State.Expired,
            DelayedDisableGate.stateElapsed(3 * hour, DelayedDisableGate.MASTER_WAIT_MS, DelayedDisableGate.MASTER_WINDOW_MS)
        )
        assertEquals(
            DelayedDisableGate.State.Expired,
            DelayedDisableGate.stateElapsed(24 * hour, DelayedDisableGate.MASTER_WAIT_MS, DelayedDisableGate.MASTER_WINDOW_MS)
        )
        // A fresh request after expiry starts the full 2h wait again.
        assertEquals(
            DelayedDisableGate.State.Waiting(2 * hour),
            DelayedDisableGate.stateElapsed(0L, DelayedDisableGate.MASTER_WAIT_MS, DelayedDisableGate.MASTER_WINDOW_MS)
        )
    }

    @Test
    fun `rule - 15m wait then 15m window then expired`() {
        assertEquals(
            DelayedDisableGate.State.Waiting(15 * minute),
            DelayedDisableGate.stateElapsed(0L, DelayedDisableGate.RULE_WAIT_MS, DelayedDisableGate.RULE_WINDOW_MS)
        )
        assertEquals(
            DelayedDisableGate.State.Waiting(minute),
            DelayedDisableGate.stateElapsed(14 * minute, DelayedDisableGate.RULE_WAIT_MS, DelayedDisableGate.RULE_WINDOW_MS)
        )
        assertEquals(
            DelayedDisableGate.State.WindowOpen(15 * minute),
            DelayedDisableGate.stateElapsed(15 * minute, DelayedDisableGate.RULE_WAIT_MS, DelayedDisableGate.RULE_WINDOW_MS)
        )
        assertEquals(
            DelayedDisableGate.State.WindowOpen(minute),
            DelayedDisableGate.stateElapsed(29 * minute, DelayedDisableGate.RULE_WAIT_MS, DelayedDisableGate.RULE_WINDOW_MS)
        )
        assertEquals(
            DelayedDisableGate.State.Expired,
            DelayedDisableGate.stateElapsed(30 * minute, DelayedDisableGate.RULE_WAIT_MS, DelayedDisableGate.RULE_WINDOW_MS)
        )
    }

    @Test
    fun `per-item independence - one item in window, another still waiting`() {
        assertTrue(DelayedDisableGate.stateElapsed(16 * minute, DelayedDisableGate.RULE_WAIT_MS, DelayedDisableGate.RULE_WINDOW_MS)
            is DelayedDisableGate.State.WindowOpen)
        assertEquals(
            DelayedDisableGate.State.Waiting(9 * minute),
            DelayedDisableGate.stateElapsed(6 * minute, DelayedDisableGate.RULE_WAIT_MS, DelayedDisableGate.RULE_WINDOW_MS)
        )
        // A third item never requested stays idle.
        assertEquals(
            DelayedDisableGate.State.Idle,
            DelayedDisableGate.ruleState(0L, t0)
        )
    }

    @Test
    fun `clock moved backwards never credits unpassed time`() {
        assertEquals(
            DelayedDisableGate.State.Waiting(2 * hour),
            DelayedDisableGate.stateElapsed(-hour, DelayedDisableGate.MASTER_WAIT_MS, DelayedDisableGate.MASTER_WINDOW_MS)
        )
    }

    @Test
    fun `legacy wall-clock request cannot be opened by advancing clock`() {
        // Positive (wall-clock) anchors are untrusted and expire;
        // a fresh monotonic request is required.
        assertEquals(
            DelayedDisableGate.State.Expired,
            DelayedDisableGate.masterState(t0, t0 + 24 * hour)
        )
        assertTrue(DelayedDisableGate.encodeRequest(123_456L) < 0L)
    }

    @Test
    fun `format remaining bilingual`() {
        assertEquals("1h 59m", DelayedDisableGate.formatRemaining(119 * minute, false))
        assertEquals("14m", DelayedDisableGate.formatRemaining(14 * minute + 59_000L, false))
        assertEquals("5m 30s", DelayedDisableGate.formatRemaining(5 * minute + 30_000L, false))
        assertTrue(DelayedDisableGate.formatRemaining(90 * minute, true).contains("ساعت"))
        assertTrue(DelayedDisableGate.formatRemaining(5 * minute, true).contains("دقیقه"))
    }
}
