package com.forest.app.domain

/** Optional event colours. Stored as short keys; unknown keys fall back to the theme accent. */
object EventColors {
    const val DEFAULT = ""
    const val RED = "red"
    const val ORANGE = "orange"
    const val YELLOW = "yellow"
    const val GREEN = "green"
    const val BLUE = "blue"
    const val PURPLE = "purple"
    const val PINK = "pink"

    val all: List<String> = listOf(DEFAULT, RED, ORANGE, YELLOW, GREEN, BLUE, PURPLE, PINK)

    fun normalize(raw: String?): String {
        val value = raw?.trim()?.lowercase().orEmpty()
        return if (value in all) value else DEFAULT
    }

    fun argb(key: String?): Int? = when (normalize(key)) {
        RED -> 0xFFE5534B.toInt()
        ORANGE -> 0xFFE08A2E.toInt()
        YELLOW -> 0xFFC9A227.toInt()
        GREEN -> 0xFF2E9B5B.toInt()
        BLUE -> 0xFF3579D6.toInt()
        PURPLE -> 0xFF8B5CF6.toInt()
        PINK -> 0xFFD65A9A.toInt()
        else -> null
    }
}
