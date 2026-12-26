package com.auyang.sleepsounds.ui

object TagNaming {
    private val defaultPattern = Regex("^标签(\\d+)$")

    fun clean(rawName: String?): String? = rawName?.trim()?.takeIf { it.isNotEmpty() }

    fun nextDefault(existingNames: Collection<String>): String {
        val used = existingNames.mapNotNull { name ->
            defaultPattern.matchEntire(name.trim())?.groupValues?.get(1)?.toIntOrNull()
        }.toSet()
        var candidate = 1
        while (candidate in used) candidate += 1
        return "标签$candidate"
    }
}
