package com.digitaldope.support.profile

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/** The personal details of the signed-in user. [birthDate] is written as dd-mm-yyyy. */
data class ProfileDetails(
    val firstName: String = "",
    val lastName: String = "",
    val birthDate: String = "",
    val address: String = "",
    val whatsapp: String = "",
    val contactEmail: String = "",
)

/** Stores the details in profiles/{uid}. Only the owner can read or change them (see firestore.rules). */
object ProfileRepository {
    private const val COLLECTION = "profiles"

    private fun uid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    suspend fun load(): ProfileDetails {
        val uid = uid() ?: return ProfileDetails()
        val doc = FirebaseFirestore.getInstance().collection(COLLECTION).document(uid).get().await()
        return ProfileDetails(
            firstName = doc.getString("firstName").orEmpty(),
            lastName = doc.getString("lastName").orEmpty(),
            birthDate = doc.getString("birthDate").orEmpty(),
            address = doc.getString("address").orEmpty(),
            whatsapp = doc.getString("whatsapp").orEmpty(),
            contactEmail = doc.getString("contactEmail").orEmpty(),
        )
    }

    /** Saves the form fields. */
    suspend fun saveDetails(details: ProfileDetails) {
        val uid = uid() ?: throw IllegalStateException("not signed in")
        val fields = mapOf(
            "firstName" to details.firstName.trim(),
            "lastName" to details.lastName.trim(),
            "birthDate" to details.birthDate.trim(),
            "address" to details.address.trim(),
            "whatsapp" to details.whatsapp.trim(),
            "contactEmail" to details.contactEmail.trim(),
        )
        FirebaseFirestore.getInstance().collection(COLLECTION).document(uid).set(fields, SetOptions.merge()).await()
    }
}
