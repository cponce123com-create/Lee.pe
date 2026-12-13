package pe.lee.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import pe.lee.app.data.repository.AudioProgressStore

class StorageDigestTest {
    @Test
    fun keepsExistingFileNamesAndAudioKeys() {
        val expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals(expected, storageDigest("abc"))
        assertEquals("position_$expected", AudioProgressStore.positionKey("abc"))
    }
}
