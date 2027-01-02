package app.stillroom.domain

import java.util.TreeMap
import java.util.TreeSet
import kotlin.math.abs

data class Signature(val uri: String, val taken: Long, val width: Int, val height: Int,
    val digest: String?, val hashX: Long, val hashY: Long, val colors: ByteArray) {
    private fun ratio() = width.toDouble() / height.coerceAtLeast(1)
    fun matches(other: Signature, tolerance: Int) =
        (digest == null || digest != other.digest) && abs(ratio() - other.ratio()) < .25 &&
            visuallySimilar(hashX, hashY, other.hashX, other.hashY, colors, other.colors, tolerance)
}

const val WINDOW = 35L * 86_400_000

// Input is in SQLite URI order. Index numbers therefore also break equal-distance ties.
fun similarGroups(rows: List<Signature>, tolerance: Int, checkpoint: () -> Unit): List<List<String>> {
    val times = TreeMap<Long, TreeSet<Int>>()
    rows.forEachIndexed { i, row -> times.getOrPut(row.taken) { TreeSet() }.add(i) }
    fun remove(i: Int): Boolean {
        val date = rows[i].taken
        val bucket = times[date] ?: return false
        if (!bucket.remove(i)) return false
        if (bucket.isEmpty()) times.remove(date)
        return true
    }
    val groups = mutableListOf<List<String>>()
    for ((i, anchor) in rows.withIndex()) {
        checkpoint()
        if (!remove(i)) continue
        val date = anchor.taken
        var left = times.floorEntry(date)
        var right = times.higherEntry(date)
        var l = left?.value?.first()
        var r = right?.value?.first()
        val matches = mutableListOf<Int>()
        for (step in 0 until 100) {
            val dl = left?.let { date - it.key } ?: Long.MAX_VALUE
            val dr = right?.let { it.key - date } ?: Long.MAX_VALUE
            if (minOf(dl, dr) > WINDOW) break
            val index = if (dl < dr || (dl == dr && requireNotNull(l) < requireNotNull(r))) {
                val next = requireNotNull(l)
                l = left?.value?.higher(next)
                if (l == null) {
                    left = times.lowerEntry(rows[next].taken)
                    l = left?.value?.first()
                }
                next
            } else {
                val next = requireNotNull(r)
                r = right?.value?.higher(next)
                if (r == null) {
                    right = times.higherEntry(rows[next].taken)
                    r = right?.value?.first()
                }
                next
            }
            if (anchor.matches(rows[index], tolerance)) matches.add(index)
        }
        if (matches.isNotEmpty()) {
            groups.add(listOf(anchor.uri) + matches.map { remove(it); rows[it].uri })
        }
    }
    return groups
}
