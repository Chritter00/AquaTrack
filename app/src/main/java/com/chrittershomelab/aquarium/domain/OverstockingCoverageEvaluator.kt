package com.chrittershomelab.aquarium.domain

import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.domain.model.ReminderType
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Target water change percentage (single value or inclusive range).
 * Defaults to 35–45% when unspecified.
 */
data class WaterChangeVolumeRange(
    val minPercent: Int,
    val maxPercent: Int
) {
    val midpointPercent: Double
        get() = (minPercent + maxPercent) / 2.0

    val isRange: Boolean
        get() = minPercent != maxPercent

    fun effectivePercent(adjustForNitrates: Boolean): Double =
        if (adjustForNitrates) maxPercent.toDouble() else midpointPercent

    fun format(): String =
        if (minPercent == maxPercent) "$minPercent%" else "$minPercent–$maxPercent%"

    fun formatUpperEnd(): String = "$maxPercent%"

    companion object {
        const val DEFAULT_MIN_PERCENT = 35
        const val DEFAULT_MAX_PERCENT = 45
        const val DEFAULT_RANGE_LABEL = "35–45%"

        val DEFAULT = WaterChangeVolumeRange(DEFAULT_MIN_PERCENT, DEFAULT_MAX_PERCENT)

        private val SINGLE_REGEX = Regex("""^\s*(\d{1,3})\s*%?\s*$""")
        private val RANGE_REGEX = Regex("""^\s*(\d{1,3})\s*%?\s*(?:[-–—]|to)\s*(\d{1,3})\s*%?\s*$""", RegexOption.IGNORE_CASE)

        fun resolve(minPercent: Int?, maxPercent: Int?): WaterChangeVolumeRange {
            val safeMin = minPercent?.coerceIn(1, 100)
            val safeMax = maxPercent?.coerceIn(1, 100)
            return when {
                safeMin != null && safeMax != null -> WaterChangeVolumeRange(
                    minPercent = minOf(safeMin, safeMax),
                    maxPercent = maxOf(safeMin, safeMax)
                )
                safeMin != null -> WaterChangeVolumeRange(safeMin, safeMin)
                safeMax != null -> WaterChangeVolumeRange(safeMax, safeMax)
                else -> DEFAULT
            }
        }

        fun resolve(reminder: MaintenanceReminderEntity): WaterChangeVolumeRange =
            resolve(reminder.waterChangeMinPercent, reminder.waterChangeMaxPercent)

        /**
         * Suggests a water change percentage based on the latest NO3 reading vs tank max target.
         * Returns null when NO3 is comfortably below the threshold so the UI keeps the neutral default.
         */
        fun suggestFromNitrate(
            latestNitratePpm: Double?,
            maxNitratePpm: Double?
        ): Int? {
            val no3 = latestNitratePpm ?: return null
            val maxNo3 = (maxNitratePpm ?: 40.0).coerceAtLeast(10.0)
            return when {
                no3 >= maxNo3 * 1.5 -> 50
                no3 >= maxNo3 -> 35
                no3 >= maxNo3 * 0.75 -> 25
                else -> null
            }
        }

        /**
         * Resolves the pre-filled water change percentage for a reminder.
         * For NO3-scaled reminders, prefers the nitrate-suggested percentage (clamped to the
         * reminder's configured range if applicable) or falls back to the range's effective percent.
         */
        fun resolveTargetPercent(
            reminder: MaintenanceReminderEntity,
            latestNitratePpm: Double? = null,
            maxNitratePpm: Double? = null
        ): Int {
            val range = resolve(reminder)
            if (reminder.adjustForNitrates) {
                val suggested = suggestFromNitrate(latestNitratePpm, maxNitratePpm)
                if (suggested != null) {
                    return suggested.coerceIn(range.minPercent, maxOf(range.maxPercent, suggested))
                }
                return range.effectivePercent(adjustForNitrates = true).roundToInt().coerceIn(1, 100)
            }
            return range.minPercent.coerceIn(1, 100)
        }

        /**
         * Parses user input such as "40", "40%", "35-45", "35–45%", or "35 to 45".
         * Blank input returns [DEFAULT] (35–45%). Invalid input returns null.
         */
        fun parse(raw: String): WaterChangeVolumeRange? {
            if (raw.isBlank()) return DEFAULT
            SINGLE_REGEX.matchEntire(raw)?.let { match ->
                val value = match.groupValues[1].toIntOrNull() ?: return null
                if (value !in 1..100) return null
                return WaterChangeVolumeRange(value, value)
            }
            RANGE_REGEX.matchEntire(raw)?.let { match ->
                val first = match.groupValues[1].toIntOrNull() ?: return null
                val second = match.groupValues[2].toIntOrNull() ?: return null
                if (first !in 1..100 || second !in 1..100) return null
                return WaterChangeVolumeRange(minOf(first, second), maxOf(first, second))
            }
            return null
        }

        fun formatForEditor(minPercent: Int?, maxPercent: Int?): String {
            if (minPercent == null && maxPercent == null) return ""
            return resolve(minPercent, maxPercent).format().removeSuffix("%")
        }
    }
}

