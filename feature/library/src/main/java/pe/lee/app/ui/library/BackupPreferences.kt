package pe.lee.app.ui.library

import org.json.JSONObject
import pe.lee.app.data.local.BookEntity
import pe.lee.app.data.repository.AudioProgressStore
import pe.lee.app.data.repository.SettingsRepository
import pe.lee.core.domain.BackupArchiveException

private const val MAX_AUDIO_MS = 315_360_000_000L
private const val MAX_EPUB_SETTINGS = 32_000
private const val MAX_VOICE_ID = 512
private const val MIN_AUDIO_SPEED = 0.75
private const val MIN_TTS_SPEED = 0.5
private const val MAX_ZOOM = 3.0
private val rotations = setOf(0.0, 90.0, 180.0, 270.0)

private fun Any.inRange(range: ClosedFloatingPointRange<Double>): Boolean = this is Number && toDouble() in range

private val preferenceRules = mapOf<String, (Any) -> Boolean>(
    "epub-preferences:" to { it is String && it.length <= MAX_EPUB_SETTINGS },
    "reader-brightness:" to { it.inRange(-1.0..1.0) },
    "keep-screen-on:" to { it is Boolean },
    "audio-speed:" to { it.inRange(MIN_AUDIO_SPEED..2.0) },
    "tts-speed:" to { it.inRange(MIN_TTS_SPEED..2.0) },
    "tts-voice:" to { it is String && it.length <= MAX_VOICE_ID },
    "pdf-continuous:" to { it is Boolean },
    "pdf-zoom:" to { it.inRange(1.0..MAX_ZOOM) },
    "pdf-rotation:" to { it is Number && it.toDouble() in rotations },
)

private fun validPosition(value: Any): Boolean = value is Number &&
    value.toDouble() == value.toLong().toDouble() &&
    value.toLong() in 0L..MAX_AUDIO_MS

/** Validate before merging anything into Room. Older archives may omit any setting. */
internal fun validateBackupPreferences(settings: JSONObject) {
    fun checkValue(key: String, valid: (Any) -> Boolean) {
        if (!settings.isNull(key) && !valid(settings.get(key))) {
            throw BackupArchiveException(BackupArchiveException.Reason.INVALID_DATA)
        }
    }
    preferenceRules.forEach { (key, valid) -> checkValue(key, valid) }
    checkValue("audioPositionMs", ::validPosition)
}

/** A broken optional setting must not block exporting the library. Report each omission. */
internal fun bookPreferences(book: BookEntity, library: Map<String, *>, positions: Map<String, *>, onOmitted: () -> Unit): JSONObject {
    val extras = JSONObject()
    for ((key, valid) in preferenceRules) {
        val value = library[key + book.uri] ?: continue
        if (valid(value)) extras.put(key, value) else onOmitted()
    }
    if (book.format == "Audio") {
        val position = positions[AudioProgressStore.positionKey(book.uri)] ?: 0L
        if (validPosition(position)) extras.put("audioPositionMs", position) else onOmitted()
    }
    return extras
}

/** Rebind only absent keys. Preserve explicit local values, including false and zero. */
internal fun missingReaderSettings(settings: JSONObject, uri: String, current: Map<String, *>): Map<String, Any> = buildMap {
    for ((prefix, valid) in preferenceRules) {
        val key = prefix + uri
        val value = settings.opt(prefix)
        if (value == null || key in current || !valid(value)) continue
        val typed = when (prefix) {
            "pdf-rotation:" -> (value as Number).toInt()
            "reader-brightness:", "pdf-zoom:", "audio-speed:", "tts-speed:" -> (value as Number).toFloat()
            else -> value
        }
        put(key, typed)
    }
}

internal fun SettingsRepository.Editor.restorePreferences(settings: JSONObject, localUri: String, currentSettings: Map<String, *>) {
    missingReaderSettings(settings, localUri, currentSettings).forEach { (key, value) ->
        when (value) {
            is String -> putString(key, value)
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Float -> putFloat(key, value)
        }
    }
}
