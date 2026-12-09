package com.example.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #39 (batch 2): with Strict Lock Mode OFF a block must close only the
 * offending app — the whole-phone pinning is a strict-mode behavior.
 *
 * Batch 6 (#64/#65) adds the lock's own scope, which wins over the
 * toggle in both directions for the two triggers Mehdi ruled on:
 * per-app time limits (SINGLE_APP) and adult/keyword blocks
 * (FULL_DEVICE). FOLLOW_TOGGLE keeps the #39 semantics.
 */
class LockdownPinningPolicyTest {

    @Test
    fun strictMode_pinsWholePhone() {
        assertTrue(
            LockdownPinningPolicy.shouldPinWholePhone(
                strictModeEnabled = true,
                scope = LockScope.FOLLOW_TOGGLE
            )
        )
    }

    @Test
    fun nonStrictMode_neverPinsWholePhone() {
        assertFalse(
            LockdownPinningPolicy.shouldPinWholePhone(
                strictModeEnabled = false,
                scope = LockScope.FOLLOW_TOGGLE
            )
        )
    }

    @Test
    fun nonStrictMode_reblocksOnlyTheOffendingApp() {
        assertTrue(
            LockdownPinningPolicy.shouldReblockForegroundApp(
                strictModeEnabled = false,
                scope = LockScope.FOLLOW_TOGGLE,
                activeLockPackage = "com.android.chrome",
                foregroundPackage = "com.android.chrome"
            )
        )
        assertFalse(
            LockdownPinningPolicy.shouldReblockForegroundApp(
                strictModeEnabled = false,
                scope = LockScope.FOLLOW_TOGGLE,
                activeLockPackage = "com.android.chrome",
                foregroundPackage = "org.telegram.messenger"
            )
        )
    }

    @Test
    fun strictMode_reblockCheckStaysOff_becausePinningCoversIt() {
        assertFalse(
            LockdownPinningPolicy.shouldReblockForegroundApp(
                strictModeEnabled = true,
                scope = LockScope.FOLLOW_TOGGLE,
                activeLockPackage = "com.android.chrome",
                foregroundPackage = "com.android.chrome"
            )
        )
    }

    @Test
    fun locksWithoutAPackage_neverReblockAnApp() {
        // Scheduled focus / voluntary panic locks record no package.
        assertFalse(
            LockdownPinningPolicy.shouldReblockForegroundApp(
                strictModeEnabled = false,
                scope = LockScope.FOLLOW_TOGGLE,
                activeLockPackage = null,
                foregroundPackage = "com.android.chrome"
            )
        )
        assertFalse(
            LockdownPinningPolicy.shouldReblockForegroundApp(
                strictModeEnabled = false,
                scope = LockScope.FOLLOW_TOGGLE,
                activeLockPackage = "",
                foregroundPackage = "com.android.chrome"
            )
        )
        assertFalse(
            LockdownPinningPolicy.shouldReblockForegroundApp(
                strictModeEnabled = false,
                scope = LockScope.FOLLOW_TOGGLE,
                activeLockPackage = "com.android.chrome",
                foregroundPackage = null
            )
        )
    }

    // ---------------- Batch 6: lock scope wins over the toggle ----------------

    @Test
    fun singleAppScope_neverPinsWholePhone_evenWithStrictOn() {
        // #64: Telegram's time is up; the rest of the phone stays usable.
        assertFalse(
            LockdownPinningPolicy.shouldPinWholePhone(
                strictModeEnabled = true,
                scope = LockScope.SINGLE_APP
            )
        )
        assertFalse(
            LockdownPinningPolicy.shouldPinWholePhone(
                strictModeEnabled = false,
                scope = LockScope.SINGLE_APP
            )
        )
    }

    @Test
    fun singleAppScope_reblocksOnlyThatApp_evenWithStrictOn() {
        assertTrue(
            LockdownPinningPolicy.shouldReblockForegroundApp(
                strictModeEnabled = true,
                scope = LockScope.SINGLE_APP,
                activeLockPackage = "org.telegram.messenger",
                foregroundPackage = "org.telegram.messenger"
            )
        )
        assertFalse(
            LockdownPinningPolicy.shouldReblockForegroundApp(
                strictModeEnabled = true,
                scope = LockScope.SINGLE_APP,
                activeLockPackage = "org.telegram.messenger",
                foregroundPackage = "com.android.chrome"
            )
        )
    }

    @Test
    fun fullDeviceScope_pinsWholePhone_evenWithStrictOff() {
        // #65: adult content / blocked keyword — nothing else is
        // accessible until the timer ends.
        assertTrue(
            LockdownPinningPolicy.shouldPinWholePhone(
                strictModeEnabled = false,
                scope = LockScope.FULL_DEVICE
            )
        )
        assertTrue(
            LockdownPinningPolicy.shouldPinWholePhone(
                strictModeEnabled = true,
                scope = LockScope.FULL_DEVICE
            )
        )
    }

    @Test
    fun fullDeviceScope_reblockCheckStaysOff_becausePinningCoversIt() {
        assertFalse(
            LockdownPinningPolicy.shouldReblockForegroundApp(
                strictModeEnabled = false,
                scope = LockScope.FULL_DEVICE,
                activeLockPackage = "com.android.chrome",
                foregroundPackage = "com.android.chrome"
            )
        )
    }
}
