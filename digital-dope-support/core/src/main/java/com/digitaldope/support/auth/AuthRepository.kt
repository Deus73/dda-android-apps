package com.digitaldope.support.auth

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuth.AuthStateListener
import java.security.SecureRandom
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

object AuthRepository {
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()

    fun currentUser(): FirebaseUser? = auth.currentUser

    fun addAuthListener(onChange: (FirebaseUser?) -> Unit): AuthStateListener {
        val listener = AuthStateListener { onChange(it.currentUser) }
        auth.addAuthStateListener(listener)
        return listener
    }

    fun removeAuthListener(listener: AuthStateListener) {
        auth.removeAuthStateListener(listener)
    }

    fun signOut() {
        auth.signOut()
    }

    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    /**
     * Creates the account first, so the invite check runs with an authenticated user
     * (Firestore rules only allow invites to be read by signed-in users).
     * If the invite is not valid, the new account is deleted again.
     */
    suspend fun register(email: String, password: String, inviteCode: String) {
        val code = inviteCode.trim().uppercase()
        val user = auth.createUserWithEmailAndPassword(email.trim(), password).await().user
            ?: throw IllegalStateException("no user after registration")
        try {
            val inviteRef = db.collection("invites").document(code)
            val userRef = db.collection("users").document(user.uid)
            val shareCode = newShareCode()
            val shareRef = db.collection("shareCodes").document(shareCode)
            db.runTransaction { tx ->
                val invite = tx.get(inviteRef)
                if (!invite.exists() || invite.getBoolean("used") != false) {
                    throw InvalidInviteException()
                }
                tx.update(
                    inviteRef,
                    mapOf(
                        "used" to true,
                        "usedBy" to user.uid,
                        "usedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(
                    userRef,
                    mapOf(
                        "email" to user.email,
                        "shareCode" to shareCode,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(shareRef, mapOf("uid" to user.uid))
            }.await()
        } catch (e: Exception) {
            user.delete().await()
            throw e
        }
    }
}

class InvalidInviteException : Exception("invalid invite")

private const val SHARE_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

private fun newShareCode(): String {
    val random = SecureRandom()
    return (1..8).map { SHARE_CODE_CHARS[random.nextInt(SHARE_CODE_CHARS.length)] }.joinToString("")
}
