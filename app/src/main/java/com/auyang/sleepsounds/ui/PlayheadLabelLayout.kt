package com.auyang.sleepsounds.ui

object PlayheadLabelLayout {
    fun leftFor(
        centerX: Float,
        labelWidth: Float,
        containerWidth: Float,
        padding: Float = 4f,
    ): Float {
        val maximumLeft = (containerWidth - labelWidth - padding).coerceAtLeast(padding)
        return (centerX - labelWidth / 2f).coerceIn(padding, maximumLeft)
    }
}
