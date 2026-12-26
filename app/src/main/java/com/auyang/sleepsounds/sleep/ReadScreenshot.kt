package com.auyang.sleepsounds.sleep

import android.content.ContentResolver
import android.graphics.ImageDecoder
import android.net.Uri

fun readScreenshot(resolver: ContentResolver, uri: Uri): Chart {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        val size = info.size
        require(size.width >= 480 && size.height.toLong() <= 6L * size.width) {
            "请选择完整宽度的普通截图，避免使用拼接长图"
        }
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        if (size.width > 1600) decoder.setTargetSize(1600, (1600L * size.height / size.width).toInt())
    }
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    try {
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    } finally {
        bitmap.recycle()
    }
    return HuaweiChartReader(w, h, pixels).read()
}
