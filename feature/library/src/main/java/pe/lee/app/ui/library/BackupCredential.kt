package pe.lee.app.ui.library

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val KEYSTORE = "AndroidKeyStore"

internal class BackupCredential(private val alias: String) {
    private fun store() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun generate(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        generator.init(
            KeyGenParameterSpec.Builder(alias, purposes)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    fun protect(password: String, folder: String): String {
        val key = store().getKey(alias, null) as? SecretKey ?: generate()
        return Base64.encodeToString(BackupEnvelope.seal(password, folder, key), Base64.NO_WRAP)
    }

    fun unlock(encoded: String, folder: String): String {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val key = checkNotNull(store().getKey(alias, null) as? SecretKey)
        return BackupEnvelope.open(bytes, folder, key)
    }

    fun clear() = store().deleteEntry(alias)
}
