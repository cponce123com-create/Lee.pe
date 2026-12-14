package pe.lee.app.ui.library

import org.json.JSONArray
import org.json.JSONObject
import pe.lee.app.data.local.LocalBackupSnapshot

internal fun appendBackupRecords(
    root: JSONObject,
    snapshot: LocalBackupSnapshot,
    librarySettings: Map<String, *>,
    audioPositions: Map<String, *>,
    onOmitted: () -> Unit = {},
) {
    val books = JSONArray()
    val annotations = JSONArray()
    val sessions = JSONArray()
    val collections = JSONArray()
    val bookSettings = JSONObject()
    for (b in snapshot.books) {
        val bookJson = JSONObject().put("uri", b.uri).put("title", b.title)
            .put("format", b.format).put("importedAt", b.importedAt)
            .put("lastOpenedAt", b.lastOpenedAt)
            .put("epubLocator", b.epubLocator)
            .put("readProgress", b.readProgress.toDouble())
            .put("pdfPageIndex", b.pdfPageIndex)
            .put("isFavorite", b.isFavorite).put("collectionId", b.collectionId)
        // Version 2: every shelf of the book, not just the legacy single name.
        val collectionNames = snapshot.bookCollectionNames[b.uri].orEmpty()
        if (collectionNames.isNotEmpty()) {
            bookJson.put("collections", JSONArray(collectionNames))
        }
        books.put(bookJson)
        bookSettings.put(b.uri, bookPreferences(b, librarySettings, audioPositions, onOmitted))
    }
    for (collection in snapshot.collections) {
        collections.put(
            JSONObject()
                .put("name", collection.name)
                .put("sortOrder", collection.sortOrder),
        )
    }
    for (a in snapshot.annotations) {
        annotations.put(
            JSONObject().put("id", a.id).put("bookUri", a.bookUri)
                .put("kind", a.kind).put("locatorJson", a.locatorJson)
                .put("selectedText", a.selectedText).put("noteText", a.noteText)
                .put("colorArgb", a.colorArgb).put("createdAt", a.createdAt)
                .put("updatedAt", a.updatedAt),
        )
    }
    for (s in snapshot.sessions) {
        sessions.put(
            JSONObject().put("dayKey", s.dayKey).put("bookUri", s.bookUri)
                .put("durationSeconds", s.durationSeconds),
        )
    }
    root.put("books", books).put("annotations", annotations)
        .put("sessions", sessions).put("settings", bookSettings)
        .put("collections", collections)
}
