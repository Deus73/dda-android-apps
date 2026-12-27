package com.digitaldope.support.capture

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Photos and short videos taken with the phone's camera app. They stay in the app's private cache. */
object CameraCapture {
    /** Keeps a video below the 50 MB upload limit of the chat. */
    private const val MAX_VIDEO_BYTES = 45L * 1024 * 1024
    private const val MAX_VIDEO_SECONDS = 180

    fun hasCamera(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

    /** A new, empty file in the cache, and the Uri the camera app writes to. */
    fun newTarget(context: Context, photo: Boolean): Uri {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val file = if (photo) File(dir, "foto-$stamp.jpg") else File(dir, "video-$stamp.mp4")
        return FileProvider.getUriForFile(context, "${context.packageName}.captureprovider", file)
    }

    fun photoIntent(output: Uri): Intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        .putExtra(MediaStore.EXTRA_OUTPUT, output)
        .grantOutput(output)

    fun videoIntent(output: Uri): Intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE)
        .putExtra(MediaStore.EXTRA_OUTPUT, output)
        .putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 0)
        .putExtra(MediaStore.EXTRA_SIZE_LIMIT, MAX_VIDEO_BYTES)
        .putExtra(MediaStore.EXTRA_DURATION_LIMIT, MAX_VIDEO_SECONDS)
        .grantOutput(output)

    /** The output Uri goes in ClipData too, so the camera app is allowed to write to it. */
    private fun Intent.grantOutput(output: Uri): Intent {
        clipData = ClipData.newRawUri("", output)
        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return this
    }

    /** Deletes a capture that is not sent, so the photo or video does not stay on the phone. */
    fun discard(context: Context, uri: Uri) {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }
}
