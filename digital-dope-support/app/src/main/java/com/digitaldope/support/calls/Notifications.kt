package com.digitaldope.support.calls

import com.digitaldope.support.i18n.tr

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object Notifications {
    const val CHANNEL_REQUESTS = "calls_requests"
    const val CHANNEL_ACTIVE = "calls_active"
    const val CHANNEL_HOST = "calls_host"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REQUESTS, tr("Verzoeken om hulp"), NotificationManager.IMPORTANCE_HIGH),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ACTIVE, tr("Schermdeling actief"), NotificationManager.IMPORTANCE_LOW),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_HOST, tr("Klaar voor ondersteuning"), NotificationManager.IMPORTANCE_MIN),
        )
    }
}
