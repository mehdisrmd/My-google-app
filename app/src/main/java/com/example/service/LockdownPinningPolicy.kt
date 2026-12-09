package com.example.service

/**
 * How far a running lock reaches, decided by the TRIGGER that started
 * it and stored with the lock (see ShieldPreferences.startLockdown).
 *
 * Batch 6 (#64/#65) split this from the Strict Lock Mode toggle:
 *  - [SINGLE_APP]: a per-app daily time limit expired. ONLY that app
 *    is unusable; the rest of the phone stays fully accessible, even
 *    while Strict Lock Mode is on (#64).
 *  - [FULL_DEVICE]: a severe trigger — adult content was opened, or a
 *    blocked keyword was seen on screen. The user can access NOTHING
 *    but the restriction page until the timer ends, even while Strict
 *    Lock Mode is off (#65).
 *  - [FOLLOW_TOGGLE]: every other trigger (tamper guards, install
 *    guard, section rules, scheduled focus, panic). These keep the
 *    pre-batch-6 behavior: the Strict Lock Mode toggle decides.
 */
enum class LockScope { FULL_DEVICE, SINGLE_APP, FOLLOW_TOGGLE }

/**
 * #39 (batch 2): what "enforcing a running lock" means, split by the
 * Strict Lock Mode toggle — extended in batch 6 (#64/#65) with the
 * lock's own [LockScope], which wins over the toggle in both
 * directions: a SINGLE_APP lock never pins the phone (even with
 * Strict on), and a FULL_DEVICE lock always does (even with Strict
 * off). FOLLOW_TOGGLE locks keep the #39 semantics unchanged.
 *
 * Pure decisions so the semantics are unit-testable; the service feeds
 * them the live values.
 */
object LockdownPinningPolicy {

    /** True when the whole phone stays pinned to the block screen for the lock's whole duration. */
    fun shouldPinWholePhone(strictModeEnabled: Boolean, scope: LockScope): Boolean =
        when (scope) {
            LockScope.FULL_DEVICE -> true
            LockScope.SINGLE_APP -> false
            LockScope.FOLLOW_TOGGLE -> strictModeEnabled
        }

    /**
     * When the phone is NOT pinned whole: the block page is re-shown
     * only when the lock's own offending app is the foreground app.
     * Locks that recorded no package (scheduled focus, voluntary
     * panic) never re-block an app. FULL_DEVICE locks never take this
     * path — pinning already covers every app.
     */
    fun shouldReblockForegroundApp(
        strictModeEnabled: Boolean,
        scope: LockScope,
        activeLockPackage: String?,
        foregroundPackage: String?
    ): Boolean {
        if (activeLockPackage.isNullOrBlank() || foregroundPackage.isNullOrBlank()) return false
        return when (scope) {
            LockScope.FULL_DEVICE -> false
            LockScope.SINGLE_APP -> activeLockPackage == foregroundPackage
            LockScope.FOLLOW_TOGGLE ->
                !strictModeEnabled && activeLockPackage == foregroundPackage
        }
    }
}
