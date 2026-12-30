package com.chrittershomelab.aquarium.domain

import com.chrittershomelab.aquarium.data.local.entity.MaintenanceReminderEntity
import com.chrittershomelab.aquarium.data.local.entity.TankEntity
import com.chrittershomelab.aquarium.data.local.entity.TankFiltrationEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.data.local.entity.WaterLogEntity
import com.chrittershomelab.aquarium.domain.model.BioloadBreakdown
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.domain.model.TankSizePreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TankSummaryFormatter {

    fun formatTankSummary(
        tank: TankEntity,
        breakdown: BioloadBreakdown,
        filtrations: List<TankFiltrationEntity>,
        stockItems: List<TankStockWithSpecies>,
        latestWaterLog: WaterLogEntity?,
        upcomingReminders: List<MaintenanceReminderEntity>
    ): String {
        val preset = TankSizePreset.fromKey(tank.sizePreset)
            ?: TankSizePreset.inferFromDimensions(tank.lengthIn, tank.widthIn, tank.heightIn, tank.gallons)

        val enabledFilters = filtrations.filter { it.enabled }
        val fishAndInverts = stockItems.filter {
            it.species.category == SpeciesCategory.FISH || it.species.category == SpeciesCategory.INVERTEBRATE
        }
        val plants = stockItems.filter { it.species.category == SpeciesCategory.PLANT }

        return buildString {
            appendLine("=== AquaTrack Tank Summary: ${tank.name} ===")
            appendLine(
                "Dimensions: ${formatDim(tank.lengthIn)} × ${formatDim(tank.widthIn)} × ${formatDim(tank.heightIn)} in " +
                    "(${preset.shortLabel}) • ${formatDim(tank.gallons)} gal • Footprint: ${breakdown.footprintAreaSqIn.toInt()} sq in"
            )
            appendLine(
                buildString {
                    append("Water: ${tank.waterType.displayName}")
                    if (tank.isPlanted) {
                        append(" • Planted: Yes • CO₂: ${if (tank.hasCo2) "Yes" else "No"}")
                    } else {
                        append(" • Planted: No")
                    }
                    if (tank.isWalstadMethod) append(" • Walstad Method: Yes")
                }
            )

            if (enabledFilters.isEmpty()) {
                appendLine(
                    if (tank.isWalstadMethod) {
                        "Filtration: None configured (Walstad Mode: Low/No-Filter Active)"
                    } else {
                        "Filtration: None configured"
                    }
                )
            } else {
                val filterDesc = enabledFilters.joinToString(", ") { filter ->
                    val name = filter.label.ifBlank { filter.filterType.displayName }
                    val gph = BioloadCalculator.resolvedLoadedGph(filter).toInt()
                    val stages = buildString {
                        if (filter.hasMechanical) append("M")
                        if (filter.hasBiological) append("B")
                        if (filter.hasChemical) append("C")
                    }.ifEmpty { "None" }
                    val rated = filter.maxGal?.takeIf { it > 0.0 }?.let { ", max ${formatDim(it)}g" }.orEmpty()
                    val extVol = filter.externalWaterVolumeGal.takeIf { it > 0.0 }?.let { ", +${formatDimTwo(it)}g" }.orEmpty()
                    "$name (${gph} GPH$rated$extVol, $stages)"
                }
                val effVolSuffix = if (breakdown.externalFilterWaterGallons > 0.0) {
                    " • ${formatDimTwo(breakdown.effectiveVolumeGallons)} gal effective (+${formatDimTwo(breakdown.externalFilterWaterGallons)} gal filter)"
                } else {
                    ""
                }
                appendLine(
                    "Filtration: $filterDesc • ${breakdown.turnoverRate}x real turnover$effVolSuffix [${breakdown.filtrationStatus.label}]"
                )
                if (tank.isWalstadMethod && breakdown.turnoverRate < BioloadCalculator.MIN_TURNOVER_TARGET) {
                    appendLine("  i Walstad Mode: Low/No-Filter Active")
                }
                breakdown.filtrationWarningSummary?.let { warning ->
                    appendLine("  ! $warning")
                }
            }

            val visualState = resolveBioloadVisualState(
                netPct = breakdown.effectiveNitrogenLoadPct,
                grossPct = breakdown.grossStockingPct,
                effectiveReductionPct = breakdown.effectiveReductionPct,
                isExperiencedAcknowledged = false,
                plantBarWidthPct = breakdown.plantBarWidthPct,
                filterBarWidthPct = breakdown.filterBarWidthPct,
                trackMaxPct = breakdown.trackMaxPct
            )
            appendLine()
            appendLine("Bioload Breakdown (${visualState.statusLabel}):")
            appendLine("• Gross Stocking: ${breakdown.fishLoadPercent}%")
            appendLine("• Plant Offset: -${breakdown.plantOffsetPercent}%")
            appendLine("• Filtration Offset: -${breakdown.filtrationOffsetPercent}%")
            if (breakdown.effectiveReductionPct > 0.0) {
                appendLine("• Combined Offset: -${"%.1f".format(Locale.US, breakdown.effectiveReductionPct)}%")
            }
            appendLine("• Effective Nitrogen Load: ${breakdown.netBioloadPercent}% (${visualState.subtitleText})")

            if (breakdown.advisories.isNotEmpty()) {
                appendLine("Advisories:")
                breakdown.advisories.forEach { appendLine("  - $it") }
            }

            appendLine()
            appendLine("Fish & Invertebrates (${fishAndInverts.sumOf { it.stock.quantity }}):")
            if (fishAndInverts.isEmpty()) {
                appendLine("• None")
            } else {
                fishAndInverts.forEach { item ->
                    appendLine(
                        "• ${item.stock.quantity}× ${item.species.commonName} (${item.species.scientificName}) [${item.stock.sizeStage.displayName}]"
                    )
                }
            }

            appendLine()
            appendLine("Plants (${plants.sumOf { it.stock.quantity }}):")
            if (plants.isEmpty()) {
                appendLine("• None")
            } else {
                plants.forEach { item ->
                    appendLine("• ${item.stock.quantity}× ${item.species.commonName} (${item.species.scientificName})")
                }
            }

            if (latestWaterLog != null) {
                val dateFmt = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault())
                appendLine()
                appendLine("Latest Water Test (${dateFmt.format(Date(latestWaterLog.timestampMillis))}):")
                appendLine(
                    "• pH ${"%.1f".format(latestWaterLog.ph)} | Temp ${"%.1f".format(latestWaterLog.tempF)}°F | " +
                        "NH₃ ${"%.2f".format(latestWaterLog.ammoniaPpm)} | NO₂ ${"%.2f".format(latestWaterLog.nitritePpm)} | " +
                        "NO₃ ${"%.0f".format(latestWaterLog.nitratePpm)} ppm"
                )
            }

            if (upcomingReminders.isNotEmpty()) {
                appendLine()
                appendLine("Active Reminders:")
                upcomingReminders.forEach { reminder ->
                    val freq = if (!reminder.isRepeating || reminder.intervalDays <= 0) {
                        "one-time"
                    } else {
                        "every ${reminder.intervalDays}d"
                    }
                    appendLine("• ${reminder.title} ($freq)")
                }
            }

            if (tank.notes.isNotBlank()) {
                appendLine()
                appendLine("Notes: ${tank.notes}")
            }
        }.trim()
    }

    private fun formatDim(value: Double): String {
        return if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
    }

    private fun formatDimTwo(value: Double): String = BioloadCalculator.formatVolumeGal(value)
}
