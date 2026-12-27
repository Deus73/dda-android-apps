package com.digitaldope.support.calls

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/**
 * Opened from the request notification. Accepts the request, then asks Android for
 * permission to capture the screen. Android always shows that question itself.
 */
class ShareRequestActivity : ComponentActivity() {
    private var sessionId: String? = null
    private var viewerUid: String? = null

    private val captureRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = sessionId
        if (id == null) {
            finish()
            return@registerForActivityResult
        }
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenShareService.start(this, id, viewerUid.orEmpty(), result.resultCode, data)
        } else {
            lifecycleScope.launch { runCatching { SessionRepository.decline(id) } }
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_SESSION)
        val viewer = intent.getStringExtra(EXTRA_VIEWER)
        val viewerEmail = intent.getStringExtra(EXTRA_VIEWER_EMAIL)
        val firstTime = intent.getBooleanExtra(EXTRA_FIRST_TIME, false)
        if (id == null || viewer == null) {
            finish()
            return
        }
        sessionId = id
        viewerUid = viewer
        NotificationManagerCompat.from(this).cancel("request-$id", 2101)

        lifecycleScope.launch {
            try {
                SessionRepository.accept(id)
                if (firstTime) {
                    SessionRepository.trustViewer(viewer, viewerEmail)
                }
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                captureRequest.launch(manager.createScreenCaptureIntent())
            } catch (e: Exception) {
                runCatching { SessionRepository.decline(id) }
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_SESSION = "session"
        const val EXTRA_VIEWER = "viewer"
        const val EXTRA_VIEWER_EMAIL = "viewerEmail"
        const val EXTRA_FIRST_TIME = "firstTime"
    }
}
