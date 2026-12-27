package com.digitaldope.support.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.digitaldope.support.i18n.AppLanguage
import com.digitaldope.support.i18n.tr
import com.digitaldope.support.tickets.TicketsRepository
import com.digitaldope.support.tickets.TicketStatus
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object BackgroundSupport {
    private fun prefs(context: Context) = context.getSharedPreferences("background_support", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("enabled", true)
    fun notificationsAllowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("enabled", enabled).apply()
        if (enabled) start(context) else {
            context.stopService(Intent(context, SupportKeepAliveService::class.java))
            if (context.packageName == "com.digitaldope.support") context.stopService(Intent().setClassName(context.packageName, "com.digitaldope.support.calls.HostService"))
        }
    }

    fun start(context: Context): Boolean {
        if (!enabled(context) || FirebaseAuth.getInstance().currentUser == null || !notificationsAllowed(context)) return false
        return runCatching {
            ContextCompat.startForegroundService(context, Intent(context, SupportKeepAliveService::class.java))
            if (context.packageName == "com.digitaldope.support" && !com.digitaldope.support.ui.isTelevision(context) &&
                context.getSharedPreferences("host", Context.MODE_PRIVATE).getBoolean("enabled", true)) {
                ContextCompat.startForegroundService(context, Intent().setClassName(context.packageName, "com.digitaldope.support.calls.HostService"))
            }
            prefs(context).edit().putBoolean("activated", true).apply()
            true
        }.getOrDefault(false)
    }

    fun resumeAfterBoot(context: Context) {
        if (prefs(context).getBoolean("activated", false)) start(context)
    }
}

class SupportBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) BackgroundSupport.resumeAfterBoot(context)
    }
}

class SupportKeepAliveService : Service() {
    private val popup by lazy { TvMessageOverlay(this) }
    private val popupPrefs by lazy { getSharedPreferences("background_support", Context.MODE_PRIVATE) }
    private val popupPrefListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "tv_message_popup" && !TvPopupPrefs.enabled(this)) popup.dismiss()
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = false
    private var uid: String? = null
    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        if (uid != null && auth.currentUser?.uid != uid) {
            if (packageName == "com.digitaldope.support") stopService(Intent().setClassName(packageName, "com.digitaldope.support.calls.HostService"))
            stopSelf()
        }
    }
    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        popupPrefs.registerOnSharedPreferenceChangeListener(popupPrefListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop-background") {
            BackgroundSupport.setEnabled(this, false)
            stopSelf()
            return START_NOT_STICKY
        }
        AppLanguage.load(this)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("support_background", tr("Achtergrondmodus"), NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel("support_messages", tr("Berichten"), NotificationManager.IMPORTANCE_DEFAULT))
        val stop = PendingIntent.getService(this, 8201, Intent(this, SupportKeepAliveService::class.java).setAction("stop-background"), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, "support_background")
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(tr("Support actief op de achtergrond"))
            .setContentText(tr("Bereikbaar voor berichten. Start automatisch na toestelherstart."))
            .setContentIntent(openApp())
            .setOngoing(true)
            .addAction(0, tr("Stoppen"), stop)
            .build()
        ServiceCompat.startForeground(this, 8200, notification,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        val auth = FirebaseAuth.getInstance()
        if (!BackgroundSupport.enabled(this) || auth.currentUser == null || !BackgroundSupport.notificationsAllowed(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (started) return START_STICKY
        started = true
        uid = auth.currentUser?.uid
        auth.addAuthStateListener(authListener)
        com.digitaldope.support.update.UpdateNotices.observe(this, scope)
        scope.launch {
            val staff = packageName.endsWith(".staff")
            if (staff) {
                while (isActive) {
                    val allowed = runCatching { TicketsRepository.isSupport() }.getOrNull()
                    if (allowed == false) { stopSelf(); return@launch }
                    if (allowed == true) break
                    delay(30_000)
                }
            }
            launch {
                while (isActive) {
                    runCatching {
                        val info = packageManager.getPackageInfo(packageName, 0)
                        TicketsRepository.heartbeat(
                            appVersionName = info.versionName,
                            appVersionCode = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info).toInt(),
                            appPackage = packageName,
                        )
                    }
                    delay(60_000)
                }
            }
            while (isActive) {
                try {
                    var initial = true
                    val seen = mutableMapOf<String, Long?>()
                    TicketsRepository.tickets(staff).collect { tickets ->
                        tickets.forEach { ticket ->
                            val changed = seen[ticket.id] != ticket.updatedAtMillis
                            seen[ticket.id] = ticket.updatedAtMillis
                            val incoming = if (staff) ticket.status in listOf(TicketStatus.OPEN, TicketStatus.WAITING_SUPPORT)
                                else ticket.status == TicketStatus.WAITING_CUSTOMER
                            if (!initial && changed && incoming && !ticket.lastMessage.isNullOrBlank() && BackgroundSupport.notificationsAllowed(this@SupportKeepAliveService)) {
                                if (com.digitaldope.support.ui.isTelevision(this@SupportKeepAliveService)) {
                                    popup.show(ticket.title, ticket.lastMessage)
                                }
                                NotificationManagerCompat.from(this@SupportKeepAliveService).notify("ticket-${ticket.id}", 8202,
                                    NotificationCompat.Builder(this@SupportKeepAliveService, "support_messages")
                                        .setSmallIcon(android.R.drawable.stat_notify_chat).setContentTitle(ticket.title)
                                        .setContentText(ticket.lastMessage).setContentIntent(openApp()).setAutoCancel(true).build())
                            }
                        }
                        initial = false
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { delay(30_000) }
            }
        }
        return START_STICKY
    }

    private fun openApp(): PendingIntent? = packageManager.getLaunchIntentForPackage(packageName)?.let {
        PendingIntent.getActivity(this, 8200, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    override fun onDestroy() {
        popupPrefs.unregisterOnSharedPreferenceChangeListener(popupPrefListener)
        popup.dismiss()
        FirebaseAuth.getInstance().removeAuthStateListener(authListener)
        scope.cancel()
        super.onDestroy()
    }
}