enum class OverstockingCoverageState {
    NOT_OVERSTOCKED,
    COVERED,
    NITRATE_ELEVATED,
    UNDER_COVERED,
    NO_REMINDER
}

data class OverstockingCoverageResult(
    val isOverstocked: Boolean,
    val state: OverstockingCoverageState,
    val weeklyTurnoverPercent: Double,
    val requiredWeeklyTurnoverPercent: Double,
    val activeWaterChangeReminderCount: Int,
    val primaryFrequencyLabel: String?,
    val primaryRangeLabel: String?,
    val primaryUpperEndPercent: Int?,
    val latestNitratePpm: Double?,
    val maxNitrateTargetPpm: Double?,
    val maxNitrateDriverName: String?,
    val isNitrateAboveTarget: Boolean,
    val isCoveredByReminder: Boolean,
    val recommendedWeeklyPercent: Int,
    val recommendedScheduleLabel: String,
    val standardRecommendationMessage: String?,
    val managedAdvisoryMessage: String?,
    val tierKey: String? = null
) {
    val needsAttention: Boolean
        get() = state == OverstockingCoverageState.NITRATE_ELEVATED ||
            state == OverstockingCoverageState.UNDER_COVERED ||
            state == OverstockingCoverageState.NO_REMINDER

    companion object {
        const val MANAGED_BADGE_LABEL = "Overstocked · Managed"
    }
}

/**
 * Evaluates whether a tank's active Water Change reminders and latest logged NO₃ (nitrate)
 * readings cover an overstocked bioload.
 */
object OverstockingCoverageEvaluator {

    const val TIER_1_MAX_BIOLOAD = 120f
    const val TIER_2_MAX_BIOLOAD = 150f

    const val TIER_1_REQUIRED_WEEKLY_PCT = 25.0
    const val TIER_2_REQUIRED_WEEKLY_PCT = 40.0
    const val TIER_3_REQUIRED_WEEKLY_PCT = 80.0

