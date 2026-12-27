package com.digitaldope.support.update

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.digitaldope.support.background.BackgroundSupport
import com.digitaldope.support.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object UpdateNotices {
    private val notificationMutex = Mutex()

    @SuppressLint("MissingPermission")
    fun observe(context: Context, scope: CoroutineScope) = scope.launch {
        val app = context.applicationContext
        val version = AppUpdates.installedVersion(app)
        val prefs = app.getSharedPreferences("update_notices", Context.MODE_PRIVATE)
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("app_updates", tr("App-updates"), NotificationManager.IMPORTANCE_HIGH))
        while (isActive) {
            try {
                AppUpdates.observe(version).collect { update -> notificationMutex.withLock {
                    if (update == null || !AppUpdates.isNewer(update, version)) {
                        NotificationManagerCompat.from(app).cancel(8203)
                        return@withLock
                    }
                    if (!update.apkUrl.startsWith("https://") || !BackgroundSupport.notificationsAllowed(app) ||
                        prefs.getInt("notified_version", 0) >= update.versionCode) return@withLock
                    val open = PendingIntent.getActivity(app, 8203, Intent(app, UpdateActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    try {
                        NotificationManagerCompat.from(app).notify(8203,
                            NotificationCompat.Builder(app, "app_updates")
                                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                                .setContentTitle(tr("Nieuwe versie beschikbaar"))
                                .setContentText(tr("Versie") + " " + update.versionName)
                                .setContentIntent(open).addAction(0, tr("Bijwerken"), open)
                                .setAutoCancel(true).setOnlyAlertOnce(true)
                                .setPriority(NotificationCompat.PRIORITY_HIGH).build())
                    } catch (_: SecurityException) {
                        return@withLock
                    }
                    prefs.edit().putInt("notified_version", update.versionCode).apply()
                } }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { delay(30_000) }
        }
    }
}
