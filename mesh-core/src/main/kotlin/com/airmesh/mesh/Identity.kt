package com.airmesh.mesh

import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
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
 * The keys behind one account.
 *
 * Uses NIST P-256 because it is the only curve every phone from Android 8 onwards supports
 * without bundling a crypto library.
 */
class Identity private constructor(
    private val privateKey: PrivateKey,
    /** What others need to write to this account. */
    val address: Address,
) {
    val node: NodeId get() = address.node

    /** What this account tells everybody. */
    val card: Card = Card.of(address)

    /** All of it, private key included, for storage on the phone itself. */
    fun export(): ByteArray = address.toBytes() + privateKey.encoded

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
     * Encrypts for [to]. Both sides derive the same key from their own private key and the other's
     * public key, so a message that can be opened also proves who wrote it, and that the writer knew
     * the entry. [messageId] is unique, which makes key and nonce unique as well.
     */
    internal fun seal(to: Address, messageId: UUID, context: ByteArray, text: ByteArray): ByteArray =
        cipher(Cipher.ENCRYPT_MODE, to.key, messageId, address.key, to, context).doFinal(text)

    /** Null when it was not written for this account by the owner of [senderKey], or was altered. */
    internal fun open(senderKey: ByteArray, messageId: UUID, context: ByteArray, sealed: ByteArray): ByteArray? =
        try {
            cipher(Cipher.DECRYPT_MODE, senderKey, messageId, senderKey, address, context).doFinal(sealed)
        } catch (_: GeneralSecurityException) {
            null
        }

    private fun cipher(
        mode: Int, peerKey: ByteArray, messageId: UUID, sender: ByteArray, recipient: Address, context: ByteArray,
    ): Cipher {
        val salt = ByteWriter(16).uuid(messageId).toByteArray()
        val info = "airmesh message v2".toByteArray() + sender + recipient.toBytes()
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

        /** Somebody new without a password, whom nobody can become a second time. */
        fun generate(): Identity {
            val pair = Curve.newKeyPair()
            val entry = ByteArray(Address.ENTRY_BYTES).also(SecureRandom()::nextBytes)
            return Identity(pair.private, Address(Curve.encode(pair.public as ECPublicKey), entry))
        }

        /**
         * The account that belongs to a name and its password. It is the same on every phone, so the
         * password alone is enough to log in anywhere, and there is nothing else that could be stolen.
         * Capitals and accents of the name do not matter. Takes about a second, on purpose.
         *
         * None of this may ever change, or nobody would get into their account any more.
         */
        fun of(name: String, password: String, onProgress: (Float) -> Unit = {}): Identity {
            val material = Scrypt.derive(
                password = Password.normalize(password).toByteArray(),
                salt = "airmesh account v1 ${UserName.key(name)}".toByteArray(),
                cost = 1 shl 15,
                blockSize = 8,
                lanes = 3,
                length = Curve.SEED_BYTES + Address.ENTRY_BYTES,
                onProgress = onProgress,
            )
            val secret = Curve.secretFrom(material.copyOf(Curve.SEED_BYTES))
            val publicKey = Curve.publicKeyOf(secret)
            val address = Address(publicKey, material.copyOfRange(Curve.SEED_BYTES, material.size))
            return Identity(Curve.decodePrivate(Curve.encodePrivate(secret, publicKey)), address)
        }

        /** Reads what [export] wrote. */
        fun restore(exported: ByteArray): Identity {
            val size = Curve.KEY_BYTES + Address.ENTRY_BYTES
            val address = exported.takeIf { it.size > size }?.copyOf(size)?.let(Address::fromBytes)
                ?: throw GeneralSecurityException("account of ${exported.size} bytes")
            Curve.decode(address.key)
            return Identity(Curve.decodePrivate(exported.copyOfRange(size, exported.size)), address)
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

internal object Curve {
    private const val FIELD_BYTES = 32

    /** X and Y coordinates of the public point. */
    const val KEY_BYTES = 2 * FIELD_BYTES

    /** So much more than the number itself needs that no value is more likely than another. */
    const val SEED_BYTES = FIELD_BYTES + 16

    /** Taken from a key the platform made itself, so its own provider always recognises it. */
    private val params: ECParameterSpec by lazy { (newKeyPair().public as ECPublicKey).params }
    private val prime: BigInteger get() = (params.curve.field as ECFieldFp).p

    fun newKeyPair() = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair()
    }

    fun encode(key: ECPublicKey): ByteArray = key.w.affineX.fixed() + key.w.affineY.fixed()

    fun decode(key: ByteArray): PublicKey {
        if (key.size != KEY_BYTES) throw GeneralSecurityException("public key of ${key.size} bytes")
        val x = BigInteger(1, key.copyOfRange(0, FIELD_BYTES))
        val y = BigInteger(1, key.copyOfRange(FIELD_BYTES, KEY_BYTES))
        requireOnCurve(x, y)
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), params))
    }

    fun decodePrivate(pkcs8: ByteArray): PrivateKey =
        KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8))

    /** Key agreement with a point outside the curve would leak bits of the private key. */
    private fun requireOnCurve(x: BigInteger, y: BigInteger) {
        val p = prime
        if (x >= p || y >= p) throw GeneralSecurityException("coordinate out of range")
        val right = (x.pow(3) + params.curve.a * x + params.curve.b).mod(p)
        if (y.pow(2).mod(p) != right) throw GeneralSecurityException("point is not on the curve")
    }

    // Keys from a password ----------------------------------------------------------------------

    /** A private key out of [SEED_BYTES] that nobody can predict, following FIPS 186-4, B.4.1. */
    fun secretFrom(seed: ByteArray): BigInteger {
        require(seed.size == SEED_BYTES) { "seed of ${seed.size} bytes" }
        return BigInteger(1, seed).mod(params.order - BigInteger.ONE) + BigInteger.ONE
    }

    /** The generator of the curve, added to itself [secret] times. Java does not offer this. */
    fun publicKeyOf(secret: BigInteger): ByteArray {
        var sum: ECPoint? = null
        var power = params.generator
        for (bit in 0 until secret.bitLength()) {
            // The sum of smaller powers is never the power itself or its opposite.
            if (secret.testBit(bit)) sum = sum?.let { join(it, power, slope(it, power)) } ?: power
            power = join(power, power, tangent(power))
        }
        return requireNotNull(sum).run { affineX.fixed() + affineY.fixed() }
    }

    private fun slope(a: ECPoint, b: ECPoint): BigInteger =
        (b.affineY - a.affineY) * (b.affineX - a.affineX).modInverse(prime)

    private fun tangent(a: ECPoint): BigInteger =
        (THREE * a.affineX.pow(2) + params.curve.a) * a.affineY.shiftLeft(1).modInverse(prime)

    private fun join(a: ECPoint, b: ECPoint, slope: BigInteger): ECPoint {
        val x = (slope.pow(2) - a.affineX - b.affineX).mod(prime)
        return ECPoint(x, (slope * (a.affineX - x) - a.affineY).mod(prime))
    }

    /** PKCS#8, which every provider reads. For this curve all the lengths in it are always the same. */
    fun encodePrivate(secret: BigInteger, publicKey: ByteArray): ByteArray =
        PKCS8_START + secret.fixed() + PKCS8_MIDDLE + publicKey

    private val THREE = BigInteger.valueOf(3)

    /** Version, "elliptic curve key on P-256", version. */
    private val PKCS8_START =
        BigInteger("308187020100301306072a8648ce3d020106082a8648ce3d030107046d306b0201010420", 16).toByteArray()

    /** The public key follows, uncompressed. */
    private val PKCS8_MIDDLE = byteArrayOf(0xA1.toByte(), 0x44, 0x03, 0x42, 0x00, 0x04)

    private fun BigInteger.fixed(): ByteArray {
        val bytes = toByteArray()
        return when {
            bytes.size == FIELD_BYTES -> bytes
            bytes.size > FIELD_BYTES -> bytes.copyOfRange(bytes.size - FIELD_BYTES, bytes.size)
            else -> ByteArray(FIELD_BYTES - bytes.size) + bytes
        }
    }
}
