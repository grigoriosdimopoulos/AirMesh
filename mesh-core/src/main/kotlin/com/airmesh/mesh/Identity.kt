package com.airmesh.mesh

import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The key pair behind one installation.
 *
 * Uses NIST P-256 because it is the only curve every phone from Android 8 onwards supports
 * without bundling a crypto library.
 */
class Identity private constructor(
    private val privateKey: PrivateKey,
    /** X and Y coordinates of the public point, 64 bytes. */
    val publicKey: ByteArray,
) {
    val node: NodeId = NodeId.ofKey(publicKey)

    /** Private key in PKCS#8 form, for storage on the phone itself. */
    fun export(): ByteArray = privateKey.encoded

    internal fun sign(data: ByteArray): ByteArray =
        Signature.getInstance(SIGNATURE).run {
            initSign(privateKey)
            update(data)
            sign()
        }

    private fun sharedSecret(peerKey: ByteArray): ByteArray =
        KeyAgreement.getInstance("ECDH").run {
            init(privateKey)
            doPhase(Curve.decode(peerKey), true)
            generateSecret()
        }

    /**
     * Encrypts for the owner of [peerKey]. Both sides derive the same key from their own private
     * key and the other's public key, so a message that decrypts also proves who wrote it.
     * [messageId] is unique, which makes key and nonce unique as well.
     */
    internal fun seal(peerKey: ByteArray, messageId: UUID, context: ByteArray, text: ByteArray): ByteArray =
        cipher(Cipher.ENCRYPT_MODE, peerKey, messageId, sender = publicKey, recipient = peerKey, context).doFinal(text)

    /** Null when the text was not written for this phone by the owner of [senderKey], or was altered. */
    internal fun open(senderKey: ByteArray, messageId: UUID, context: ByteArray, sealed: ByteArray): ByteArray? =
        try {
            cipher(Cipher.DECRYPT_MODE, senderKey, messageId, sender = senderKey, recipient = publicKey, context)
                .doFinal(sealed)
        } catch (_: GeneralSecurityException) {
            null
        }

    private fun cipher(
        mode: Int,
        peerKey: ByteArray,
        messageId: UUID,
        sender: ByteArray,
        recipient: ByteArray,
        context: ByteArray,
    ): Cipher {
        val salt = ByteWriter(16).uuid(messageId).toByteArray()
        val info = "airmesh message v1".toByteArray() + sender + recipient
        val material = hkdf(sharedSecret(peerKey), salt, info, KEY_BYTES + NONCE_BYTES)
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(
                mode,
                SecretKeySpec(material, 0, KEY_BYTES, "AES"),
                GCMParameterSpec(TAG_BITS, material, KEY_BYTES, NONCE_BYTES),
            )
            updateAAD(context)
        }
    }

    companion object {
        private const val SIGNATURE = "SHA256withECDSA"
        private const val KEY_BYTES = 32
        private const val NONCE_BYTES = 12
        private const val TAG_BITS = 128

        fun generate(): Identity {
            val pair = Curve.newKeyPair()
            return Identity(pair.private, Curve.encode(pair.public as ECPublicKey))
        }

        fun restore(privateKey: ByteArray, publicKey: ByteArray): Identity {
            Curve.decode(publicKey)
            val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(privateKey))
            return Identity(key, publicKey)
        }

        internal fun verify(publicKey: ByteArray, data: ByteArray, signature: ByteArray): Boolean =
            try {
                Signature.getInstance(SIGNATURE).run {
                    initVerify(Curve.decode(publicKey))
                    update(data)
                    verify(signature)
                }
            } catch (_: GeneralSecurityException) {
                false
            }

        /**
         * Number two people can read to each other to make sure nobody sits between them.
         * It is the same on both phones.
         */
        fun securityCode(keyA: ByteArray, keyB: ByteArray): String {
            val (first, second) = listOf(keyA, keyB).sortedWith { a, b -> compareUnsigned(a, b) }
            var digest = "airmesh code v1".toByteArray() + first + second
            repeat(1_000) { digest = MessageDigest.getInstance("SHA-256").digest(digest + first + second) }
            val number = BigInteger(1, digest).mod(BigInteger.TEN.pow(CODE_DIGITS))
            return number.toString().padStart(CODE_DIGITS, '0').chunked(5).joinToString(" ")
        }

        private const val CODE_DIGITS = 30

        private fun compareUnsigned(a: ByteArray, b: ByteArray): Int {
            for (i in 0 until minOf(a.size, b.size)) {
                val order = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
                if (order != 0) return order
            }
            return a.size - b.size
        }

        private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(key, "HmacSHA256"))
                doFinal(data)
            }

        /** RFC 5869. */
        internal fun hkdf(secret: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
            val prk = hmac(salt, secret)
            var block = ByteArray(0)
            var output = ByteArray(0)
            var counter = 1
            while (output.size < length) {
                block = hmac(prk, block + info + counter.toByte())
                output += block
                counter++
            }
            return output.copyOf(length)
        }
    }
}

private object Curve {
    private const val FIELD_BYTES = 32

    /** Taken from a key the platform made itself, so its own provider always recognises it. */
    private val params: ECParameterSpec by lazy { (newKeyPair().public as ECPublicKey).params }

    fun newKeyPair() = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair()
    }

    fun encode(key: ECPublicKey): ByteArray = key.w.affineX.fixed() + key.w.affineY.fixed()

    fun decode(key: ByteArray): PublicKey {
        if (key.size != 2 * FIELD_BYTES) throw GeneralSecurityException("public key of ${key.size} bytes")
        val x = BigInteger(1, key.copyOfRange(0, FIELD_BYTES))
        val y = BigInteger(1, key.copyOfRange(FIELD_BYTES, 2 * FIELD_BYTES))
        requireOnCurve(x, y)
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), params))
    }

    /** Key agreement with a point outside the curve would leak bits of the private key. */
    private fun requireOnCurve(x: BigInteger, y: BigInteger) {
        val p = (params.curve.field as ECFieldFp).p
        if (x >= p || y >= p) throw GeneralSecurityException("coordinate out of range")
        val right = (x.pow(3) + params.curve.a * x + params.curve.b).mod(p)
        if (y.pow(2).mod(p) != right) throw GeneralSecurityException("point is not on the curve")
    }

    private fun BigInteger.fixed(): ByteArray {
        val bytes = toByteArray()
        return when {
            bytes.size == FIELD_BYTES -> bytes
            bytes.size > FIELD_BYTES -> bytes.copyOfRange(bytes.size - FIELD_BYTES, bytes.size)
            else -> ByteArray(FIELD_BYTES - bytes.size) + bytes
        }
    }
}
