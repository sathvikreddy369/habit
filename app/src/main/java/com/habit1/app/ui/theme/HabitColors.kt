package com.habit1.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Curated palette and utilities for habit-specific custom colors.
 */
object HabitColors {

    /**
     * Default habit accent color (Peach / Coral, matching reference design).
     */
    val DEFAULT_COLOR_HEX = "#F08A6C"
    val DEFAULT_COLOR = Color(0xFFF08A6C)

    /**
     * Curated 16-tone Editorial Palette: restrained, cohesive tones that harmonize
     * across Light, Dark, and AMOLED Black themes without visual clutter.
     */
    val PALETTE: List<Pair<String, Color>> = listOf(
        Pair("#F08A6C", Color(0xFFF08A6C)), // Muted Coral (Default)
        Pair("#5C7AEA", Color(0xFF5C7AEA)), // Cobalt
        Pair("#2D9CDB", Color(0xFF2D9CDB)), // Cerulean
        Pair("#4BA3C3", Color(0xFF4BA3C3)), // Steel Blue
        Pair("#27AE60", Color(0xFF27AE60)), // Sage Emerald
        Pair("#52B788", Color(0xFF52B788)), // Meadow Sage
        Pair("#16A085", Color(0xFF16A085)), // Deep Teal
        Pair("#E67E22", Color(0xFFE67E22)), // Warm Amber
        Pair("#D4A373", Color(0xFFD4A373)), // Sand Gold
        Pair("#E06C75", Color(0xFFE06C75)), // Soft Terracotta
        Pair("#D96B98", Color(0xFFD96B98)), // Dusty Rose
        Pair("#8E6CE0", Color(0xFF8E6CE0)), // Soft Violet
        Pair("#8D7B68", Color(0xFF8D7B68)), // Warm Taupe
        Pair("#64748B", Color(0xFF64748B)), // Cool Slate
        Pair("#94A3B8", Color(0xFF94A3B8)), // Silver Mist
        Pair("#334155", Color(0xFF334155))  // Graphite
    )

    /**
     * Safely parse a hex color string (e.g. "#F08A6C") to Compose Color,
     * falling back to [DEFAULT_COLOR] on null or invalid format.
     */
    fun parseColor(hex: String?): Color {
        if (hex.isNullOrBlank()) return DEFAULT_COLOR
        return try {
            val cleanHex = hex.removePrefix("#")
            val colorLong = when (cleanHex.length) {
                6 -> 0xFF000000 or cleanHex.toLong(16)
                8 -> cleanHex.toLong(16)
                else -> return DEFAULT_COLOR
            }
            Color(colorLong)
        } catch (e: Exception) {
            DEFAULT_COLOR
        }
    }
}
