package com.digitaldope.support.loaner

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.digitaldope.support.core.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LoanerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var listenJob: Job? = null
    private var commandsJob: Job? = null
    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null
    private var ringtone: Ringtone? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        startForeground(NOTIF_ID, buildNotification("Leentoestel-beveiliging actief"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            ACTION_STOP_ALARM -> stopAlarm()
            ACTION_REFRESH -> refresh()
            ACTION_LOCATE_NOW -> locateNow()
            else -> refresh()
        }
        return START_STICKY
    }

    private fun refresh() {
        val cfg = LoanerStore.get(this)
        if (!cfg.enabled) {
            stopAlarm()
            stopLocationUpdates()
            runCatching { LoanerHardening.relax(this) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        runCatching { LoanerHardening.apply(this) }
        startForeground(NOTIF_ID, buildNotification(if (cfg.locked) "Leentoestel vergrendeld" else "Leentoestel-beveiliging actief"))
        if (cfg.locked) LoanerLockActivity.show(this)
        startLocationUpdates(cfg.locationIntervalMinutes)
        startListening()
    }

    private fun startListening() {
        val uid = LoanerRepository.currentUid() ?: return
        if (listenJob == null) {
            listenJob = scope.launch {
                LoanerRepository.observeConfig(uid).collect { remote ->
                    if (remote == null) return@collect
                    val local = LoanerStore.get(this@LoanerService)
                    val merged = local.copy(
                        enabled = remote.enabled,
                        locked = remote.locked,
                        message = remote.message,
                        ownerContact = remote.ownerContact,
                        locationIntervalMinutes = remote.locationIntervalMinutes,
                        deviceName = remote.deviceName.ifBlank { local.deviceName },
                    )
                    LoanerStore.save(this@LoanerService, merged)
                    handler.post { refresh() }
                }
            }
        }
        if (commandsJob == null) {
            commandsJob = scope.launch {
                LoanerRepository.observeCommands(uid).collect { commands ->
                    for (cmd in commands) {
                        handleCommand(uid, cmd)
                    }
                }
            }
        }
    }

    private suspend fun handleCommand(uid: String, cmd: LoanerCommand) {
        when (cmd.type) {
            LoanerCommandType.LOCK -> {
                LoanerStore.setLocked(this, true)
                runCatching { LoanerRepository.setLocked(uid, true) }
                handler.post { LoanerLockActivity.show(this) }
            }
            LoanerCommandType.UNLOCK -> {
                LoanerStore.setLocked(this, false)
                runCatching { LoanerRepository.setLocked(uid, false) }
                stopAlarm()
            }
            LoanerCommandType.MESSAGE -> {
                val current = LoanerStore.get(this)
                val updated = current.copy(
                    message = cmd.message ?: current.message,
                    ownerContact = cmd.ownerContact ?: current.ownerContact,
                )
                LoanerStore.save(this, updated)
                runCatching { LoanerRepository.setConfig(uid, updated) }
                if (LoanerStore.isLocked(this)) handler.post { LoanerLockActivity.show(this) }
            }
            LoanerCommandType.LOCATE -> handler.post { locateNow() }
            LoanerCommandType.ALARM -> handler.post { startAlarm() }
            LoanerCommandType.ALARM_STOP -> handler.post { stopAlarm() }
            LoanerCommandType.PHOTO -> {
                handler.post {
                    val i = Intent(this, LoanerLockActivity::class.java)
                        .putExtra("capturePhoto", true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    startActivity(i)
                }
            }
            LoanerCommandType.VIDEO -> {
                handler.post {
                    val i = Intent(this, LoanerLockActivity::class.java)
                        .putExtra("captureVideo", true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    startActivity(i)
                }
            }
            LoanerCommandType.INSTALL_URL, LoanerCommandType.OPEN_URL -> {
                val url = cmd.url
                if (!url.isNullOrBlank()) {
                    handler.post {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(intent)
                        }
                    }
                }
            }
        }
        runCatching { LoanerRepository.markCommandHandled(uid, cmd.id) }
    }

    private fun startLocationUpdates(intervalMinutes: Int) {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationManager = lm
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return
        stopLocationUpdates(onlyListener = true)
        val listener = LocationListener { location -> sendLocation(location) }
        locationListener = listener
        val intervalMs = LoanerDefaults.clampInterval(intervalMinutes) * 60_000L
        val provider = when {
            fine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            fine -> LocationManager.GPS_PROVIDER
            else -> LocationManager.NETWORK_PROVIDER
        }
        runCatching { lm.requestLocationUpdates(provider, intervalMs, 10f, listener, Looper.getMainLooper()) }
        // also push last known now
        runCatching {
            val last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (last != null) sendLocation(last)
        }
    }

    private fun locateNow() {
        val lm = locationManager ?: (getSystemService(Context.LOCATION_SERVICE) as LocationManager)
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return
        runCatching {
            val last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (last != null) sendLocation(last)
        }
    }

    private fun sendLocation(location: Location) {
        val uid = LoanerRepository.currentUid() ?: return
        scope.launch {
            runCatching { LoanerRepository.updateLocation(uid, location.latitude, location.longitude, if (location.hasAccuracy()) location.accuracy else null) }
        }
    }

    private fun stopLocationUpdates(onlyListener: Boolean = false) {
        val lm = locationManager
        val l = locationListener
        if (lm != null && l != null) runCatching { lm.removeUpdates(l) }
        locationListener = null
        if (!onlyListener) locationManager = null
    }

    private fun startAlarm() {
        stopAlarm()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val r = RingtoneManager.getRingtone(this, uri) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            r.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        } else {
            @Suppress("DEPRECATION")
            r.streamType = AudioManager.STREAM_ALARM
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) r.isLooping = true
        ringtone = r
        runCatching { r.play() }
    }

    private fun stopAlarm() {
        runCatching { ringtone?.stop() }
        ringtone = null
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, LoanerLockActivity::class.java)
        val pi = PendingIntent.getActivity(this, 1, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or pendingFlags())
        val stopAlarmPi = PendingIntent.getService(this, 2, Intent(this, LoanerService::class.java).setAction(ACTION_STOP_ALARM), PendingIntent.FLAG_UPDATE_CURRENT or pendingFlags())
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("DDA Leentoestel")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Stop alarm", stopAlarmPi)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL_ID, "Leentoestel-beveiliging", NotificationManager.IMPORTANCE_LOW)
        ch.description = "Houdt leentoestel-beveiliging actief"
        nm.createNotificationChannel(ch)
    }

    private fun pendingFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

    override fun onDestroy() {
        stopLocationUpdates()
        stopAlarm()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "loaner_mode"
        const val NOTIF_ID = 4412
        const val ACTION_REFRESH = "com.digitaldope.support.loaner.REFRESH"
        const val ACTION_LOCATE_NOW = "com.digitaldope.support.loaner.LOCATE_NOW"
        const val ACTION_STOP_ALARM = "com.digitaldope.support.loaner.STOP_ALARM"

        fun start(context: Context) {
            val i = Intent(context, LoanerService::class.java).setAction(ACTION_REFRESH)
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LoanerService::class.java))
        }

        fun locateNow(context: Context) {
            val i = Intent(context, LoanerService::class.java).setAction(ACTION_LOCATE_NOW)
            ContextCompat.startForegroundService(context, i)
        }
    }
}
