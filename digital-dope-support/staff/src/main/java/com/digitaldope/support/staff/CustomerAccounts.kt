package com.digitaldope.support.staff

import android.content.Context
import com.digitaldope.support.codes.AccessCodes
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.util.UUID

data class CreatedCustomer(val email: String, val shareCode: String, val emailSent: Boolean)

object CustomerAccounts {
    suspend fun create(context: Context, name: String, email: String): CreatedCustomer {
        require(name.trim().length <= 100 && email.trim().isNotEmpty())
        // Creating the invite is authorized by the server's support-only rule.
        val invite = AccessCodes.createInvite()
        val secondary = FirebaseApp.initializeApp(context.applicationContext, FirebaseApp.getInstance().options, "customer-${UUID.randomUUID()}")
        val auth = FirebaseAuth.getInstance(secondary)
        val db = FirebaseFirestore.getInstance(secondary).apply {
            firestoreSettings = FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build()
        }
        var registered = false
        try {
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val password = bytes.joinToString("") { "%02x".format(it) } + "Aa1!"
            val user = requireNotNull(auth.createUserWithEmailAndPassword(email.trim(), password).await().user)
            val code = AccessCodes.newCode()
            val inviteRef = db.collection("invites").document(invite)
            val codeRef = db.collection("shareCodes").document(code)
            db.runTransaction { tx ->
                val invitation = tx.get(inviteRef)
                val existing = tx.get(codeRef)
                check(invitation.exists() && invitation.getBoolean("used") == false)
                check(!existing.exists()) { "Deelcode bestaat al; probeer opnieuw" }
                tx.update(inviteRef, mapOf("used" to true, "usedBy" to user.uid, "usedAt" to FieldValue.serverTimestamp()))
                tx.set(db.collection("users").document(user.uid), mapOf("email" to email.trim(), "shareCode" to code, "createdAt" to FieldValue.serverTimestamp()))
                tx.set(codeRef, mapOf("uid" to user.uid))
                if (name.isNotBlank()) tx.set(db.collection("profiles").document(user.uid), mapOf("firstName" to name.trim()))
            }.await()
            registered = true
            // Once the account exists, keep it even when mail delivery needs a retry.
            val sent = runCatching { auth.sendPasswordResetEmail(email.trim()).await() }.isSuccess
            return CreatedCustomer(email.trim(), code, sent)
        } finally {
            withContext(NonCancellable) {
                if (!registered) {
                    runCatching { auth.currentUser?.delete()?.await() }
                    runCatching { AccessCodes.revokeInvite(invite) }
                }
                auth.signOut()
                runCatching { db.terminate().await() }
                secondary.delete()
            }
        }
    }

    suspend fun resend(email: String) { FirebaseAuth.getInstance().sendPasswordResetEmail(email).await() }
}
