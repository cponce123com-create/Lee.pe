package pe.lee.app.ui.library

import java.security.MessageDigest
import pe.lee.app.data.local.ReadingAnnotationEntity

internal data class NoteConflict(val local: ReadingAnnotationEntity, val alternative: ReadingAnnotationEntity)

internal fun ReadingAnnotationEntity.revisionCopy(): ReadingAnnotationEntity {
    val values = listOf(id, kind, locatorJson, selectedText, noteText, colorArgb?.toString(), createdAt.toString())
    val encoded = values.joinToString("") { value -> if (value == null) "-" else "${value.length}:$value" }
    val digest = MessageDigest.getInstance("SHA-256").digest(encoded.toByteArray()).toHexString()
    return copy(id = "revision-$digest")
}

internal fun noteConflict(local: ReadingAnnotationEntity, remote: ReadingAnnotationEntity, uri: String): NoteConflict? {
    val sameSource = local.bookUri == uri && local.kind == remote.kind && local.createdAt == remote.createdAt
    val differentText = local.noteText != remote.noteText || local.selectedText != remote.selectedText
    return if (sameSource && differentText) NoteConflict(local, remote.revisionCopy()) else null
}
