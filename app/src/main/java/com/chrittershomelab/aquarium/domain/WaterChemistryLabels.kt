package com.chrittershomelab.aquarium.domain

import java.util.Locale

/**
 * Shared beginner-friendly display labels for water chemistry parameters and nutrients.
 * Formats NH3, NO2, NO3, and PO4 as plain-English names with chemical formulas in parentheses.
 * Internal keys, Room columns, JSON fields, and calculation logic remain unchanged.
 */
object WaterChemistryLabels {
    const val AMMONIA = "Ammonia (NH₃)"
    const val NITRITE = "Nitrite (NO₂)"
    const val NITRATE = "Nitrate (NO₃)"
    const val PHOSPHATE = "Phosphate (PO₄)"
    const val POTASSIUM = "Potassium (K)"
    const val PH = "pH"
    const val TEMP = "Temp"
    const val PPM_UNIT = "ppm"

    /**
     * Maps a raw formula or nutrient key (case-insensitive, ASCII or subscript)
     * to a consistent UI display label.
     */
    fun forKey(key: String): String = when (key.trim().lowercase(Locale.ROOT)) {
        "nh3", "nh₃", "ammonia" -> AMMONIA
        "no2", "no₂", "nitrite" -> NITRITE
        "no3", "no₃", "nitrate" -> NITRATE
        "po4", "po₄", "phosphate" -> PHOSPHATE
        "k" -> "K"
        "fe" -> "Fe"
        "mg" -> "Mg"
        "ca" -> "Ca"
        "b" -> "B"
        "cu" -> "Cu"
        "mn" -> "Mn"
        "mo" -> "Mo"
        "zn" -> "Zn"
        else -> key.replaceFirstChar { it.uppercase() }
    }

    fun maxNitrate(maxPpm: Double): String =
        "Max $NITRATE ≤ ${"%.0f".format(Locale.US, maxPpm)} $PPM_UNIT"

    fun maxNitrateCompact(maxPpm: Double): String =
        "≤${"%.0f".format(Locale.US, maxPpm)} $PPM_UNIT"

    fun formatPpmBand(label: String, min: Double?, max: Double?, decimals: Int): String? {
        if (min == null || max == null) return null
        val fmt = "%.${decimals}f"
        val minText = fmt.format(Locale.US, min)
        val maxText = fmt.format(Locale.US, max)
        return if (minText == maxText) {
            "$label $minText $PPM_UNIT"
        } else {
            "$label $minText–$maxText $PPM_UNIT"
        }
    }
}
