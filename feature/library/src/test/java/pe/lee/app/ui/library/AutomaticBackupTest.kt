package pe.lee.app.ui.library

import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomaticBackupTest {
    private val folder = "content://storage/tree/test"
    private val password = "áéíóú 📖 test"

    @Test
    fun dueAfterOneDayOrClockRollback() {
        val day = TimeUnit.DAYS.toMillis(1)
        assertTrue(automaticBackupDue(0, day))
        assertFalse(automaticBackupDue(day, day))
        assertFalse(automaticBackupDue(day, day * 2 - 1))
        assertTrue(automaticBackupDue(day, day * 2))
        assertTrue(automaticBackupDue(day, day - 1))
    }

    @Test
    fun credentialCannotMoveAcrossKeysOrFolders() {
        val generator = KeyGenerator.getInstance("AES")
        val key = generator.generateKey()
        val sealed = BackupEnvelope.seal(password, folder, key)
        assertEquals(password, BackupEnvelope.open(sealed, folder, key))
        assertFalse(sealed.contentEquals(BackupEnvelope.seal(password, folder, key)))
        assertThrows(GeneralSecurityException::class.java) { BackupEnvelope.open(sealed, folder + "2", key) }
        assertThrows(GeneralSecurityException::class.java) { BackupEnvelope.open(sealed, folder, generator.generateKey()) }
        sealed[sealed.lastIndex] = (sealed.last().toInt() xor 1).toByte()
        assertThrows(GeneralSecurityException::class.java) { BackupEnvelope.open(sealed, folder, key) }
        assertThrows(IllegalArgumentException::class.java) { BackupEnvelope.open(byteArrayOf(), folder, key) }
    }

    @Test
    fun verifiesChunkedReadsAndRejectsTruncationCorruptionAndExtraData() {
        val data = ByteArray(DEFAULT_BUFFER_SIZE * 2 + 1) { it.toByte() }
        val chunks = object : ByteArrayInputStream(data) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, minOf(len, 17))
        }
        verifyBackupCopy(data, chunks)
        val bad = data.copyOf().apply { this[lastIndex] = 123 }
        for (copy in listOf(data.copyOf(data.size - 1), bad, data + 0.toByte())) {
            assertThrows(IOException::class.java) { verifyBackupCopy(data, copy.inputStream()) }
        }
    }

    @Test
    fun stalledProviderIsClosedAndCannotReportSuccess() {
        var closed = false
        val source = object : ByteArrayInputStream(byteArrayOf(1)) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = 0
            override fun close() {
                closed = true
            }
        }
        assertThrows(IOException::class.java) { verifyBackupCopy(byteArrayOf(1), source) }
        assertTrue(closed)
    }
}
