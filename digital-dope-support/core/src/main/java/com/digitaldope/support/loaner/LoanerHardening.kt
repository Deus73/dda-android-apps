package com.digitaldope.support.loaner

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.UserManager

object LoanerHardening {
    fun isDeviceOwner(context: Context): Boolean {
        val dpm = dpm(context)
        return runCatching { dpm.isDeviceOwnerApp(context.packageName) }.getOrDefault(false)
    }

    fun isAdminActive(context: Context): Boolean = dpm(context).isAdminActive(admin(context))

    fun apply(context: Context) {
        val dpm = dpm(context)
        val admin = admin(context)
        val pkg = context.packageName
        if (!runCatching { dpm.isDeviceOwnerApp(pkg) }.getOrDefault(false)) return

        runCatching { dpm.setLockTaskPackages(admin, arrayOf(pkg)) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val features = DevicePolicyManager.LOCK_TASK_FEATURE_NONE or
                    DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or
                    DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS or
                    DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD
                dpm.setLockTaskFeatures(admin, features)
            }
        }

        // Keep app installed and running on owned loaner devices.
        runCatching { dpm.setUninstallBlocked(admin, pkg, true) }
        runCatching { dpm.setCameraDisabled(admin, false) }

        // Reduce easy bypasses where supported.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { dpm.setKeyguardDisabled(admin, false) }
            runCatching { dpm.setStatusBarDisabled(admin, false) } // allow status for emergencies/notifications; lock screen itself blocks
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            runCatching {
                dpm.addUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET)
            }
            runCatching {
                dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            }
        }
    }

    fun relax(context: Context) {
        val dpm = dpm(context)
        val admin = admin(context)
        val pkg = context.packageName
        if (!runCatching { dpm.isDeviceOwnerApp(pkg) }.getOrDefault(false)) return
        runCatching { dpm.setUninstallBlocked(admin, pkg, false) }
        runCatching { dpm.clearPackagePersistentPreferredActivities(admin, pkg) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            runCatching { dpm.clearUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET) }
            runCatching { dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT) }
        }
    }

    fun admin(context: Context): ComponentName = LoanerAdminReceiver.componentName(context)
    private fun dpm(context: Context): DevicePolicyManager =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
}
