@file:Suppress("MagicNumber")

package pe.lee.feature.sharecard.studio

internal enum class Output(val mime: String, val ext: String) {
    PNG("image/png", "png"),
    JPEG("image/jpeg", "jpg"),
    WEBP("image/webp", "webp"),
    ZIP("application/zip", "zip"),
    MP4("video/mp4", "mp4"),
    GIF("image/gif", "gif"),
    ANIMATED("image/webp", "webp"),
}

internal fun slides(text: String): List<String> {
    val result = mutableListOf<String>()
    for (paragraph in text.split(Regex("""(?m)^---\s*$"""))) {
        var rest = paragraph.trim()
        while (rest.codePointCount(0, rest.length) > 180) {
            val end = rest.offsetByCodePoints(0, 180)
            val boundary = rest.lastIndexOfAny(charArrayOf(' ', '\n'), end)
            val cut = if (boundary > 90) boundary else end
            result.add(rest.take(cut))
            rest = rest.drop(cut).trimStart()
        }
        if (rest.isNotEmpty()) result.add(rest)
    }
    return result
}

internal data class Sequence(
    val design: Design,
    val output: Output = Output.PNG,
    val width: Int = 1080,
    val duration: Int = 0,
    val effect: Int = 0,
    val backgrounds: List<Int> = emptyList(),
    val sound: Sound = Sound(),
) {
    val pages = slides(design.quote)
    val height = (width / design.ratio / 2).toInt() * 2
    val seconds = if (duration > 0) duration else ((design.count + 13) / 14 + 2).coerceIn(5, 60)
    val scenes = maxOf(1, backgrounds.size, pages.size)
    val moving = output in listOf(Output.MP4, Output.GIF, Output.ANIMATED)
    val series = moving || output == Output.ZIP
    fun at(index: Int): Design {
        val page = pages[index * pages.size / scenes]
        val id = if (backgrounds.isEmpty()) null else backgrounds[index % backgrounds.size]
        return if (id == null) {
            design.copy(quote = page)
        } else {
            design.copy(quote = page, style = id, photo = "", shade = maxOf(.52f, design.shade))
        }
    }
}
