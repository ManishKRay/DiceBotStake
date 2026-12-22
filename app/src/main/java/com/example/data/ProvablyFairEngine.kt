package com.example.data

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.floor

/**
 * Stake-compatible HMAC-SHA256 provably fair dice engine.
 * Formula matches Stake: result = floor((float01) * 10001) / 100
 */
object ProvablyFairEngine {

    private val secureRandom = SecureRandom()

    fun generateRandomHex(bytes: Int = 32): String {
        val buffer = ByteArray(bytes)
        secureRandom.nextBytes(buffer)
        return buffer.joinToString("") { "%02x".format(it) }
    }

    fun generateClientSeed(length: Int = 16): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return (1..length).map { chars[secureRandom.nextInt(chars.length)] }.joinToString("")
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun hmacSha256(key: String, message: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val secretKey = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256")
        mac.init(secretKey)
        return mac.doFinal(message.toByteArray(Charsets.UTF_8))
    }

    /**
     * Computes a provably fair Stake dice roll in [0.00, 100.00].
     */
    fun calculateDiceRoll(
        serverSeed: String,
        clientSeed: String,
        nonce: Long,
        cursor: Int = 0
    ): Double {
        val message = "$clientSeed:$nonce:$cursor"
        val hashBytes = hmacSha256(serverSeed, message)

        var floatValue = 0.0
        var divisor = 256.0
        for (i in 0 until 4) {
            val unsignedByte = hashBytes[i].toInt() and 0xFF
            floatValue += unsignedByte.toDouble() / divisor
            divisor *= 256.0
        }
        return floor(floatValue * 10001.0) / 100.0
    }
}
