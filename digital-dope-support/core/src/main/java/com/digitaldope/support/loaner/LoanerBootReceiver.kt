package com.digitaldope.support.loaner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class LoanerBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_LOCKED_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON") {
            if (LoanerStore.isEnabled(context)) {
                LoanerService.start(context)
                if (LoanerStore.isLocked(context)) {
                    LoanerLockActivity.show(context)
                }
            }
        }
    }
}
