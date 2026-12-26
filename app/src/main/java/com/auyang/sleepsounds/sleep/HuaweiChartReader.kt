package com.auyang.sleepsounds.sleep

import kotlin.math.abs
import kotlin.math.roundToInt

/** Huawei Health day view, full screen width. All geometry is relative to image width. */
class HuaweiChartReader(private val w: Int, private val h: Int, private val rgb: IntArray) {
    private val step = (w * 0.0895).roundToInt()
    private fun color(pixel: Int): Int {
        val r = pixel shr 16 and 255
        val g = pixel shr 8 and 255
        val b = pixel and 255
        return when {
            r > 200 && g > 145 && g - b > 55 && r - g > 15 -> 0
            r > 195 && r - g > 55 && r - b > 38 && b > 80 -> 1
            b > 155 && b - g > 48 && r - g > 30 && b - r in -30..68 -> 2
            b > 160 && b - r > 68 && r - g > 32 && g < 130 -> 3
            else -> -1
        }
    }

    fun read(): Chart {
        require(w >= 480 && h >= step * 4 && rgb.size == w * h) { "请使用完整宽度的睡眠日视图" }
        // Find four aligned rows. A rolling sum avoids locking onto a single flat
        // part of a gradient, a coloured button, or the weekly histogram below.
        val votes = IntArray(h + step * 3)
        for (y in 0 until h step 2) {
            for (x in 0 until w step 3) {
                val row = color(rgb[y * w + x])
                if (row >= 0) votes[y + (3 - row) * step]++
            }
        }
        val radius = (step * .34).roundToInt()
        val deepY = (step * 3..h - radius - 1).maxBy { y ->
            (y - radius..y + radius).sumOf { votes[it] }
        }
        val labels = IntArray(w) { x ->
            var best = -1
            var score = 3
            for (row in 0..3) {
                val center = deepY - (3 - row) * step
                var count = 0
                for (k in -4..4) {
                    val y = center + k * step / 16
                    if (y in 0 until h && color(rgb[y * w + x]) == row) count++
                }
                if (count > score) {
                    best = row
                    score = count
                }
            }
            best
        }
        // Drop isolated JPEG edges, preserve narrow awake bands.
        val clean = labels.mapIndexed { x, row ->
            if (row == labels.getOrNull(x - 1) || row == labels.getOrNull(x + 1)) row else -1
        }
        val left = clean.indexOfFirst { it >= 0 }
        val right = clean.indexOfLast { it >= 0 }
        val error = "未找到完整分期图，请选择华为运动健康「睡眠 · 日」原图，保留左右两端"
        require(left >= 0 && right - left > .76 * w && left > 0 && right < w - 1) { error }
        val bands = mutableListOf<Band>()
        var last = left
        var start = left
        for (x in left..right) {
            if (clean[x] < 0) continue
            require(x - last <= w / 100) { error }
            if (clean[x] != clean[last]) {
                val split = (last + x + 1) / 2
                bands += Band(Stage.entries[clean[last]], split - start)
                start = split
            }
            last = x
        }
        bands += Band(Stage.entries[clean[last]], right + 1 - start)
        require(bands.size in 2..180 && bands.any { it.stage == Stage.LIGHT }) { error }
        val text = AxisDigits(w, h, rgb)
        val first = text.read(0, w / 5, deepY, step)
        val second = text.read(w - w / 5, w, deepY, step)
        return Chart(bands, first.clock, second.clock, first.date, second.date)
    }
}
