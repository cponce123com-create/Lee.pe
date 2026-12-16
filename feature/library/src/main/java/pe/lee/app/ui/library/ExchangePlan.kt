package pe.lee.app.ui.library

import java.util.UUID
import pe.lee.app.data.local.LocalBackupSnapshot
import pe.lee.app.data.local.ReadingAnnotationEntity

private val exchangePattern = Regex("""Lee[.]pe-([0-9]{13})-([0-9a-f-]{36})-([0-9a-f-]{36})[.]leepebackup""")

internal fun exchangeName(device: String, now: Long): String = "Lee.pe-$now-$device-${UUID.randomUUID()}.leepebackup"

internal data class ExchangeFile(val name: String, val document: String, val created: Long) {
    val sender: String get() = exchangePattern.matchEntire(name)!!.groupValues[2]
}

internal fun exchangeCandidate(name: String, document: String, device: String): ExchangeFile? {
    val match = exchangePattern.matchEntire(name) ?: return null
    val (time, sender, nonce) = match.destructured
    val identifiersValid = listOf(sender, nonce).all {
        runCatching { UUID.fromString(it).toString() == it }.getOrDefault(false)
    }
    val valid = sender != device && document.isNotBlank() && identifiersValid
    return if (valid) ExchangeFile(name, document, time.toLong()) else null
}

internal data class ExchangeReview(
    val preview: LocalBackupPreview,
    val created: Long,
    val additions: List<ReadingAnnotationEntity>,
    val unchanged: Int,
    val conflicts: Int,
    val unmatched: Int,
    val sender: String = "",
    val alternatives: List<NoteConflict> = emptyList(),
) {
    val canPair = sender.isNotEmpty() && preview.targets.isNotEmpty()
    val titles = preview.archive.snapshot.books.associate { it.uri to it.title }

    fun selected(ids: Set<String>): LocalBackupSnapshot {
        val extras = alternatives.map { it.alternative }.filter { it.id in ids }
        return preview.archive.snapshot.copy(annotations = additions.filter { it.id in ids } + extras)
    }
}

internal fun reviewExchange(preview: LocalBackupPreview, created: Long, existing: List<ReadingAnnotationEntity>): ExchangeReview {
    val local = existing.associateBy { it.id }
    val additions = mutableListOf<ReadingAnnotationEntity>()
    val alternatives = mutableListOf<NoteConflict>()
    val reserved = preview.archive.snapshot.annotations.mapTo(mutableSetOf()) { it.id }
    reserved.addAll(local.keys)
    var unchanged = 0
    var conflicts = 0
    var unmatched = 0
    for (incoming in preview.archive.snapshot.annotations) {
        val target = preview.targets[incoming.bookUri]
        val prior = local[incoming.id]
        when {
            target == null -> unmatched++
            prior == null -> additions.add(incoming)
            prior == incoming.copy(bookUri = target.uri) -> unchanged++
            else -> {
                conflicts++
                val conflict = noteConflict(prior, incoming, target.uri)
                if (conflict != null && reserved.add(conflict.alternative.id)) alternatives.add(conflict)
            }
        }
    }
    return ExchangeReview(preview, created, additions, unchanged, conflicts, unmatched, alternatives = alternatives)
}
