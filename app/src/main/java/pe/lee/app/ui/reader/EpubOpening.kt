package pe.lee.app.ui.reader

import android.content.Context
import android.net.Uri
import java.io.IOException
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import pe.lee.app.R

internal suspend fun openReaderEpub(context: Context, uri: Uri, offline: Uri?): Publication =
    openReaderResource(uri, offline, Publication::close) { source ->
        val url: AbsoluteUrl = source.toAbsoluteUrl() ?: throw IOException(context.getString(R.string.reader_file_unavailable))
        val httpClient = DefaultHttpClient()
        val retriever = AssetRetriever(context.contentResolver, httpClient)
        val asset = retriever.retrieve(url).getOrElse {
            throw IOException(context.getString(R.string.epub_open_failed))
        }
        var transferred = false
        try {
            val parser = DefaultPublicationParser(
                context = context,
                httpClient = httpClient,
                assetRetriever = retriever,
                pdfFactory = null,
            )
            val publication = PublicationOpener(parser).open(asset, allowUserInteraction = false).getOrElse {
                throw IOException(context.getString(R.string.epub_invalid_file))
            }
            transferred = true
            publication
        } finally {
            if (!transferred) asset.close()
        }
    }
