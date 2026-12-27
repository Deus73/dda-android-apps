package com.digitaldope.support.litechat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.crypto.spec.SecretKeySpec

class LiteChatNotificationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var listenJob: Job? = null
    private var callListener: com.google.firebase.firestore.ListenerRegistration? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val roomId = intent?.getStringExtra(EXTRA_ROOM) ?: LITE_ROOM_ID
        val mySender = intent?.getStringExtra(EXTRA_SENDER) ?: return START_NOT_STICKY
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "DDA Lite Chat"
        ensureChannel()
        startForeground(NOTIF_ID_FG, foregroundNotification(title))
        listenJob?.cancel()
        val key = LiteChatRepository.deriveKey("1973", roomId)
        listenJob = scope.launch {
            runCatching { LiteChatRepository.ensureAnonymousAuth() }
            var lastNotifiedId: String? = null
            var initialized = false
            launch {
                LiteChatRepository.messages(roomId, key).collectLatest { msgs ->
                    val incoming = msgs.lastOrNull { it.sender != mySender && !it.pending && !it.decryptError }
                    if (initialized && incoming != null && incoming.id != lastNotifiedId) {
                        notifyIncoming(title, incoming.text.ifBlank { incoming.type.name }, NOTIF_ID_MSG)
                    }
                    if (incoming != null) lastNotifiedId = incoming.id
                    initialized = true
                }
            }
            callListener?.remove()
            var lastCallStatus = ""
            callListener = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("liteChats").document(roomId).collection("call").document("current")
                .addSnapshotListener { snap, _ ->
                        val status = snap?.getString("status").orEmpty()
                        val from = snap?.getString("from").orEmpty()
                        val mode = snap?.getString("mode") ?: "audio"
                        if (status == "requested" && from.isNotBlank() && from != mySender && lastCallStatus != "requested") {
                            notifyIncomingCall(title, mode)
                        }
                        if (status != "requested") {
                            runCatching { NotificationManagerCompat.from(this@LiteChatNotificationService).cancel(NOTIF_ID_CALL) }
                        }
                        lastCallStatus = status
                    }
        }
        return START_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Lite chat berichten", NotificationManager.IMPORTANCE_HIGH))
            nm.createNotificationChannel(NotificationChannel(CHANNEL_CALL, "Lite chat oproepen", NotificationManager.IMPORTANCE_HIGH).apply { setSound(android.provider.Settings.System.DEFAULT_RINGTONE_URI, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()) })
            nm.createNotificationChannel(NotificationChannel(CHANNEL_FG, "Lite chat actief", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun foregroundNotification(title: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_FG)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(title)
            .setContentText("Actief — je ontvangt meldingen bij nieuwe berichten")
            .setOngoing(true)
            .setSilent(true)
            .build()

    private fun notifyIncoming(title: String, text: String, notifId: Int) {
        val muted = getSharedPreferences("dda_lite_chat", Context.MODE_PRIVATE).getBoolean("mute_notifications", false)
        if (muted) return
        val tapIntent = packageManager.getLaunchIntentForPackage(packageName)?.let {
            android.app.PendingIntent.getActivity(this, 1, it, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        }
        val preview = text.take(140).ifBlank { "Nieuw bericht ontvangen" }
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("Nieuw bericht — $title")
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.take(500).ifBlank { "Nieuw bericht ontvangen" }))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
        tapIntent?.let { b.setContentIntent(it) }
        try { NotificationManagerCompat.from(this).notify(notifId, b.build()) } catch (_: SecurityException) {}
    }

    private fun notifyIncomingCall(title: String, mode: String) {
        val muted = getSharedPreferences("dda_lite_chat", Context.MODE_PRIVATE).getBoolean("mute_notifications", false)
        if (muted) return
        val tapIntent = packageManager.getLaunchIntentForPackage(packageName)?.let {
            android.app.PendingIntent.getActivity(this, 2, it, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        }
        val text = if (mode == "audio") "Inkomende audio-oproep — tik om te openen" else "Inkomende video-oproep — tik om te openen"
        val b = NotificationCompat.Builder(this, CHANNEL_CALL)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Inkomende oproep — $title")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        tapIntent?.let { b.setContentIntent(it); b.setFullScreenIntent(it, true) }
        try { NotificationManagerCompat.from(this).notify(NOTIF_ID_CALL, b.build()) } catch (_: SecurityException) {}
    }

    override fun onDestroy() {
        listenJob?.cancel()
        callListener?.remove(); callListener = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "dda_lite_chat"
        private const val CHANNEL_FG = "dda_lite_chat_fg"
        private const val CHANNEL_CALL = "dda_lite_chat_call"
        private const val NOTIF_ID_FG = 7700
        private const val NOTIF_ID_MSG = 7701
        private const val NOTIF_ID_CALL = 7702
        private const val EXTRA_ROOM = "roomId"
        private const val EXTRA_SENDER = "mySender"
        private const val EXTRA_TITLE = "title"

        fun start(context: Context, roomId: String, mySender: String, title: String) {
            val intent = Intent(context, LiteChatNotificationService::class.java)
                .putExtra(EXTRA_ROOM, roomId)
                .putExtra(EXTRA_SENDER, mySender)
                .putExtra(EXTRA_TITLE, title)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent) else context.startService(intent)
        }
    }
}
