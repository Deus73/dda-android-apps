package com.digitaldope.support.audit

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

object StaffAuditLog {
    private val collection get() = FirebaseFirestore.getInstance().collection("staffAuditLog")

    suspend fun log(action: String, targetType: String, targetId: String = "", details: String = "") {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        val data = hashMapOf<String, Any>(
            "action" to action.take(64),
            "actorUid" to user.uid,
            "actorEmail" to (user.email ?: ""),
            "targetType" to targetType.take(64),
            "targetId" to targetId.take(256),
            "details" to details.take(2000),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        runCatching { collection.add(data).await() }
    }
}
