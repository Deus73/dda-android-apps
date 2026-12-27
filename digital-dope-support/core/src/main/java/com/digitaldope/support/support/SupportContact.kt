package com.digitaldope.support.support

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

object SupportContact {
    suspend fun number(): String? {
        val doc = runCatching {
            FirebaseFirestore.getInstance().collection("appConfig").document("updates").get().await()
        }.getOrNull() ?: return null
        val value = doc.getString("supportPhone")?.trim().takeUnless { it.isNullOrBlank() }
            ?: doc.getString("supportContact")?.trim().takeUnless { it.isNullOrBlank() }
            ?: doc.getString("supportWhatsapp")?.trim().takeUnless { it.isNullOrBlank() }
        return value
    }

    fun normalizeForTel(raw: String): String = raw.filter { it.isDigit() || it == '+' }
    fun normalizeForWhatsApp(raw: String): String = normalizeForTel(raw).removePrefix("+")
}
