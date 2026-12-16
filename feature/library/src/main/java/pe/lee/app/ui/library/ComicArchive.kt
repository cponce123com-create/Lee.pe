package pe.lee.app.ui.library

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipFile

private const val MIB = 1024 * 1024
private const val MAX_PAGE = 16 * MIB
private const val MAX_COMIC = 128 * MIB
private const val MAX_ENTRIES = 4096
private const val MAX_NAME = 512
private const val SORT_WIDTH = 10
private val digits = Regex("[0-9]+")
private val pageTypes = setOf("jpg", "jpeg", "png", "webp")

internal fun InputStream.copyComicBytes(output: OutputStream, limit: Int) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var remaining = limit
    while (true) {
        val count = read(buffer)
        if (count < 0) return
        require(count in 1..remaining)
        output.write(buffer, 0, count)
        remaining -= count
    }
}

internal class ComicArchive(val file: File, val pages: List<String>) {
    fun page(index: Int): ByteArray = ZipFile(file).use { zip ->
        val entry = requireNotNull(zip.getEntry(pages[index]))
        val output = ByteArrayOutputStream()
        zip.getInputStream(entry).use { it.copyComicBytes(output, MAX_PAGE) }
        output.toByteArray()
    }
}

internal fun openComic(input: InputStream, cache: File): ComicArchive {
    val file = File.createTempFile("comic-", ".cbz", cache)
    var completed = false
    try {
        file.outputStream().use { input.copyComicBytes(it, MAX_COMIC) }
        val archive = ZipFile(file).use { zip ->
            require(zip.size() in 1..MAX_ENTRIES)
            val names = zip.entries().asSequence()
                .filter { !it.isDirectory && !it.name.startsWith("__MACOSX/") }
                .filter { it.name.substringAfterLast('.', "").lowercase() in pageTypes }
                .map {
                    require(it.name.length <= MAX_NAME && it.size in 1L..MAX_PAGE.toLong())
                    it.name
                }
                .toList()
            require(names.isNotEmpty() && names.distinct().size == names.size)
            val pages = names.map { name ->
                name to digits.replace(name.lowercase()) { it.value.padStart(SORT_WIDTH, '0') }
            }.sortedBy { it.second }.map { it.first }
            ComicArchive(file, pages)
        }
        completed = true
        return archive
    } finally {
        if (!completed) file.delete()
    }
}
