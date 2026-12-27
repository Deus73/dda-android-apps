package com.digitaldope.support.termux

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

const val EXTRA_TERMUX_REQUEST_ID = "termuxRequestId"

/** Receives the output of a Termux command and writes it to the request, so support can read it. */
class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val requestId = intent.getStringExtra(EXTRA_TERMUX_REQUEST_ID) ?: return
        val bundle = intent.getBundleExtra("result")
        val stdout = bundle?.getString("stdout").orEmpty().trim()
        val stderr = bundle?.getString("stderr").orEmpty().trim()
        val errmsg = bundle?.getString("errmsg").orEmpty().trim()
        val exitCode = bundle?.getInt("exitCode", -1) ?: -1
        val err = bundle?.getInt("err", -1) ?: -1
        val text = listOf(stdout, stderr, errmsg).filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { "Geen uitvoer." }
        // Termux reports "no error" as -1 (Activity.RESULT_OK), not 0.
        val status = if (err == -1 && exitCode == 0) "done" else "failed"
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                TermuxRequests.setStatus(requestId, status, text)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}