    fun evaluate(
        bioloadPercent: Float,
        reminders: List<MaintenanceReminderEntity>,
        latestNitratePpm: Double?,
        maxNitrateTargetPpm: Double?,
        maxNitrateDriverName: String? = null
    ): OverstockingCoverageResult {
        val isOverstocked = bioloadPercent > 100f
        if (!isOverstocked) {
            return OverstockingCoverageResult(
                isOverstocked = false,
                state = OverstockingCoverageState.NOT_OVERSTOCKED,
                weeklyTurnoverPercent = 0.0,
                requiredWeeklyTurnoverPercent = 0.0,
                activeWaterChangeReminderCount = 0,
                primaryFrequencyLabel = null,
                primaryRangeLabel = null,
                primaryUpperEndPercent = null,
                latestNitratePpm = latestNitratePpm,
                maxNitrateTargetPpm = maxNitrateTargetPpm,
                maxNitrateDriverName = maxNitrateDriverName,
                isNitrateAboveTarget = false,
                isCoveredByReminder = false,
                recommendedWeeklyPercent = 0,
                recommendedScheduleLabel = "",
                standardRecommendationMessage = null,
                managedAdvisoryMessage = null
            )
        }

        val requiredWeeklyPct: Double
        val recommendedWeeklyPct: Int
        val recommendedScheduleLabel: String
        val increaseTargetText: String
        val tierKey: String
        when {
            bioloadPercent <= TIER_1_MAX_BIOLOAD -> {
                tierKey = "TIER_1"
                requiredWeeklyPct = TIER_1_REQUIRED_WEEKLY_PCT
                recommendedWeeklyPct = 30
                recommendedScheduleLabel = "1x weekly (25–30%)"
                increaseTargetText = "30% weekly"
            }
            bioloadPercent <= TIER_2_MAX_BIOLOAD -> {
                tierKey = "TIER_2"
                requiredWeeklyPct = TIER_2_REQUIRED_WEEKLY_PCT
                recommendedWeeklyPct = 45
                recommendedScheduleLabel = "1x weekly (40–50%) or 2x weekly (25%)"
                increaseTargetText = "45% weekly"
            }
            else -> {
                tierKey = "TIER_3"
                requiredWeeklyPct = TIER_3_REQUIRED_WEEKLY_PCT
                recommendedWeeklyPct = 80
                recommendedScheduleLabel = "2x weekly (40%+) or every few days"
                increaseTargetText = "80% weekly (e.g. 2x weekly 40%)"
            }
        }

        val activeWcReminders = reminders.filter {
            it.enabled && it.type == ReminderType.WATER_CHANGE && it.isRepeating && it.intervalDays > 0
        }
        val scoredReminders = activeWcReminders.map { reminder ->
            val range = WaterChangeVolumeRange.resolve(reminder)
            val effectivePct = range.effectivePercent(reminder.adjustForNitrates)
            val intervalDays = reminder.intervalDays.coerceAtLeast(1)
            val weeklyTurnover = (7.0 / intervalDays.toDouble()) * effectivePct
            Triple(reminder, range, weeklyTurnover)
        }

        val totalWeeklyTurnover = scoredReminders.sumOf { it.third }
        val roundedWeeklyTurnover = (totalWeeklyTurnover * 10.0).roundToInt() / 10.0
        val primaryEntry = scoredReminders.maxWithOrNull(
            compareBy<Triple<MaintenanceReminderEntity, WaterChangeVolumeRange, Double>> { it.third }
                .thenByDescending { -it.first.intervalDays }
        )

        val primaryFrequencyLabel = primaryEntry?.let { formatFrequencyLabel(it.first.intervalDays) }
        val primaryRangeLabel = primaryEntry?.second?.format()
        val primaryUpperEndPercent = primaryEntry?.second?.maxPercent

        val isCovered = activeWcReminders.isNotEmpty() && totalWeeklyTurnover + 0.001 >= requiredWeeklyPct
        val isNitrateAboveTarget = latestNitratePpm != null &&
            maxNitrateTargetPpm != null &&
            latestNitratePpm > maxNitrateTargetPpm

        val state = when {
            isNitrateAboveTarget -> OverstockingCoverageState.NITRATE_ELEVATED
            activeWcReminders.isEmpty() -> OverstockingCoverageState.NO_REMINDER
            isCovered -> OverstockingCoverageState.COVERED
            else -> OverstockingCoverageState.UNDER_COVERED
        }

        val standardMessage = "Recommended: $recommendedScheduleLabel water changes for this bioload."

        val managedMessage = when (state) {
            OverstockingCoverageState.NITRATE_ELEVATED -> {
                val ppmText = formatNitrate(latestNitratePpm ?: 0.0)
                if (primaryUpperEndPercent != null) {
                    "Nitrates above target ($ppmText ppm) — lean toward the upper end ($primaryUpperEndPercent%) or add an extra change."
                } else {
                    "Nitrates above target ($ppmText ppm) — add a water change reminder ($increaseTargetText recommended)."
                }
            }
            OverstockingCoverageState.COVERED -> {
                val freq = primaryFrequencyLabel ?: "scheduled"
                val range = primaryRangeLabel ?: WaterChangeVolumeRange.DEFAULT_RANGE_LABEL
                "Covered by your $freq $range water change reminder."
            }
            OverstockingCoverageState.UNDER_COVERED -> {
                "Consider increasing your water change reminder to $increaseTargetText for this bioload."
            }
            OverstockingCoverageState.NO_REMINDER -> {
                "Consider adding a water change reminder ($increaseTargetText) for this bioload."
            }
            OverstockingCoverageState.NOT_OVERSTOCKED -> null
        }

        return OverstockingCoverageResult(
            isOverstocked = true,
            state = state,
            weeklyTurnoverPercent = roundedWeeklyTurnover,
            requiredWeeklyTurnoverPercent = requiredWeeklyPct,
            activeWaterChangeReminderCount = activeWcReminders.size,
            primaryFrequencyLabel = primaryFrequencyLabel,
            primaryRangeLabel = primaryRangeLabel,
            primaryUpperEndPercent = primaryUpperEndPercent,
            latestNitratePpm = latestNitratePpm,
            maxNitrateTargetPpm = maxNitrateTargetPpm,
            maxNitrateDriverName = maxNitrateDriverName,
            isNitrateAboveTarget = isNitrateAboveTarget,
            isCoveredByReminder = isCovered,
            recommendedWeeklyPercent = recommendedWeeklyPct,
            recommendedScheduleLabel = recommendedScheduleLabel,
            standardRecommendationMessage = standardMessage,
            managedAdvisoryMessage = managedMessage,
            tierKey = tierKey
        )
    }

    fun formatFrequencyLabel(intervalDays: Int): String {
        val safeDays = intervalDays.coerceAtLeast(1)
        return when (safeDays) {
            1 -> "daily"
            7 -> "weekly"
            14 -> "biweekly"
            21 -> "every-3-weeks"
            28 -> "monthly"
            else -> "every-$safeDays-days"
        }
    }

    fun formatNitrate(value: Double): String {
        return if (abs(value - value.roundToInt()) < 0.05) {
            value.roundToInt().toString()
        } else {
            "%.1f".format(value)
        }
    }
}
