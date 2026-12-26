package com.auyang.sleepsounds.sleep

import java.time.LocalTime
import java.time.MonthDay
import kotlin.math.abs

/** Small, offline digit recognizer for the two neutral-coloured axis captions. */
internal class AxisDigits(private val width: Int, private val height: Int, private val rgb: IntArray) {
    data class Caption(val clock: String?, val date: String?)

    private fun ink(x: Int, y: Int): Boolean {
        val pixel = rgb[y * width + x]
        val r = pixel shr 16 and 255
        val g = pixel shr 8 and 255
        val b = pixel and 255
        return g < 175 && abs(r - g) < 30 && abs(b - g) < 30
    }

    private fun runs(range: IntRange, present: (Int) -> Boolean): List<IntRange> {
        val spans = mutableListOf<IntRange>()
        var start = -1
        for (i in range) {
            if (present(i)) {
                if (start < 0) start = i
            } else if (start >= 0) {
                spans += start until i
                start = -1
            }
        }
        if (start >= 0) spans += start..range.last
        return spans
    }

    fun read(left: Int, right: Int, deepY: Int, step: Int): Caption {
        val xs = left until right
        val ys = deepY + step / 4 until minOf(height, deepY + step * 8 / 5)
        val lines = runs(ys) { y -> xs.any { ink(it, y) } }
        var date: String? = null
        for (line in lines) {
            if (line.count() !in step / 7..step * 2 / 5) continue
            val parts = runs(xs) { x -> line.any { ink(x, it) } }
            if (parts.size < 3) continue
            fun parse(columns: List<IntRange>): String? {
                val digits = columns.map { digit(it, line) ?: return null }
                return digits.joinToString("").padStart(2, '0')
            }
            val colon = parts.lastIndex - 2
            if (parts.size >= 5 && parts[colon].count() < line.count() * .25 &&
                runs(line) { y -> parts[colon].any { ink(it, y) } }.size == 2
            ) {
                val hour = parse(parts.subList(colon - 2, colon)) ?: continue
                val minute = parse(parts.takeLast(2)) ?: continue
                val clock = "$hour:$minute"
                if (runCatching { LocalTime.parse(clock) }.isSuccess) return Caption(clock, date)
            } else if (parts.size <= 5) {
                // The slash leans from top right to bottom left.
                for (separator in 1..parts.size - 2) {
                    if (separator > 2 || parts.size - separator > 3) continue
                    val slash = parts[separator]
                    if (slash.count() > line.count() * .58 ||
                        ink(slash.first, line.first) || ink(slash.last, line.last)) continue
                    val month = parse(parts.take(separator)) ?: continue
                    val day = parse(parts.drop(separator + 1)) ?: continue
                    if (runCatching { MonthDay.parse("--$month-$day") }.isSuccess) {
                        date = "$month-$day"
                        break
                    }
                }
            }
        }
        return Caption(null, date)
    }

    private fun digit(xs: IntRange, ys: IntRange): Int? {
        val rows = ys.filter { y -> xs.any { ink(it, y) } }
        val w = xs.count()
        val h = rows.last() - rows.first() + 1
        if (h < ys.count() * .65 || w > h * .9) return null
        if (w < .48 * h) return 1
        // Oversample each normalized cell to reduce sensitivity to scaling.
        val bits = IntArray(12)
        for (y in 0..11) for (x in 0..7) {
            var count = 0
            for (j in 0..3) for (i in 0..3) {
                val px = xs.first + (8 * x + 2 * i + 1) * w / 64
                val py = rows.first() + (8 * y + 2 * j + 1) * h / 96
                if (ink(px, py)) count++
            }
            if (count >= 8) bits[y] = bits[y] or (128 shr x)
        }
        val distances = masks.map { mask ->
            bits.indices.sumOf { (bits[it] xor mask[it]).countOneBits() }
        }
        return distances.indices.minBy { distances[it] }.takeIf { distances[it] <= 26 }
    }

    companion object {
        // 8 x 12 silhouettes for 0..9, one byte per row. No image or OCR service required.
        private val masks = listOf(
            "3c66c3c3c38383c3c3c3663c", "073ff3030303030303030303",
            "3ce6830302060c183070c0ff", "7ce68303061c1e030383c67c",
            "08181830206464c4ff060404", "7ee0c0c0fcfe830303c3c67c",
            "0c183830787ee7c3c3c37e3c", "ffff020206040c0818103020",
            "3c6ec2c3667c66c383c3e67c", "7ec3c3c3c37e3e0c0c181830",
        ).map { mask -> mask.chunked(2).map { it.toInt(16) } }
    }
}
