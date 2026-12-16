package pe.lee.app.ui.library

import java.io.InputStream
import java.net.URI
import javax.net.ssl.HttpsURLConnection

private const val CONNECT_MS = 12_000
private const val READ_MS = 20_000
private const val MAX_ADDRESS = 2048
private const val HTTPS_PORT = 443
private const val MAX_HOPS = 3
private val redirects = setOf(301, 302, 303, 307, 308)

internal fun catalogAddress(input: String): URI {
    val address = input.trim()
    require(address.length in 1..MAX_ADDRESS && acquisitionHost(address) != null)
    val uri = URI(address)
    require(uri.rawFragment == null && uri.port in setOf(-1, HTTPS_PORT))
    return uri
}

internal fun nextAddress(source: URI, location: String): URI {
    require(location.isNotBlank())
    val next = catalogAddress(source.resolve(location).toString())
    require(next.host.equals(source.host, ignoreCase = true))
    return next
}

internal fun <T> readRemote(url: String, accept: String, consume: (InputStream, URI) -> T): T {
    var address = catalogAddress(url)
    repeat(MAX_HOPS + 1) {
        val connection = address.toURL().openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = CONNECT_MS
            connection.readTimeout = READ_MS
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", accept)
            val code = connection.responseCode
            if (code in redirects) {
                address = nextAddress(address, requireNotNull(connection.getHeaderField("Location")))
            } else {
                require(code == java.net.HttpURLConnection.HTTP_OK)
                return connection.inputStream.use { consume(it, address) }
            }
        } finally {
            connection.disconnect()
        }
    }
    error("Redirect limit")
}

internal fun remoteFeed(url: String): List<CatalogLink> {
    val accept = "application/opds+json, application/atom+xml, application/xml, application/json"
    return readRemote(url, accept) { input, base -> parseCatalog(previewBytes(input).decodeToString(throwOnInvalidSequence = true), base) }
}

internal fun resolveLink(base: URI?, href: String?): String? {
    if (href.isNullOrBlank()) return null
    return runCatching { base?.resolve(href)?.toString() ?: href }.getOrNull()?.takeIf { acquisitionHost(it) != null }
}
