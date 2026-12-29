package com.esf.calisthenics.core.data

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Rival
import kotlinx.serialization.Serializable
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** What a backup file holds: the athlete, everything around them, and their rivals. Never the photo or videos. */
@Serializable
data class Progress(val athlete: Athlete, val growth: GrowthState = GrowthState(), val rivals: List<Rival> = emptyList(), val savedAtMillis: Long = 0)

/**
 * The athlete's progress in one file they keep themselves, locked with their own password: AES-256-GCM, and PBKDF2 to make
 * a key from the password. A changed file or a wrong password doesn't open. Nobody can open it without the password, us included.
 *
 * File: "ESFB", version, 16 bytes of salt, 12 of nonce, then the locked, zipped JSON. The start is protected too.
 */
object ProgressBackup {
    const val MIN_PASSWORD = 8
    /** Far more than years of training, and little enough for any phone's memory. */
    const val MAX_FILE = 8 * 1024 * 1024
    private const val MAX_JSON = 48 * 1024 * 1024
    private const val ROUNDS = 310_000
    private const val SALT = 16
    private const val NONCE = 12
    private val MAGIC = "ESFB".toByteArray() + 1.toByte()

    sealed interface Opened {
        data class Ok(val progress: Progress) : Opened
        /** The password is wrong, or the file was changed: the two can't be told apart. */
        data object Locked : Opened
        data object NotABackup : Opened
        data object Newer : Opened
    }

    /** What must not travel: Pro belongs to the store account, and the photo and videos stay on the old phone. */
    fun portable(athlete: Athlete, growth: GrowthState, rivals: List<Rival>, now: Long) = Progress(
        athlete.copy(photo = null),
        growth.copy(pro = null, attempts = growth.attempts.map { it.copy(videoPath = null) }),
        rivals, now,
    )

    fun seal(progress: Progress, password: CharArray, random: SecureRandom = SecureRandom()): ByteArray {
        require(password.size >= MIN_PASSWORD)
        val salt = ByteArray(SALT).also(random::nextBytes)
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        val head = MAGIC + salt + nonce
        val zipped = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(AppJson.encodeToString(Progress.serializer(), progress).toByteArray()) }
        }.toByteArray()
        return head + cipher(Cipher.ENCRYPT_MODE, password, salt, nonce, head).doFinal(zipped)
    }

    fun open(file: ByteArray, password: CharArray): Opened {
        val start = MAGIC.size + SALT + NONCE
        if (file.size <= start || file.size > MAX_FILE || !file.copyOf(4).contentEquals(MAGIC.copyOf(4))) return Opened.NotABackup
        if (file[4] != MAGIC[4]) return Opened.Newer
        // Android can't make a key from an empty password.
        if (password.isEmpty()) return Opened.Locked
        val head = file.copyOf(start)
        val salt = head.copyOfRange(MAGIC.size, MAGIC.size + SALT)
        val nonce = head.copyOfRange(MAGIC.size + SALT, start)
        val zipped = try {
            cipher(Cipher.DECRYPT_MODE, password, salt, nonce, head).doFinal(file, start, file.size - start)
        } catch (_: GeneralSecurityException) {
            return Opened.Locked
        }
        return runCatching {
            val json = GZIPInputStream(ByteArrayInputStream(zipped)).use { it.readAtMost(MAX_JSON) } ?: return Opened.NotABackup
            val p = AppJson.decodeFromString(Progress.serializer(), json.decodeToString())
            // Cleaned again: a file made by another version of the app may still carry them.
            Opened.Ok(portable(p.athlete, p.growth, p.rivals, p.savedAtMillis))
        }.getOrDefault(Opened.NotABackup)
    }

    /** Null when there is more than [max]: a chosen file may be anything, also a film. */
    fun InputStream.readAtMost(max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val part = ByteArray(64 * 1024)
        while (true) {
            val n = read(part)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > max) return null
            out.write(part, 0, n)
        }
    }

    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, nonce: ByteArray, head: ByteArray): Cipher {
        val spec = PBEKeySpec(password, salt, ROUNDS, 256)
        val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(head)
        }
    }
}
