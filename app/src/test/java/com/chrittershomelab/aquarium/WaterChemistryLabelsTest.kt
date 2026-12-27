package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.domain.WaterChemistryLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaterChemistryLabelsTest {

    @Test
    fun primaryConstantsUsePlainEnglishWithSubscriptFormulas() {
        assertEquals("Ammonia (NH₃)", WaterChemistryLabels.AMMONIA)
        assertEquals("Nitrite (NO₂)", WaterChemistryLabels.NITRITE)
        assertEquals("Nitrate (NO₃)", WaterChemistryLabels.NITRATE)
        assertEquals("Phosphate (PO₄)", WaterChemistryLabels.PHOSPHATE)
        assertEquals("Potassium (K)", WaterChemistryLabels.POTASSIUM)
    }

    @Test
    fun forKeyNormalizesAsciiSubscriptAndWordVariants() {
        assertEquals("Ammonia (NH₃)", WaterChemistryLabels.forKey("nh3"))
        assertEquals("Ammonia (NH₃)", WaterChemistryLabels.forKey("NH₃"))
        assertEquals("Ammonia (NH₃)", WaterChemistryLabels.forKey(" ammonia "))
        assertEquals("Nitrite (NO₂)", WaterChemistryLabels.forKey("no2"))
        assertEquals("Nitrite (NO₂)", WaterChemistryLabels.forKey("NO₂"))
        assertEquals("Nitrite (NO₂)", WaterChemistryLabels.forKey("Nitrite"))
        assertEquals("Nitrate (NO₃)", WaterChemistryLabels.forKey("no3"))
        assertEquals("Nitrate (NO₃)", WaterChemistryLabels.forKey("NO₃"))
        assertEquals("Nitrate (NO₃)", WaterChemistryLabels.forKey("nitrate"))
        assertEquals("Phosphate (PO₄)", WaterChemistryLabels.forKey("po4"))
        assertEquals("Phosphate (PO₄)", WaterChemistryLabels.forKey("PO₄"))
        assertEquals("Phosphate (PO₄)", WaterChemistryLabels.forKey("phosphate"))
        assertEquals("K", WaterChemistryLabels.forKey("k"))
        assertEquals("Fe", WaterChemistryLabels.forKey("fe"))
        assertEquals("Calcium", WaterChemistryLabels.forKey("calcium"))
    }

    @Test
    fun maxNitrateAndCompactFormattersIncludeExpectedText() {
        assertEquals("Max Nitrate (NO₃) ≤ 25 ppm", WaterChemistryLabels.maxNitrate(25.0))
        assertEquals("≤25 ppm", WaterChemistryLabels.maxNitrateCompact(25.0))
    }

    @Test
    fun formatPpmBandFormatsRangeAndReturnsNullWhenIncomplete() {
        assertEquals(
            "Nitrate (NO₃) 15–25 ppm",
            WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.NITRATE, 15.0, 25.0, 0)
        )
        assertEquals(
            "Phosphate (PO₄) 0.5–1.0 ppm",
            WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.PHOSPHATE, 0.5, 1.0, 1)
        )
        assertEquals(
            "Potassium (K) 15–20 ppm",
            WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.POTASSIUM, 15.0, 20.0, 0)
        )
        assertEquals(
            "Potassium (K) 15 ppm",
            WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.POTASSIUM, 15.0, 15.0, 0)
        )
        assertEquals(
            "Phosphate (PO₄) 1.0 ppm",
            WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.PHOSPHATE, 1.0, 1.0, 1)
        )
        assertNull(WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.NITRATE, null, 25.0, 0))
        assertNull(WaterChemistryLabels.formatPpmBand(WaterChemistryLabels.NITRATE, 15.0, null, 0))
    }
}
