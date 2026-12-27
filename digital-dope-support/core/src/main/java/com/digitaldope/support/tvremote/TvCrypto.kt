package com.digitaldope.support.tvremote

import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object TvCrypto {
    private val rng = SecureRandom()

    fun generateKeyPair(): KeyPair {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"), rng)
        return gen.generateKeyPair()
    }

    fun publicKeyToBase64(kp: KeyPair): String = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)

    fun deriveSecret(own: KeyPair, peerPublicB64: String): ByteArray {
        val peerBytes = Base64.decode(peerPublicB64, Base64.NO_WRAP)
        val peerKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(peerBytes))
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(own.private)
        ka.doPhase(peerKey, true)
        val shared = ka.generateSecret()
        // HKDF-SHA256 -> 32 bytes for AES-GCM
        return hkdf(shared, "dda-tv-remote-v2".toByteArray(Charsets.UTF_8), 32)
    }

    private fun hkdf(ikm: ByteArray, info: ByteArray, len: Int): ByteArray {
        val mac1 = Mac.getInstance("HmacSHA256")
        mac1.init(SecretKeySpec(ByteArray(32), "HmacSHA256")) // salt = zeros
        val prk = mac1.doFinal(ikm)
        val mac2 = Mac.getInstance("HmacSHA256")
        mac2.init(SecretKeySpec(prk, "HmacSHA256"))
        mac2.update(info)
        mac2.update(1.toByte())
        val okm = mac2.doFinal()
        return okm.copyOf(len)
    }

    fun encrypt(secret: ByteArray, plaintext: ByteArray): String {
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(secret, "AES"), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plaintext)
        val out = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, out, 0, iv.size)
        System.arraycopy(ct, 0, out, iv.size, ct.size)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun decrypt(secret: ByteArray, payloadB64: String): ByteArray {
        val data = Base64.decode(payloadB64, Base64.NO_WRAP)
        require(data.size > 12) { "Ongeldige payload" }
        val iv = data.copyOfRange(0, 12)
        val ct = data.copyOfRange(12, data.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(secret, "AES"), GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    fun secretToBase64(secret: ByteArray): String = Base64.encodeToString(secret, Base64.NO_WRAP)
    fun secretFromBase64(b64: String): ByteArray = Base64.decode(b64, Base64.NO_WRAP)
}
