package com.example.core

import com.example.ui.theme.AppLanguage

object NumberFormatter {
    private val easternArabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun toLocalizedDigits(input: String, language: AppLanguage): String {
        if (language != AppLanguage.ARABIC) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(easternArabicDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatPlayTime(playTimeMs: Long, language: AppLanguage): String {
        val totalMinutes = (playTimeMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (language == AppLanguage.ARABIC) {
            toLocalizedDigits("$hours س $minutes د", language)
        } else {
            "${hours}h ${minutes}m"
        }
    }
}
