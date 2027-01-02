package app.stillroom.domain

import java.io.InputStream
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Category(val title: String, val description: String) {
    ALL("Library", "All accessible local media"),
    EXACT("Exact duplicates", "Identical files, grouped by content"),
    SIMILAR("Similar photos", "Bursts, edits and near-matches"),
    BLUR("Soft focus", "Photos that may be out of focus"),
    LARGE("Large videos", "Largest clips first"),
    SHORT("Short clips", "Videos below your duration limit"),
    SCREEN("Screenshots", "Captures grouped by month"),
    MOTION("Motion photos", "Stills with embedded motion"),
    PROTECTED("Protected", "Favorites and items you’ve protected"),
    REVIEW("Review queue", "Items you marked for deletion")
}

enum class Choice { KEEP, QUEUE }
enum class Preset(val title: String, val shortEdge: Int, val ratio: Double, val audioBitrate: Int) {
    HIGH("High", 1080, .72, 160_000),
    BALANCED("Balanced", 720, .44, 128_000),
    SMALL("Small", 480, .23, 96_000);
    fun bitrate(bytes: Long, duration: Long): Int {
        val source = bytes.toDouble() * 8000 / max(1L, duration)
        return (source * ratio - audioBitrate).coerceIn(180_000.0, 18_000_000.0).toInt()
    }
    fun estimate(bytes: Long, duration: Long): Long =
        ((bitrate(bytes, duration) + audioBitrate) * (duration / 8000.0) * 1.04).toLong()
    fun size(width: Int, height: Int): Pair<Int, Int> {
        if (width < 2 || height < 2) return width to height
        val scale = min(1.0, shortEdge.toDouble() / min(width, height))
        return (max(1, (width * scale / 2).roundToInt()) * 2) to
            (max(1, (height * scale / 2).roundToInt()) * 2)
    }
}

fun canQueue(protected: Boolean, favorite: Boolean) = !protected && !favorite
fun isShort(duration: Long, threshold: Long) = duration in 1 until threshold
fun savings(original: Long, copy: Long) = (original - copy).coerceAtLeast(0)
fun monthKey(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    if (millis <= 0) "Undated" else YearMonth.from(Instant.ofEpochMilli(millis).atZone(zone)).toString()

fun sha256(stream: InputStream, checkpoint: () -> Unit = {}): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(128 * 1024)
    while (true) {
        checkpoint()
        val count = stream.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

fun edgeHash(gray: IntArray, transpose: Boolean): Long {
    require(gray.size == 81)
    var result = 0L
    for (y in 0..7) for (x in 0..7) {
        val offset = y * 9 + x
        result = (result shl 1) or if (gray[offset] > gray[offset + if (transpose) 9 else 1]) 1 else 0
    }
    return result
}

fun laplacianVariance(gray: IntArray, width: Int, height: Int): Double {
    if (width < 3 || height < 3) return 0.0
    var sum = 0.0
    var squares = 0.0
    val count = (width - 2) * (height - 2)
    for (y in 1 until height - 1) for (x in 1 until width - 1) {
        val i = y * width + x
        val response = gray[i - 1] + gray[i + 1] + gray[i - width] + gray[i + width] - 4 * gray[i]
        sum += response
        squares += response * response
    }
    return max(0.0, squares / count - (sum / count) * (sum / count))
}

fun visuallySimilar(
    x1: Long, y1: Long, x2: Long, y2: Long,
    color1: ByteArray, color2: ByteArray, threshold: Int
): Boolean {
    if (color1.size != 48 || color2.size != 48) return false
    val edges = java.lang.Long.bitCount(x1 xor x2) + java.lang.Long.bitCount(y1 xor y2)
    if (edges > threshold) return false
    val colorDelta = color1.indices.sumOf { abs((color1[it].toInt() and 255) - (color2[it].toInt() and 255)) }
    return colorDelta <= (10 + threshold) * 48
}

data class Motion(val kind: String, val videoBytes: Long = 0, val videoStart: Long = -1)

fun samsungMotion(tail: ByteArray, size: Long): Motion? {
    if (tail.size < 32 || size < tail.size) return null
    val footer = tail.size - 8
    if (String(tail, footer + 4, 4, Charsets.US_ASCII) != "SEFT") return null
    val table = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
    val length = table.getInt(footer)
    if (length !in 24..footer) return null
    val start = footer - length
    if (String(tail, start, 4, Charsets.US_ASCII) != "SEFH") return null
    val count = table.getInt(start + 8)
    if (count !in 1..((footer - start - 12) / 12)) return null
    for (index in 0 until count) {
        val entry = start + 12 + index * 12
        if (table.getShort(entry + 2).toInt() != 0x0a30) continue
        val offset = table.getInt(entry + 4).toLong()
        val fieldBytes = table.getInt(entry + 8).toLong()
        val assetPosition = size - tail.size + start - offset
        if (assetPosition > 0 && fieldBytes in 36..offset) {
            return Motion("Samsung SEF", fieldBytes - 24, assetPosition + 24)
        }
    }
    return null
}

fun motionMetadata(head: String, tail: String, length: Long): Motion? {
    if ("MotionPhoto_Data" in tail && ("SEFT" in tail || "ftyp" in tail)) return Motion("Samsung SEF")
    if ("MotionPhoto" !in head && "MicroVideo" !in head) return null
    val google = Regex("""(?:MotionPhoto|MicroVideo)\s*=\s*["']1["']""").containsMatchIn(head)
    val videoItem = Regex("""<[^>]*Item:Mime\s*=\s*["']video/mp4["'][^>]*>""").find(head)?.value
    val declared = Regex("""(?:MicroVideoOffset|Item:Length)\s*=\s*["'](\d+)["']""")
    val bytes = (videoItem?.let { declared.find(it) } ?: declared.find(head.takeIf { "MicroVideoOffset" in it }.orEmpty()))
        ?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it in 1 until length } ?: 0
    return if (google) Motion("Embedded motion", bytes, if (bytes > 0) length - bytes else -1) else null
}

