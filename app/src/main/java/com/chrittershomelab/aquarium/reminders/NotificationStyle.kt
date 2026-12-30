package com.chrittershomelab.aquarium.reminders

/**
 * User-selectable notification rendering style for configurable AquaTrack channels
 * (Water Change and Water Test).
 */
enum class ConfigurableNotificationStyle(
    val storageKey: String,
    val displayLabel: String,
    val shortDescription: String
) {
    PROGRESS_LIVE_UPDATE(
        storageKey = "progress_live_update",
        displayLabel = "ProgressStyle",
        shortDescription = "Segmented progress bar (API 36+ status bar chip, standard bar on API 29–35)."
    ),
    METRIC_STYLE(
        storageKey = "metric_style",
        displayLabel = "MetricStyle",
        shortDescription = "3-metric strip on API 37+, BigTextStyle summary fallback on API 29–36."
    );

    companion object {
        fun fromKey(key: String?): ConfigurableNotificationStyle =
            entries.firstOrNull { it.storageKey == key } ?: PROGRESS_LIVE_UPDATE
    }
}
