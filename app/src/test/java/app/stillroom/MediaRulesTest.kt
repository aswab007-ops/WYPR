package app.stillroom

import app.stillroom.domain.*
import java.time.Instant
import java.time.ZoneOffset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class MediaRulesTest {
    @Test fun timeIndexMatchesExhaustiveGrouping() {
        val random = kotlin.random.Random(94)
        val rows = List(800) { n ->
            Signature(n.toString().padStart(5, '0'), random.nextLong(0, 180) * 86400000L,
                100, 100, if (n % 7 == 0) "same" else null,
                random.nextLong(256), random.nextLong(256), ByteArray(48) { random.nextInt(60).toByte() })
        }
        for (threshold in listOf(6,18,36)) {
            val expected = mutableListOf<List<String>>()
            val used = mutableSetOf<String>()
            for (row in rows) {
                if (!used.add(row.uri)) continue
                val matches = rows.filter { it.uri !in used && kotlin.math.abs(it.taken - row.taken) <= WINDOW }
                    .sortedBy { kotlin.math.abs(it.taken - row.taken) }.take(100)
                    .filter { row.matches(it, threshold) }.map { it.uri }
                used.addAll(matches)
                if (matches.isNotEmpty()) expected.add(listOf(row.uri) + matches)
            }
            assertEquals(expected, similarGroups(rows, threshold) {})
        }
    }

    @Test fun byteIdenticalCopiesHaveEqualDigests() {
        val original = "synthetic file".encodeToByteArray()
        assertEquals(sha256(original.inputStream()), sha256(original.copyOf().inputStream()))
        assertNotEquals(sha256(original.inputStream()), sha256("another file".byteInputStream()))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256("abc".byteInputStream()))
    }

    @Test fun visualMatchesRequireEdgesAndColor() {
        val gray = IntArray(81) { (it % 9) * 20 + it / 9 }
        val x = edgeHash(gray, false)
        val y = edgeHash(gray, true)
        assertTrue(visuallySimilar(x, y, x xor 3, y, ByteArray(48) { 70 }, ByteArray(48) { 74 }, 12))
        assertFalse(visuallySimilar(x, y, x.inv(), y.inv(), ByteArray(48), ByteArray(48), 12))
        assertFalse(visuallySimilar(x, y, x, y, ByteArray(48), ByteArray(48) { 100 }, 12))
    }

    @Test fun flatImageHasLowerSharpnessThanCheckerboard() {
        val flat = IntArray(12 * 12) { 120 }
        val contrast = IntArray(12 * 12) { if ((it / 12 + it % 12) % 2 == 0) 255 else 0 }
        assertEquals(0.0, laplacianVariance(flat, 12, 12), 0.001)
        assertTrue(laplacianVariance(contrast, 12, 12) > 900)
    }

    @Test fun strictDurationAndStorageBounds() {
        assertTrue(isShort(1999, 2000))
        assertFalse(isShort(2000, 2000))
        assertFalse(isShort(0, 2000))
        assertEquals(450L, savings(650, 200))
        assertEquals(0L, savings(100, 200))
        assertEquals(480 to 854, Preset.SMALL.size(1080, 1920))
        val presets = Preset.entries.map { it.estimate(20_000_000, 15_000) }
        assertTrue(presets[0] > presets[1] && presets[1] > presets[2])
    }

    @Test fun monthUsesZoneAndHandlesUndatedAssets() {
        val date = Instant.parse("2026-01-01T01:00:00Z").toEpochMilli()
        assertEquals("2026-01", monthKey(date, ZoneOffset.UTC))
        assertEquals("2025-12", monthKey(date, ZoneOffset.ofHours(-8)))
        assertEquals("Undated", monthKey(0))
    }

    @Test fun favoriteOrExplicitProtectionPreventsQueueing() {
        assertTrue(canQueue(false, false))
        assertFalse(canQueue(true, false))
        assertFalse(canQueue(false, true))
    }

    @Test fun motionRecognizesKnownMarkersWithoutAssumingOffsetValid() {
        assertEquals(500L, motionMetadata("GCamera:MicroVideo=\"1\" GCamera:MicroVideoOffset=\"500\"", "", 1500)?.videoBytes)
        assertEquals(0L, motionMetadata("GCamera:MotionPhoto=\"1\" GCamera:MicroVideoOffset=\"500\"", "", 100)?.videoBytes)
        assertEquals("Samsung SEF", motionMetadata("", "MotionPhoto_Data SEFT", 1500)?.kind)
        assertNull(motionMetadata("", "arbitrary text", 1500))
    }

    @Test fun samsungTrailerFindsVideoBeforeTheFooter() {
        val raw = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
            .put("SEFH".encodeToByteArray()).putInt(106).putInt(1)
            .putShort(0).putShort(0x0a30).putInt(128).putInt(124)
            .putInt(24).put("SEFT".encodeToByteArray()).array()
        assertEquals(Motion("Samsung SEF", 100, 888), samsungMotion(raw, 1024))
        raw[8] = 127
        assertNull(samsungMotion(raw, 1024))
    }
}

