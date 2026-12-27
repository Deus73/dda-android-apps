package com.digitaldope.support.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * The profile picture of the signed-in user. It is kept as a small square JPEG in avatars/{uid},
 * so no extra storage service is needed. Owners write their own picture; read access follows firestore.rules.
 */
object AvatarRepository {
    private const val COLLECTION = "avatars"
    private const val SIDE = 192

    /** The stored picture as base64 JPEG, or null when none is set. */
    suspend fun load(): String? {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return null
        return load(uid)
    }

    suspend fun load(uid: String): String? {
        return FirebaseFirestore.getInstance().collection(COLLECTION).document(uid).get().await()
            .getString("image")
    }

    suspend fun shareWith(customerUid: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()
        val ref = db.collection(COLLECTION).document(uid)
        db.runTransaction { transaction ->
            val doc = transaction.get(ref)
            if (doc.exists()) transaction.update(ref, "sharedWith", FieldValue.arrayUnion(customerUid))
            else transaction.set(ref, mapOf("image" to "", "sharedWith" to listOf(customerUid)))
        }.await()
    }

    /** Crops the picked photo to a square and stores it. */
    suspend fun save(context: Context, picked: Uri) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: throw IllegalStateException("not signed in")
        val encoded = encode(context, picked)
        FirebaseFirestore.getInstance().collection(COLLECTION).document(uid)
            .set(mapOf("image" to encoded), SetOptions.merge()).await()
    }

    suspend fun remove() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: throw IllegalStateException("not signed in")
        FirebaseFirestore.getInstance().collection(COLLECTION).document(uid).delete().await()
    }

    fun toImage(encoded: String): ImageBitmap? = runCatching {
        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()

    private suspend fun encode(context: Context, picked: Uri): String = withContext(Dispatchers.IO) {
        val source = decode(context, picked)
        val side = minOf(source.width, source.height)
        val square = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(square, SIDE, SIDE, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun decode(context: Context, picked: Uri): Bitmap {
        val resolver = context.contentResolver
        // From Android 9, ImageDecoder also turns the photo upright (EXIF) and can decode it smaller.
        // Older versions decode the photo as it is.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, picked)) { decoder, info, _ ->
                decoder.setTargetSampleSize(sampleFor(info.size.width, info.size.height))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(picked)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight) }
            resolver.openInputStream(picked)?.use { BitmapFactory.decodeStream(it, null, options) }
        } ?: throw IllegalArgumentException("picture not readable")
    }

    /** The largest power-of-two step that still leaves at least [SIDE] pixels, so big photos stay light in memory. */
    private fun sampleFor(width: Int, height: Int): Int {
        var sample = 1
        while (minOf(width, height) / (sample * 2) >= SIDE) sample *= 2
        return sample
    }
}
