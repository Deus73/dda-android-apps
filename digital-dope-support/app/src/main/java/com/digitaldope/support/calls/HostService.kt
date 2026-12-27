package com.digitaldope.support.calls

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.digitaldope.support.R
import com.digitaldope.support.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Keeps this device reachable for support. It listens for requests while the app
 * runs, and asks the person at the device before a screen share starts.
 */
class HostService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handled = mutableSetOf<String>()
    private val shown = mutableSetOf<String>()
    private var listening: kotlinx.coroutines.Job? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DECLINE) {
            val id = intent.getStringExtra(EXTRA_SESSION)
            if (id != null) {
                scope.launch { runCatching { SessionRepository.decline(id) } }
                NotificationManagerCompat.from(this).cancel(notificationTag(id), NOTIFICATION_REQUEST)
            }
            return START_STICKY
        }
        Notifications.ensureChannels(this)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_HOST,
            hostNotification(),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        // Listen again on every start, so requests that arrived while notifications
        // were not allowed are shown once they are.
        listening?.cancel()
        listening = scope.launch {
            SessionRepository.incomingRequests().catch { }.collect { requests ->
                // A request that is no longer open (answered, cancelled or expired) is removed from the list.
                val open = requests.map { it.id }.toSet()
                val gone = shown.filter { it !in open }
                gone.forEach { id ->
                    NotificationManagerCompat.from(this@HostService).cancel(notificationTag(id), NOTIFICATION_REQUEST)
                    shown.remove(id)
                }
                requests.forEach { handleRequest(it) }
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private suspend fun handleRequest(session: Session) {
        if (handled.contains(session.id)) return
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        handled.add(session.id)
        shown.add(session.id)
        val trusted = runCatching { SessionRepository.isTrusted(session.viewerUid) }.getOrDefault(false)
        val allow = PendingIntent.getActivity(
            this,
            session.id.hashCode(),
            Intent(this, ShareRequestActivity::class.java)
                .putExtra(ShareRequestActivity.EXTRA_SESSION, session.id)
                .putExtra(ShareRequestActivity.EXTRA_VIEWER, session.viewerUid)
                .putExtra(ShareRequestActivity.EXTRA_VIEWER_EMAIL, session.viewerEmail)
                .putExtra(ShareRequestActivity.EXTRA_FIRST_TIME, !trusted)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val decline = PendingIntent.getService(
            this,
            session.id.hashCode() + 1,
            Intent(this, HostService::class.java)
                .setAction(ACTION_DECLINE)
                .putExtra(EXTRA_SESSION, session.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = if (trusted) {
            tr("Bekende persoon vraagt om je scherm te bekijken.")
        } else {
            tr("Nieuwe persoon vraagt om je scherm te bekijken. Alleen toestaan als je deze persoon kent.")
        }
        val notification = NotificationCompat.Builder(this, Notifications.CHANNEL_REQUESTS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(tr("Verzoek om hulp"))
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .addAction(0, if (trusted) tr("Scherm delen") else tr("Toestaan"), allow)
            .addAction(0, tr("Weigeren"), decline)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(notificationTag(session.id), NOTIFICATION_REQUEST, notification)
        } catch (_: SecurityException) {}
    }

    private fun hostNotification() = NotificationCompat.Builder(this, Notifications.CHANNEL_HOST)
        .setSmallIcon(R.drawable.ic_notif)
        .setContentTitle(tr("Klaar voor ondersteuning"))
        .setContentText(tr("Verzoeken om hulp komen hier binnen."))
        .setOngoing(true)
        .build()

    override fun onDestroy() {
        listening?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_DECLINE = "com.digitaldope.support.calls.DECLINE"
        const val EXTRA_SESSION = "session"
        private const val NOTIFICATION_HOST = 2100
        private const val NOTIFICATION_REQUEST = 2101

        private fun notificationTag(sessionId: String) = "request-$sessionId"

        private const val PREFS = "host"
        private const val KEY_ENABLED = "enabled"

        fun isEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

        /** Turns the listener on or off. The choice is remembered for the next start. */
        fun setEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
            if (enabled) start(context) else context.stopService(Intent(context, HostService::class.java))
        }

        fun start(context: Context) {
            if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser == null ||
                !com.digitaldope.support.background.BackgroundSupport.enabled(context) ||
                !com.digitaldope.support.background.BackgroundSupport.notificationsAllowed(context)) return
            runCatching { context.startForegroundService(Intent(context, HostService::class.java)) }
        }
    }
}
