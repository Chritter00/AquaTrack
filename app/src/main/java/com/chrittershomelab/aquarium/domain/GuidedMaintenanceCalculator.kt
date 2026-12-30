package com.chrittershomelab.aquarium.domain

import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Resolved plan for a guided water change walkthrough, including NO3-scaled
 * percentage/volume math, Seachem Prime dosing, and target temperature range.
 */
data class WaterChangePlan(
    val tankGallons: Double,
    val configuredRange: WaterChangeVolumeRange,
    val adjustForNitrates: Boolean,
    val latestNitratePpm: Double?,
    val nitrateThresholdPpm: Double,
    val isNitrateElevated: Boolean,
    val isNo3ScaledApplied: Boolean,
    val isMissingNitrateReading: Boolean,
    val resolvedPercent: Int,
    val drainedGallons: Double,
    val fullTankPrimeMl: Double,
    val bucketPrimeMl: Double,
    val singleValueSuggestionPercent: Int?,
    val targetTemperatureLabel: String?
) {
    /**
     * Optional short helper banner for NO3-scaling status in the UI.
     */
    val nitrateStatusMessage: String?
        get() = when {
            !adjustForNitrates -> null
            isMissingNitrateReading -> "No recent NO₃ reading - using base $resolvedPercent%"
            isNitrateElevated && !configuredRange.isRange && singleValueSuggestionPercent != null ->
                "Latest NO₃: ${formatPpm(latestNitratePpm!!)} (high) — consider draining up to $singleValueSuggestionPercent%"
            isNitrateElevated ->
                "NO₃-scaled • ${formatPpm(latestNitratePpm!!)} (above ${formatPpm(nitrateThresholdPpm)} limit)"
            else ->
                "NO₃-scaled • ${formatPpm(latestNitratePpm!!)} (within target)"
        }

    companion object {
        private fun formatPpm(ppm: Double): String =
            if (ppm % 1.0 == 0.0) "${ppm.toInt()} ppm" else "${String.format(Locale.US, "%.1f", ppm)} ppm"
    }
}

object GuidedMaintenanceCalculator {
    const val DEFAULT_NITRATE_THRESHOLD_PPM = 40.0
    const val PRIME_ML_PER_50_GAL = 5.0
    const val PRIME_GALLONS_BASE = 50.0
    const val ELEVATED_NO3_SUGGESTION_PERCENT = 45

    /**
     * Computes Seachem Prime dose in milliliters using the standard 5 mL per 50 gal ratio.
     */
    fun calculatePrimeDoseMl(gallons: Double): Double {
        if (gallons <= 0.0) return 0.0
        return (gallons / PRIME_GALLONS_BASE) * PRIME_ML_PER_50_GAL
    }

    /**
     * Formats mL to one decimal place (e.g. `7.5 mL`, `2.6 mL`).
     */
    fun formatPrimeMl(ml: Double): String =
        String.format(Locale.US, "%.1f mL", ml)

    /**
     * Formats gallons cleanly (up to 2 decimal places without unnecessary trailing zeros,
     * e.g. `26.25 gal` or `30 gal`).
     */
    fun formatGallons(gallons: Double): String {
        val rounded = (gallons * 100.0).roundToInt() / 100.0
        return when {
            rounded % 1.0 == 0.0 -> "${rounded.toInt()} gal"
            (rounded * 10.0) % 1.0 == 0.0 -> String.format(Locale.US, "%.1f gal", rounded)
            else -> String.format(Locale.US, "%.2f gal", rounded)
        }
    }

    fun resolveWaterChangePlan(
        reminder: MaintenanceReminderEntity,
        tankGallons: Double,
        latestNitratePpm: Double?,
        maxNitratePpm: Double?,
        targetTempRange: SweetSpotRange? = null,
        temperatureUnit: TemperatureUnit = TemperatureUnit.FAHRENHEIT
    ): WaterChangePlan {
        val range = WaterChangeVolumeRange.resolve(reminder)
        val safeGallons = tankGallons.coerceAtLeast(0.0)
        val threshold = (maxNitratePpm ?: DEFAULT_NITRATE_THRESHOLD_PPM).coerceAtLeast(10.0)
        val adjust = reminder.adjustForNitrates

        val isMissingNo3 = adjust && latestNitratePpm == null
        val isElevated = latestNitratePpm != null && latestNitratePpm >= threshold

        val resolvedPercent: Int
        val isNo3ScaledApplied: Boolean
        val singleValueSuggestion: Int?

        if (adjust) {
            when {
                isMissingNo3 -> {
                    resolvedPercent = range.minPercent
                    isNo3ScaledApplied = false
                    singleValueSuggestion = null
                }
                range.isRange -> {
                    resolvedPercent = if (isElevated) range.maxPercent else range.minPercent
                    isNo3ScaledApplied = true
                    singleValueSuggestion = null
                }
                else -> {
                    // Single value configured (e.g., 35%)
                    resolvedPercent = range.minPercent
                    isNo3ScaledApplied = true
                    singleValueSuggestion = if (isElevated && range.minPercent < ELEVATED_NO3_SUGGESTION_PERCENT) {
                        ELEVATED_NO3_SUGGESTION_PERCENT
                    } else {
                        null
                    }
                }
            }
        } else {
            resolvedPercent = range.minPercent
            isNo3ScaledApplied = false
            singleValueSuggestion = null
        }

        val drainedGallons = safeGallons * (resolvedPercent / 100.0)
        val fullTankPrimeMl = calculatePrimeDoseMl(safeGallons)
        val bucketPrimeMl = calculatePrimeDoseMl(drainedGallons)
        val targetTempLabel = targetTempRange?.formatTarget(temperatureUnit = temperatureUnit)

        return WaterChangePlan(
            tankGallons = safeGallons,
            configuredRange = range,
            adjustForNitrates = adjust,
            latestNitratePpm = latestNitratePpm,
            nitrateThresholdPpm = threshold,
            isNitrateElevated = isElevated,
            isNo3ScaledApplied = isNo3ScaledApplied,
            isMissingNitrateReading = isMissingNo3,
            resolvedPercent = resolvedPercent.coerceIn(1, 100),
            drainedGallons = drainedGallons,
            fullTankPrimeMl = fullTankPrimeMl,
            bucketPrimeMl = bucketPrimeMl,
            singleValueSuggestionPercent = singleValueSuggestion,
            targetTemperatureLabel = targetTempLabel
        )
    }
}
