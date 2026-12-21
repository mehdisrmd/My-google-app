package com.example.deviceowner

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.UserManager
import android.util.Log
import com.example.data.preferences.ShieldPreferences

/**
 * DevicePolicyManager wrapper for the Device Owner protection (item #11).
 *
 * All decisions come from the pure [DeviceOwnerPolicy]; this object only
 * reads the live system state and performs the DPM calls. Every call is
 * guarded twice — by the owner check (the DPM restriction APIs throw
 * SecurityException for anyone who is not the device/profile owner) and
 * by try/catch (a failed call must never crash the app or the
 * accessibility service; the next reconcile retries it).
 *
 * [reconcile] is the single entry point and is idempotent: it computes
 * the desired restriction set from (isDeviceOwner × stored toggle) and
 * drives DPM to exactly that state. It runs at app start, at
 * accessibility-service start, from the admin receiver callbacks, and
 * whenever the settings toggle flips — so the applied state survives
 * reboots and process death and self-heals if anything drifts.
 */
object DeviceOwnerManager {

    private const val TAG = "DeviceOwnerManager"

    /** The admin component every DPM call is attributed to. */
    fun adminComponent(context: Context): ComponentName =
        ComponentName(context.applicationContext, ShieldDeviceAdminReceiver::class.java)

    private fun dpm(context: Context): DevicePolicyManager? =
        context.getSystemService(DevicePolicyManager::class.java)

    fun isDeviceOwner(context: Context): Boolean = try {
        dpm(context)?.isDeviceOwnerApp(context.packageName) == true
    } catch (e: Exception) {
        false
    }

    fun isProfileOwner(context: Context): Boolean = try {
        dpm(context)?.isProfileOwnerApp(context.packageName) == true
    } catch (e: Exception) {
        false
    }

    fun isAdminActive(context: Context): Boolean = try {
        dpm(context)?.isAdminActive(adminComponent(context)) == true
    } catch (e: Exception) {
        false
    }

    /** The app's current standing, for the settings UI's honest status. */
    fun status(context: Context): DeviceOwnerPolicy.Status =
        DeviceOwnerPolicy.statusFor(
            isDeviceOwner = isDeviceOwner(context),
            isProfileOwner = isProfileOwner(context),
            isAdminActive = isAdminActive(context)
        )

    /**
     * #85 (batch 7): suspend/unsuspend one package — ONLY when usafe
     * already IS device owner. This never expands Device Owner scope
     * (#45 stays as-is); without device ownership it is a no-op and
     * the caller falls back to best-effort background kill.
     * A suspended app cannot run or play audio in the background.
     */
    fun setPackageSuspended(context: Context, packageName: String, suspended: Boolean): Boolean {
        if (!isDeviceOwner(context)) return false
        return try {
            val failed = dpm(context)?.setPackagesSuspended(
                adminComponent(context), arrayOf(packageName), suspended
            )
            failed.isNullOrEmpty()
        } catch (e: Exception) {
            Log.w(TAG, "setPackagesSuspended failed for $packageName", e)
            false
        }
    }

    /** Reconcile using the toggle choices stored in preferences. */
    fun reconcile(context: Context) {
        val prefs = ShieldPreferences(context)
        reconcile(
            context,
            toggleEnabled = prefs.getIsDeviceOwnerProtectionEnabled(),
            vpnBlockEnabled = prefs.getIsVpnConfigBlockEnabled(),
            forceStopGuardEnabled = prefs.getIsForceStopGuardEnabled()
        )
    }

    /**
     * Drive DPM to the state [DeviceOwnerPolicy.desiredRestrictions]
     * prescribes. When the app is not the Device Owner there is nothing
     * to apply AND nothing of ours left to clear (Android drops an
     * ex-owner's restrictions itself), so the method returns quietly.
     */
    fun reconcile(
        context: Context,
        toggleEnabled: Boolean,
        vpnBlockEnabled: Boolean = false,
        forceStopGuardEnabled: Boolean = false
    ) {
        val manager = dpm(context) ?: return
        if (!isDeviceOwner(context)) return

        val admin = adminComponent(context)
        val desired = DeviceOwnerPolicy.desiredRestrictions(
            isDeviceOwner = true,
            toggleEnabled = toggleEnabled,
            vpnBlockEnabled = vpnBlockEnabled,
            forceStopGuardEnabled = forceStopGuardEnabled
        )

        // 1. Uninstall block for X Blocker's own package — covers both
        //    the Settings uninstall button and `adb uninstall`.
        try {
            manager.setUninstallBlocked(
                admin,
                context.packageName,
                DeviceOwnerPolicy.Restriction.BLOCK_OWN_UNINSTALL in desired
            )
        } catch (e: Exception) {
            Log.w(TAG, "setUninstallBlocked reconcile failed", e)
        }

        // 2. USB debugging / ADB off while the protection is on, so no
        //    computer channel remains to bypass the on-device guards.
        try {
            if (DeviceOwnerPolicy.Restriction.DISALLOW_DEBUGGING in desired) {
                manager.addUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
            } else {
                manager.clearUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
            }
        } catch (e: Exception) {
            Log.w(TAG, "debugging-features restriction reconcile failed", e)
        }

        // 3. VPN configuration off while its own toggle (#42) is on, so
        //    no VPN can be set up to bypass the blocker.
        try {
            if (DeviceOwnerPolicy.Restriction.DISALLOW_CONFIG_VPN in desired) {
                manager.addUserRestriction(admin, UserManager.DISALLOW_CONFIG_VPN)
            } else {
                manager.clearUserRestriction(admin, UserManager.DISALLOW_CONFIG_VPN)
            }
        } catch (e: Exception) {
            Log.w(TAG, "config-vpn restriction reconcile failed", e)
        }

        // 4. Apps control off while the Force Stop guard (#45) is on.
        //    DISALLOW_APPS_CONTROL is the only Device Owner lever that
        //    covers Force Stop: it blocks modifying apps in Settings
        //    (force stop / clear data / uninstall) — for ALL apps, not
        //    just this one; see DeviceOwnerPolicy's note. Only this
        //    restriction is added/cleared here, exactly like the others.
        try {
            if (DeviceOwnerPolicy.Restriction.DISALLOW_APPS_CONTROL in desired) {
                manager.addUserRestriction(admin, UserManager.DISALLOW_APPS_CONTROL)
            } else {
                manager.clearUserRestriction(admin, UserManager.DISALLOW_APPS_CONTROL)
            }
        } catch (e: Exception) {
            Log.w(TAG, "apps-control restriction reconcile failed", e)
        }
    }
}
