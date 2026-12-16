package pe.lee.app.ui.library

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException

internal fun newestPeer(resolver: ContentResolver, folder: Uri, device: String, peer: String? = null): ExchangeFile? {
    val parent = DocumentsContract.getTreeDocumentId(folder)
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, parent)
    val projection = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE)
    val cursor = resolver.query(children, projection, null, null, null) ?: throw IOException("Missing folder")
    return cursor.use {
        var newest: ExchangeFile? = null
        while (it.moveToNext()) {
            val directory = it.getString(2) == Document.MIME_TYPE_DIR
            val candidate = exchangeCandidate(it.getString(0).orEmpty(), it.getString(1).orEmpty(), device)
                ?.takeUnless { directory }
                ?.takeIf { entry -> peer == null || entry.sender == peer }
                ?: continue
            val prior = newest
            if (prior == null || candidate.created > prior.created) newest = candidate
        }
        if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) throw IOException("Folder still loading")
        newest
    }
}
