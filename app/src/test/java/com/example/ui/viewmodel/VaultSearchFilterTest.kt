package com.example.ui.viewmodel

import com.example.data.model.MovieItem
import com.example.data.model.PhysicalFormat
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSearchFilterTest {

    private val sampleMovies = listOf(
        MovieItem(
            id = "m1",
            title = "Blade Runner 2049",
            releaseYear = 2017L,
            director = "Denis Villeneuve",
            genres = listOf("Sci-Fi", "Neo-Noir"),
            cast = listOf("Ryan Gosling", "Harrison Ford", "Ana de Armas"),
            physicalFormat = PhysicalFormat.FOUR_K_UHD.label,
            userRating = 5.0,
            barcode = "012569828346",
            createdAt = Timestamp(400L, 0)
        ),
        MovieItem(
            id = "m2",
            title = "Arrival",
            releaseYear = 2016L,
            director = "Denis Villeneuve",
            genres = listOf("Sci-Fi", "Drama"),
            cast = listOf("Amy Adams", "Jeremy Renner"),
            physicalFormat = PhysicalFormat.BLU_RAY.label,
            userRating = 4.5,
            barcode = "043396471528",
            createdAt = Timestamp(300L, 0)
        ),
        MovieItem(
            id = "m3",
            title = "The Nice Guys",
            releaseYear = 2016L,
            director = "Shane Black",
            genres = listOf("Comedy", "Crime"),
            cast = listOf("Ryan Gosling", "Russell Crowe"),
            physicalFormat = PhysicalFormat.BLU_RAY.label,
            userRating = 4.0,
            barcode = "883929540000",
            createdAt = Timestamp(200L, 0)
        ),
        MovieItem(
            id = "m4",
            title = "Heat",
            releaseYear = 1995L,
            director = "Michael Mann",
            genres = listOf("Crime", "Thriller"),
            cast = listOf("Al Pacino", "Robert De Niro"),
            physicalFormat = PhysicalFormat.STEELBOOK.label,
            userRating = 5.0,
            barcode = "085391163220",
            createdAt = Timestamp(100L, 0)
        ),
        MovieItem(
            id = "m5",
            title = "Unknown Year Indie",
            releaseYear = 0L,
            director = "Jane Doe",
            genres = listOf("Documentary"),
            cast = listOf("Sam Lee"),
            physicalFormat = PhysicalFormat.DVD.label,
            userRating = 3.0,
            createdAt = Timestamp(50L, 0)
        )
    )

    @Test
    fun searchAllScope_matchesTitleDirectorActorGenreAndYear() {
        assertEquals(
            listOf("m1"),
            filterAndSortMovies(sampleMovies, VaultFilterState(searchQuery = "Blade")).map { it.id }
        )
        assertEquals(
            listOf("m1", "m2"),
            filterAndSortMovies(sampleMovies, VaultFilterState(searchQuery = "Villeneuve")).map { it.id }
        )
        assertEquals(
            listOf("m1", "m3"),
            filterAndSortMovies(sampleMovies, VaultFilterState(searchQuery = "Ryan Gosling")).map { it.id }
        )
        assertEquals(
            listOf("m3", "m4"),
            filterAndSortMovies(sampleMovies, VaultFilterState(searchQuery = "Crime")).map { it.id }
        )
        assertEquals(
            listOf("m4"),
            filterAndSortMovies(sampleMovies, VaultFilterState(searchQuery = "1995")).map { it.id }
        )
    }

    @Test
    fun searchAllScope_supportsMultiTokenCrossFieldSearch() {
        val result = filterAndSortMovies(
            sampleMovies,
            VaultFilterState(searchQuery = "Villeneuve 2016")
        )
        assertEquals(listOf("m2"), result.map { it.id })
    }

    @Test
    fun scopedSearch_limitsMatchingToSelectedCriterion() {
        // "2049" is in title of m1, not release year
        assertEquals(
            emptyList<String>(),
            filterAndSortMovies(
                sampleMovies,
                VaultFilterState(searchQuery = "2049", searchScope = SearchFieldScope.YEAR)
            ).map { it.id }
        )
        assertEquals(
            listOf("m1"),
            filterAndSortMovies(
                sampleMovies,
                VaultFilterState(searchQuery = "2049", searchScope = SearchFieldScope.TITLE)
            ).map { it.id }
        )
        assertEquals(
            listOf("m2"),
            filterAndSortMovies(
                sampleMovies,
                VaultFilterState(searchQuery = "Amy Adams", searchScope = SearchFieldScope.ACTOR)
            ).map { it.id }
        )
        assertEquals(
            listOf("m4"),
            filterAndSortMovies(
                sampleMovies,
                VaultFilterState(searchQuery = "Michael Mann", searchScope = SearchFieldScope.DIRECTOR)
            ).map { it.id }
        )
        assertEquals(
            listOf("m1"),
            filterAndSortMovies(
                sampleMovies,
                VaultFilterState(searchQuery = "Neo-Noir", searchScope = SearchFieldScope.GENRE)
            ).map { it.id }
        )
    }

    @Test
    fun advancedFilters_combineDirectorActorGenreAndYearRange() {
        val filtered = filterAndSortMovies(
            sampleMovies,
            VaultFilterState(
                directorFilter = "Villeneuve",
                actorFilter = "Gosling",
                genreFilter = "Sci-Fi",
                yearFromInput = "2010",
                yearToInput = "2020"
            )
        )
        assertEquals(listOf("m1"), filtered.map { it.id })
    }

    @Test
    fun yearFilter_handlesExactRangeOpenBoundsAndExcludesUnknownYear() {
        val exact = filterAndSortMovies(
            sampleMovies,
            VaultFilterState(yearFromInput = "2016", yearToInput = "2016")
        )
        assertEquals(listOf("m2", "m3"), exact.map { it.id })

        val swappedBounds = filterAndSortMovies(
            sampleMovies,
            VaultFilterState(yearFromInput = "2017", yearToInput = "1995")
        )
        assertEquals(listOf("m1", "m2", "m3", "m4"), swappedBounds.map { it.id })

        val pre2000 = filterAndSortMovies(
            sampleMovies,
            VaultFilterState(yearToInput = "1999")
        )
        assertEquals(listOf("m4"), pre2000.map { it.id })
    }

    @Test
    fun titleFilterAndFormatFilter_workTogether() {
        val result = filterAndSortMovies(
            sampleMovies,
            VaultFilterState(
                titleFilter = "Blade",
                selectedFormat = PhysicalFormat.FOUR_K_UHD.label
            )
        )
        assertEquals(listOf("m1"), result.map { it.id })
    }

    @Test
    fun extractCatalogFacets_deduplicatesAndSortsFacets() {
        val facets = extractCatalogFacets(sampleMovies)
        assertEquals(listOf("Denis Villeneuve", "Jane Doe", "Michael Mann", "Shane Black"), facets.directors)
        assertTrue(facets.actors.contains("Ryan Gosling"))
        assertEquals(1, facets.actors.count { it == "Ryan Gosling" })
        assertTrue(facets.genres.contains("Sci-Fi"))
        assertEquals(listOf(2017, 2016, 1995), facets.years)
    }

    @Test
    fun filterState_tracksActiveCountsAndFormattedYearLabels() {
        val empty = VaultFilterState()
        assertFalse(empty.hasAnyActiveFilter)
        assertEquals(0, empty.activeAdvancedFilterCount)
        assertNull(empty.formattedYearFilterLabel())

        val active = VaultFilterState(
            directorFilter = "Villeneuve",
            actorFilter = "Gosling",
            yearFromInput = "2017",
            yearToInput = "2017"
        )
        assertTrue(active.hasAnyActiveFilter)
        assertEquals(3, active.activeAdvancedFilterCount)
        assertEquals("2017", active.formattedYearFilterLabel())

        val range = VaultFilterState(yearFromInput = "2010", yearToInput = "2019")
        assertEquals("2010–2019", range.formattedYearFilterLabel())
    }
}
