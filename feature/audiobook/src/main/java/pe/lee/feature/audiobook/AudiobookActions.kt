package pe.lee.feature.audiobook

internal class AudiobookActions(
    val close: () -> Unit,
    val choose: (ProjectChoices) -> Unit,
    val download: () -> Unit,
    val sample: () -> Unit,
    val hear: (word: String, spoken: String) -> Unit,
    val create: () -> Unit,
    val pause: () -> Unit,
    val save: () -> Unit,
)
