package pe.lee.app.ui.library

import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal object BackupEnvelope {
    private const val IV_SIZE = 12
    private const val TAG_BITS = 128
    private const val ALGORITHM = "AES/GCM/NoPadding"

    fun seal(password: String, folder: String, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(folder.toByteArray())
        require(cipher.iv.size == IV_SIZE)
        val bytes = password.toByteArray()
        return try {
            cipher.iv + cipher.doFinal(bytes)
        } finally {
            bytes.fill(0)
        }
    }

    fun open(bytes: ByteArray, folder: String, key: SecretKey): String {
        require(bytes.size > IV_SIZE)
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_SIZE))
        cipher.updateAAD(folder.toByteArray())
        val plain = cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE)
        return try {
            plain.toString(Charsets.UTF_8)
        } finally {
            plain.fill(0)
        }
    }
}
