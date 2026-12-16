package pe.lee.app.ui.library

import java.nio.ByteBuffer

private const val TABLE = 78
private const val ENTRY = 8
private const val SIGNATURE = 60
private const val RECORD_LIMIT = 4096
private const val RECORD_COUNT = 76
private const val TEXT_RECORDS = 8
private const val ENCRYPTION = 12
private const val MOBI = 16
private const val ENCODING = 28
private const val UTF8 = 65001
private const val WINDOWS_LATIN = 1252
private const val LENGTH_FIELD = 4
private const val U16 = 0xffff
private const val U8 = 0xff
private const val SPACE_PAIR = 0xc0
private const val BACK_REFERENCE = 0x80
private const val LITERAL_MAX = 8
private const val LOW_BITS = 7
private const val MIN_MATCH = 3
private const val MASK = 0x3fff

internal fun isPalm(bytes: ByteArray) = bytes.size >= TABLE && bytes.decodeToString(SIGNATURE, SIGNATURE + ENTRY) == "BOOKMOBI"

internal fun palmText(bytes: ByteArray): String {
    val data = ByteBuffer.wrap(bytes)
    val count = data.getShort(RECORD_COUNT).toInt() and U16
    fun offset(index: Int) = if (index == count) bytes.size else data.getInt(TABLE + index * ENTRY)
    val header = offset(0)
    require(header >= TABLE + count * ENTRY && offset(1) - header >= ENCODING + LENGTH_FIELD)
    require(bytes.decodeToString(header + MOBI, header + MOBI + LENGTH_FIELD) == "MOBI")
    require(data.getShort(header + ENCRYPTION).toInt() == 0)
    val compression = data.getShort(header).toInt()
    require(compression in 1..2)
    val records = data.getShort(header + TEXT_RECORDS).toInt() and U16
    val length = data.getInt(header + LENGTH_FIELD)
    require(records in 1 until count && length in 1..MAX_PREVIEW_BYTES)
    val output = ByteArray(length)
    var written = 0
    for (index in 1..records) {
        val from = offset(index)
        val limit = offset(index + 1)
        require(from in 0 until limit && limit <= bytes.size)
        val target = minOf(RECORD_LIMIT, length - written)
        val record = if (compression == 1) {
            require(limit - from >= target)
            bytes.copyOfRange(from, from + target)
        } else {
            unpackPalm(bytes.copyOfRange(from, limit), target)
        }
        record.copyInto(output, written)
        written += record.size
    }
    require(written == length)
    return when (data.getInt(header + ENCODING)) {
        UTF8 -> output.decodeToString(throwOnInvalidSequence = true)
        WINDOWS_LATIN -> String(output, charset("windows-1252"))
        else -> error("Unsupported encoding")
    }
}

internal fun unpackPalm(record: ByteArray, size: Int): ByteArray {
    require(size in 1..RECORD_LIMIT)
    val out = ByteArray(size)
    var input = 0
    var cursor = 0
    while (cursor < size) {
        val value = record[input++].toInt() and U8
        when {
            value in 1..LITERAL_MAX -> repeat(value) { out[cursor++] = record[input++] }
            value < BACK_REFERENCE -> out[cursor++] = value.toByte()
            value >= SPACE_PAIR -> {
                out[cursor++] = ' '.code.toByte()
                out[cursor++] = (value xor BACK_REFERENCE).toByte()
            }
            else -> {
                val pair = (value * (U8 + 1) + (record[input++].toInt() and U8)) and MASK
                val distance = pair shr MIN_MATCH
                require(distance in 1..cursor)
                repeat((pair and LOW_BITS) + MIN_MATCH) {
                    out[cursor] = out[cursor - distance]
                    cursor++
                }
            }
        }
    }
    return out
}
