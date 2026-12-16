package pe.lee.app.ui.library

import pe.lee.core.domain.ReaderAnnotation

internal data class Passage(val book: LocalBook, val entry: ReaderAnnotation, val search: String)
