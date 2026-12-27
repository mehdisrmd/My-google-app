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
        val s = DelayedDisableGate.masterState(t0, t0 + 30 * minute)
        assertEquals(DelayedDisableGate.State.Waiting(90 * minute), s)
        assertFalse(
            DelayedDisableGate.canActNow(
                t0, DelayedDisableGate.MASTER_WAIT_MS,
                DelayedDisableGate.MASTER_WINDOW_MS, t0 + 119 * minute
            )
        )
    }

    @Test
    fun `master - window opens at 2h and lasts 1h`() {
        assertEquals(
            DelayedDisableGate.State.WindowOpen(hour),
            DelayedDisableGate.masterState(t0, t0 + 2 * hour)
        )
        assertEquals(
            DelayedDisableGate.State.WindowOpen(minute),
            DelayedDisableGate.masterState(t0, t0 + 2 * hour + 59 * minute)
        )
        assertTrue(
            DelayedDisableGate.canActNow(
                t0, DelayedDisableGate.MASTER_WAIT_MS,
                DelayedDisableGate.MASTER_WINDOW_MS, t0 + 2 * hour + 30 * minute
            )
        )
    }

    @Test
    fun `master - unused window expires and restriction returns`() {
        assertEquals(
            DelayedDisableGate.State.Expired,
            DelayedDisableGate.masterState(t0, t0 + 3 * hour)
        )
        assertEquals(
            DelayedDisableGate.State.Expired,
            DelayedDisableGate.masterState(t0, t0 + 24 * hour)
        )
        // A fresh request after expiry starts the full 2h wait again.
        val t1 = t0 + 24 * hour
        assertEquals(
            DelayedDisableGate.State.Waiting(2 * hour),
            DelayedDisableGate.masterState(t1, t1)
        )
    }

    @Test
    fun `rule - 15m wait then 15m window then expired`() {
        assertEquals(
            DelayedDisableGate.State.Waiting(15 * minute),
            DelayedDisableGate.ruleState(t0, t0)
        )
        assertEquals(
            DelayedDisableGate.State.Waiting(minute),
            DelayedDisableGate.ruleState(t0, t0 + 14 * minute)
        )
        assertEquals(
            DelayedDisableGate.State.WindowOpen(15 * minute),
            DelayedDisableGate.ruleState(t0, t0 + 15 * minute)
        )
        assertEquals(
            DelayedDisableGate.State.WindowOpen(minute),
            DelayedDisableGate.ruleState(t0, t0 + 29 * minute)
        )
        assertEquals(
            DelayedDisableGate.State.Expired,
            DelayedDisableGate.ruleState(t0, t0 + 30 * minute)
        )
    }

    @Test
    fun `per-item independence - one item in window, another still waiting`() {
        val itemARequest = t0
        val itemBRequest = t0 + 10 * minute
        val now = t0 + 16 * minute
        assertTrue(DelayedDisableGate.ruleState(itemARequest, now)
            is DelayedDisableGate.State.WindowOpen)
        assertEquals(
            DelayedDisableGate.State.Waiting(9 * minute),
            DelayedDisableGate.ruleState(itemBRequest, now)
        )
        // A third item never requested stays idle.
        assertEquals(
            DelayedDisableGate.State.Idle,
            DelayedDisableGate.ruleState(0L, now)
        )
    }

    @Test
    fun `clock moved backwards never credits unpassed time`() {
        assertEquals(
            DelayedDisableGate.State.Waiting(2 * hour),
            DelayedDisableGate.masterState(t0, t0 - hour)
        )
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
