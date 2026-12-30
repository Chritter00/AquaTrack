package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.domain.AdditiveCategory
import com.chrittershomelab.aquarium.domain.AdditiveDosageCalculator
import com.chrittershomelab.aquarium.domain.AdditiveUnit
import com.chrittershomelab.aquarium.domain.WaterChangeMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdditiveDosageCalculatorTest {

    @Test
    fun fertilizerDosesMatchFormulasFor75GalTank() {
        val tank = 75.0
        val byId = AdditiveDosageCalculator.FERTILIZER_OPTIONS.associateBy { it.id }

        assertEquals(7.5, byId.getValue("easy_green").calculateDose(tank)!!, 0.01)
        assertEquals(7.5, byId.getValue("easy_potassium").calculateDose(tank)!!, 0.01)
        assertEquals(6.25, byId.getValue("seachem_flourish").calculateDose(tank)!!, 0.01)
        assertEquals(12.5, byId.getValue("flourish_potassium").calculateDose(tank)!!, 0.01)
        assertEquals(4.6875, byId.getValue("flourish_nitrogen").calculateDose(tank)!!, 0.01)
        assertEquals(37.5, byId.getValue("flourish_excel_initial").calculateDose(tank)!!, 0.01)
        assertEquals(7.5, byId.getValue("flourish_excel_maintenance").calculateDose(tank)!!, 0.01)
        assertFalse(byId.containsKey("seachem_equilibrium"))
    }

    @Test
    fun treatmentDosesUseCorrectVolumeBasis() {
        val tank = 75.0
        val changed = 37.5 // 50%

        assertEquals(3.75, AdditiveDosageCalculator.PRIME.calculateDose(tank, changed)!!, 0.01)
        assertEquals(150.0, AdditiveDosageCalculator.SAFE_CHLORINE.calculateDose(tank, changed)!!, 0.01)
        assertEquals(576.92, AdditiveDosageCalculator.SAFE_AMMONIA.calculateDose(tank, changed)!!, 0.1)
        assertEquals(18.75, AdditiveDosageCalculator.CLARITY.calculateDose(tank, changed)!!, 0.01)
        assertEquals(18.75, AdditiveDosageCalculator.STRESS_COAT.calculateDose(tank, changed)!!, 0.01)
        assertEquals(60.0, AdditiveDosageCalculator.EQUILIBRIUM.calculateDose(tank, changed, useNewWaterOverride = false)!!, 0.01)
        assertEquals(30.0, AdditiveDosageCalculator.EQUILIBRIUM.calculateDose(tank, changed, useNewWaterOverride = true)!!, 0.01)
        assertEquals(37.5, AdditiveDosageCalculator.STABILITY_INITIAL.calculateDose(tank, changed)!!, 0.01)
        assertEquals(18.75, AdditiveDosageCalculator.STABILITY_MAINTENANCE.calculateDose(tank, changed)!!, 0.01)
        assertEquals(37.5, AdditiveDosageCalculator.PRISTINE_INITIAL.calculateDose(tank, changed)!!, 0.01)
        assertEquals(18.75, AdditiveDosageCalculator.PRISTINE_MAINTENANCE.calculateDose(tank, changed)!!, 0.01)
    }

    @Test
    fun applySelectedFertilizersPreservesOtherAdditivesAndPreChecksOnReopen() {
        val initial = "Prime (3.8 mL), Custom Note"
        val updated = AdditiveDosageCalculator.applySelectedFertilizers(
            currentText = initial,
            selectedIds = setOf("seachem_flourish", "easy_green"),
            tankGallons = 75.0
        )

        assertEquals(
            "Prime (3.8 mL), Custom Note, Easy Green (7.5 mL), Seachem Flourish (6.3 mL)",
            updated
        )
        assertEquals(
            setOf("easy_green", "seachem_flourish"),
            AdditiveDosageCalculator.extractSelectedFertilizerIds(updated)
        )
    }

    @Test
    fun applySelectedTreatmentsUpdatesOnlyTargetCategory() {
        val initial = "Easy Green (7.5 mL), Stability (Day 1 / Initial) (37.5 mL)"
        val withConditioners = AdditiveDosageCalculator.applySelectedTreatments(
            currentText = initial,
            category = AdditiveCategory.CONDITIONERS,
            selectedIds = setOf("prime", "clarity"),
            tankGallons = 75.0,
            changedGallons = 37.5
        )
        assertEquals(
            "Easy Green (7.5 mL), Stability (Day 1 / Initial) (37.5 mL), Prime (3.8 mL), Seachem Clarity (18.8 mL)",
            withConditioners
        )
        assertEquals(
            setOf("prime", "clarity"),
            AdditiveDosageCalculator.extractSelectedTreatmentIds(withConditioners, AdditiveCategory.CONDITIONERS)
        )
        assertEquals(
            setOf("stability_initial"),
            AdditiveDosageCalculator.extractSelectedTreatmentIds(withConditioners, AdditiveCategory.BACTERIA)
        )
    }

    @Test
    fun recalculateNewWaterDosesUpdatesPrimeSafeStressCoatAndRoEquilibrium() {
        val before = "Prime (1.9 mL), Seachem Safe (Chlorine/Chloramine) (75 mg), Stress Coat (9.4 mL), Seachem Equilibrium (15.0 g), Easy Green (7.5 mL)"
        val after = AdditiveDosageCalculator.recalculateNewWaterDoses(
            currentText = before,
            tankGallons = 75.0,
            changedGallons = 37.5,
            remineralizeUseNewWater = true
        )

        assertEquals(
            "Prime (3.8 mL), Seachem Safe (Chlorine/Chloramine) (150 mg), Stress Coat (18.8 mL), Seachem Equilibrium (30.0 g), Easy Green (7.5 mL)",
            after
        )

        val afterTankMode = AdditiveDosageCalculator.recalculateNewWaterDoses(
            currentText = before,
            tankGallons = 75.0,
            changedGallons = 37.5,
            remineralizeUseNewWater = false
        )
        assertEquals(
            "Prime (3.8 mL), Seachem Safe (Chlorine/Chloramine) (150 mg), Stress Coat (18.8 mL), Seachem Equilibrium (15.0 g), Easy Green (7.5 mL)",
            afterTankMode
        )
    }

    @Test
    fun seachemCapHelperFormatsThreadsAndCaps() {
        val subCap = AdditiveDosageCalculator.formatSeachemCapHelper(3.8)
        assertTrue(subCap.contains("3.8 threads"))
        assertTrue(subCap.contains("1 cap = 5 mL"))
        assertTrue(subCap.contains("1 inner thread ≈ 1 mL"))

        val exactCap = AdditiveDosageCalculator.formatSeachemCapHelper(5.0)
        assertTrue(exactCap.contains("1 cap"))

        val mixed = AdditiveDosageCalculator.formatSeachemCapHelper(6.3)
        assertTrue(mixed.contains("1 cap + 1.3 threads"))

        val roundedToCap = AdditiveDosageCalculator.formatSeachemCapHelper(4.96)
        assertTrue(roundedToCap.contains("1 cap"))
        assertEquals("5.0 mL", AdditiveDosageCalculator.formatDose(4.96, AdditiveUnit.ML))
    }

    @Test
    fun conditionersSwitchBetweenNewWaterAndFullTankByWaterChangeMethod() {
        val tank = 75.0
        val changed = 37.5

        // Buckets (default): conditioners use new water volume
        assertEquals(
            3.75,
            AdditiveDosageCalculator.calculateTreatmentDose(
                AdditiveDosageCalculator.PRIME,
                tank,
                changed,
                waterChangeMethod = WaterChangeMethod.BUCKETS
            )!!,
            0.01
        )
        assertEquals(
            "Prime (3.8 mL)",
            AdditiveDosageCalculator.PRIME.formatToken(
                tankGallons = tank,
                changedGallons = changed,
                waterChangeMethod = WaterChangeMethod.BUCKETS
            )
        )

        // Python / Direct Fill: conditioners use full tank volume
        assertEquals(
            7.5,
            AdditiveDosageCalculator.calculateTreatmentDose(
                AdditiveDosageCalculator.PRIME,
                tank,
                changed,
                waterChangeMethod = WaterChangeMethod.PYTHON_DIRECT_FILL
            )!!,
            0.01
        )
        assertEquals(
            "Prime (7.5 mL)",
            AdditiveDosageCalculator.PRIME.formatToken(
                tankGallons = tank,
                changedGallons = changed,
                waterChangeMethod = WaterChangeMethod.PYTHON_DIRECT_FILL
            )
        )
        assertEquals(
            300.0,
            AdditiveDosageCalculator.calculateTreatmentDose(
                AdditiveDosageCalculator.SAFE_CHLORINE,
                tank,
                changed,
                waterChangeMethod = WaterChangeMethod.PYTHON_DIRECT_FILL
            )!!,
            0.01
        )
        assertEquals(
            37.5,
            AdditiveDosageCalculator.calculateTreatmentDose(
                AdditiveDosageCalculator.STRESS_COAT,
                tank,
                changed,
                waterChangeMethod = WaterChangeMethod.PYTHON_DIRECT_FILL
            )!!,
            0.01
        )
        // Clarity always uses full tank volume
        assertEquals(
            18.75,
            AdditiveDosageCalculator.calculateTreatmentDose(
                AdditiveDosageCalculator.CLARITY,
                tank,
                changed,
                waterChangeMethod = WaterChangeMethod.BUCKETS
            )!!,
            0.01
        )
        assertEquals(
            18.75,
            AdditiveDosageCalculator.calculateTreatmentDose(
                AdditiveDosageCalculator.CLARITY,
                tank,
                changed,
                waterChangeMethod = WaterChangeMethod.PYTHON_DIRECT_FILL
            )!!,
            0.01
        )
    }

    @Test
    fun recalculateAndMethodNoteRespectWaterChangeMethod() {
        val text = "Prime (7.5 mL), Easy Green (7.5 mL), Seachem Flourish (6.3 mL)"
        val buckets = AdditiveDosageCalculator.recalculateNewWaterDoses(
            currentText = text,
            tankGallons = 75.0,
            changedGallons = 37.5,
            waterChangeMethod = WaterChangeMethod.BUCKETS
        )
        assertEquals("Prime (3.8 mL), Easy Green (7.5 mL), Seachem Flourish (6.3 mL)", buckets)

        val python = AdditiveDosageCalculator.recalculateNewWaterDoses(
            currentText = buckets,
            tankGallons = 75.0,
            changedGallons = 37.5,
            waterChangeMethod = WaterChangeMethod.PYTHON_DIRECT_FILL
        )
        assertEquals("Prime (7.5 mL), Easy Green (7.5 mL), Seachem Flourish (6.3 mL)", python)

        assertEquals(
            "Dosing calculated for Buckets (new water volume: 37.5 gal)",
            AdditiveDosageCalculator.formatConditionerMethodNote(WaterChangeMethod.BUCKETS, 75.0, 37.5)
        )
        assertEquals(
            "Dosing calculated for Python / Direct Fill (full tank volume: 75 gal)",
            AdditiveDosageCalculator.formatConditionerMethodNote(WaterChangeMethod.PYTHON_DIRECT_FILL, 75.0, 37.5)
        )
        assertEquals(WaterChangeMethod.BUCKETS, WaterChangeMethod.fromKey(null))
        assertEquals(WaterChangeMethod.PYTHON_DIRECT_FILL, WaterChangeMethod.fromKey("python_direct_fill"))
    }
}
