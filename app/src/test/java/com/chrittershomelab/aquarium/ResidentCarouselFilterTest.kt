package com.chrittershomelab.aquarium

import com.chrittershomelab.aquarium.data.local.entity.SpeciesEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockEntity
import com.chrittershomelab.aquarium.data.local.entity.TankStockWithSpecies
import com.chrittershomelab.aquarium.domain.model.GrowthRate
import com.chrittershomelab.aquarium.domain.model.SpeciesCategory
import com.chrittershomelab.aquarium.ui.screens.ResidentFilter
import com.chrittershomelab.aquarium.ui.screens.computeResidentCarouselState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResidentCarouselFilterTest {

    private fun stockItem(
        stockId: Long,
        commonName: String,
        scientificName: String,
        category: SpeciesCategory,
        quantity: Int
    ): TankStockWithSpecies = TankStockWithSpecies(
        stock = TankStockEntity(
            id = stockId,
            tankId = 1L,
            speciesId = stockId,
            quantity = quantity
        ),
        species = SpeciesEntity(
            id = stockId,
            commonName = commonName,
            scientificName = scientificName,
            category = category,
            adultSizeIn = 2.0,
            baseBioloadScore = 1.0,
            filtrationOffsetScore = 0.0,
            growthRate = GrowthRate.MEDIUM
        )
    )

    @Test
    fun `hides invertebrates chip when no invertebrates are stocked`() {
        val stock = listOf(
            stockItem(1, "Neon Tetra", "Paracheirodon innesi", SpeciesCategory.FISH, 10),
            stockItem(2, "Java Fern", "Microsorum pteropus", SpeciesCategory.PLANT, 3)
        )

        val state = computeResidentCarouselState(stock, ResidentFilter.ALL)

        assertFalse(state.hasInvertebrates)
        assertEquals(
            listOf(ResidentFilter.ALL, ResidentFilter.FISH, ResidentFilter.PLANTS),
            state.visibleFilters
        )
        assertEquals(13, state.totalCount)
        assertEquals(10, state.fishCount)
        assertEquals(3, state.plantCount)
        assertEquals(0, state.invertebrateCount)
    }

    @Test
    fun `shows invertebrates chip when at least one invertebrate is stocked`() {
        val stock = listOf(
            stockItem(1, "Neon Tetra", "Paracheirodon innesi", SpeciesCategory.FISH, 10),
            stockItem(2, "Amano Shrimp", "Caridina multidentata", SpeciesCategory.INVERTEBRATE, 4)
        )

        val state = computeResidentCarouselState(stock, ResidentFilter.INVERTEBRATES)

        assertTrue(state.hasInvertebrates)
        assertEquals(
            listOf(
                ResidentFilter.ALL,
                ResidentFilter.FISH,
                ResidentFilter.PLANTS,
                ResidentFilter.INVERTEBRATES
            ),
            state.visibleFilters
        )
        assertEquals(ResidentFilter.INVERTEBRATES, state.effectiveFilter)
        assertEquals(listOf("Amano Shrimp"), state.displayedItems.map { it.species.commonName })
    }

    @Test
    fun `resets filter to all when last invertebrate is removed`() {
        val remainingStock = listOf(
            stockItem(1, "Cardinal Tetra", "Paracheirodon axelrodi", SpeciesCategory.FISH, 8),
            stockItem(2, "Anubias Nana", "Anubias barteri var. nana", SpeciesCategory.PLANT, 2)
        )

        val state = computeResidentCarouselState(remainingStock, ResidentFilter.INVERTEBRATES)

        assertFalse(state.hasInvertebrates)
        assertEquals(ResidentFilter.ALL, state.effectiveFilter)
        assertEquals(
            listOf("Anubias Nana", "Cardinal Tetra"),
            state.displayedItems.map { it.species.commonName }
        )
    }

    @Test
    fun `sorts displayed residents alphabetically case-insensitively within selected category`() {
        val stock = listOf(
            stockItem(1, "zebra Danio", "Danio rerio", SpeciesCategory.FISH, 6),
            stockItem(2, "Angelfish", "Pterophyllum scalare", SpeciesCategory.FISH, 2),
            stockItem(3, "Cardinal Tetra", "Paracheirodon axelrodi", SpeciesCategory.FISH, 10),
            stockItem(4, "Val Spiralis", "Vallisneria spiralis", SpeciesCategory.PLANT, 5),
            stockItem(5, "anubias Barteri", "Anubias barteri", SpeciesCategory.PLANT, 2),
            stockItem(6, "Nerite Snail", "Neritina natalensis", SpeciesCategory.INVERTEBRATE, 3),
            stockItem(7, "Amano Shrimp", "Caridina multidentata", SpeciesCategory.INVERTEBRATE, 4)
        )

        val allState = computeResidentCarouselState(stock, ResidentFilter.ALL)
        assertEquals(
            listOf(
                "Amano Shrimp",
                "Angelfish",
                "anubias Barteri",
                "Cardinal Tetra",
                "Nerite Snail",
                "Val Spiralis",
                "zebra Danio"
            ),
            allState.displayedItems.map { it.species.commonName }
        )

        val fishState = computeResidentCarouselState(stock, ResidentFilter.FISH)
        assertEquals(
            listOf("Angelfish", "Cardinal Tetra", "zebra Danio"),
            fishState.displayedItems.map { it.species.commonName }
        )
        assertEquals(18, fishState.countFor(ResidentFilter.FISH))

        val plantState = computeResidentCarouselState(stock, ResidentFilter.PLANTS)
        assertEquals(
            listOf("anubias Barteri", "Val Spiralis"),
            plantState.displayedItems.map { it.species.commonName }
        )

        val invertState = computeResidentCarouselState(stock, ResidentFilter.INVERTEBRATES)
        assertEquals(
            listOf("Amano Shrimp", "Nerite Snail"),
            invertState.displayedItems.map { it.species.commonName }
        )
    }

    @Test
    fun `keeps fish or plants filter active with empty list when that category has no stock`() {
        val stock = listOf(
            stockItem(1, "Java Moss", "Taxiphyllum barbieri", SpeciesCategory.PLANT, 1)
        )

        val fishState = computeResidentCarouselState(stock, ResidentFilter.FISH)

        assertEquals(ResidentFilter.FISH, fishState.effectiveFilter)
        assertTrue(fishState.displayedItems.isEmpty())
        assertEquals(0, fishState.fishCount)
        assertEquals(1, fishState.totalCount)
    }
}
