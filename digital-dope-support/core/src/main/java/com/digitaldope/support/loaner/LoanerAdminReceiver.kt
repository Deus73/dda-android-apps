package com.digitaldope.support.loaner

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast

class LoanerAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(context, "DDA leentoestel-beheer ingeschakeld", Toast.LENGTH_SHORT).show()
        if (LoanerStore.isEnabled(context)) LoanerHardening.apply(context)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Toast.makeText(context, "DDA leentoestel-beheer uitgeschakeld", Toast.LENGTH_SHORT).show()
    }

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        if (LoanerStore.isEnabled(context)) LoanerHardening.apply(context)
    }

    override fun onLockTaskModeEntering(context: Context, intent: Intent, pkg: String) {
        // no-op
    }

    override fun onLockTaskModeExiting(context: Context, intent: Intent) {
        if (LoanerStore.isLocked(context)) {
            LoanerLockActivity.show(context)
        }
    }

    companion object {
        fun componentName(context: Context): ComponentName = ComponentName(context, LoanerAdminReceiver::class.java)
    }
}
