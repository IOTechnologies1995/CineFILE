package com.example.ui.viewmodel

import com.example.data.model.MovieItem

enum class VaultSortOrder(val label: String) {
    RECENT("Recently Added"),
    HIGHEST_RATED("Highest Rated"),
    TITLE_AZ("Title A-Z"),
    YEAR_NEWEST("Release Year")
}

enum class SearchFieldScope(val label: String, val placeholder: String) {
    ALL("All Fields", "Search title, director, actor, genre, year..."),
    TITLE("Title", "Search by film title..."),
    DIRECTOR("Director", "Search by director..."),
    ACTOR("Actors", "Search by main actor..."),
    GENRE("Genre", "Search by genre..."),
    YEAR("Year", "Search by release year...")
}

data class VaultFilterState(
    val searchQuery: String = "",
    val searchScope: SearchFieldScope = SearchFieldScope.ALL,
    val selectedFormat: String = "All",
    val titleFilter: String = "",
    val directorFilter: String = "",
    val actorFilter: String = "",
    val genreFilter: String = "",
    val yearFromInput: String = "",
    val yearToInput: String = "",
    val sortOrder: VaultSortOrder = VaultSortOrder.RECENT
) {
    val activeAdvancedFilterCount: Int
        get() {
            var count = 0
            if (titleFilter.isNotBlank()) count++
            if (directorFilter.isNotBlank()) count++
            if (actorFilter.isNotBlank()) count++
            if (genreFilter.isNotBlank()) count++
            if (hasActiveYearFilter) count++
            return count
        }

    val hasActiveYearFilter: Boolean
        get() = parsedYearFrom != null || parsedYearTo != null

    val hasAnyActiveFilter: Boolean
        get() = searchQuery.isNotBlank() ||
            !selectedFormat.equals("All", ignoreCase = true) ||
            activeAdvancedFilterCount > 0

    val parsedYearFrom: Int?
        get() = yearFromInput.trim().toIntOrNull()?.takeIf { it >= MIN_VALID_YEAR }

    val parsedYearTo: Int?
        get() = yearToInput.trim().toIntOrNull()?.takeIf { it >= MIN_VALID_YEAR }

    fun formattedYearFilterLabel(): String? {
        val from = parsedYearFrom
        val to = parsedYearTo
        return when {
            from != null && to != null -> {
                val low = minOf(from, to)
                val high = maxOf(from, to)
                if (low == high) "$low" else "$low–$high"
            }
            from != null -> "$from+"
            to != null -> "≤ $to"
            else -> null
        }
    }

    private companion object {
        const val MIN_VALID_YEAR = 1000
    }
}

data class VaultCatalogFacets(
    val directors: List<String> = emptyList(),
    val actors: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val years: List<Int> = emptyList()
)

fun extractCatalogFacets(movies: List<MovieItem>): VaultCatalogFacets {
    val directors = movies
        .map { it.director.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .sortedBy { it.lowercase() }

    val actors = movies
        .flatMap { it.cast }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .sortedBy { it.lowercase() }

    val genres = movies
        .flatMap { it.genres }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
        .sortedBy { it.lowercase() }

    val years = movies
        .map { it.releaseYear.toInt() }
        .filter { it >= 1888 }
        .distinct()
        .sortedDescending()

    return VaultCatalogFacets(
        directors = directors,
        actors = actors,
        genres = genres,
        years = years
    )
}

fun filterAndSortMovies(
    movies: List<MovieItem>,
    filter: VaultFilterState
): List<MovieItem> {
    val query = filter.searchQuery.trim().lowercase()
    val queryTokens = query.split(Regex("\\s+")).filter { it.isNotEmpty() }

    val titleCriterion = filter.titleFilter.trim().lowercase()
    val directorCriterion = filter.directorFilter.trim().lowercase()
    val actorCriterion = filter.actorFilter.trim().lowercase()
    val genreCriterion = filter.genreFilter.trim().lowercase()

    val rawFrom = filter.parsedYearFrom
    val rawTo = filter.parsedYearTo
    val minYear = if (rawFrom != null && rawTo != null) minOf(rawFrom, rawTo) else rawFrom
    val maxYear = if (rawFrom != null && rawTo != null) maxOf(rawFrom, rawTo) else rawTo

    val filtered = movies.filter { movie ->
        val matchesFormat = filter.selectedFormat.equals("All", ignoreCase = true) ||
            movie.physicalFormat.equals(filter.selectedFormat, ignoreCase = true)

        val matchesQuery = matchesSearchQuery(movie, query, queryTokens, filter.searchScope)

        val matchesTitle = titleCriterion.isEmpty() ||
            movie.title.lowercase().contains(titleCriterion)

        val matchesDirector = directorCriterion.isEmpty() ||
            movie.director.lowercase().contains(directorCriterion)

        val matchesActor = actorCriterion.isEmpty() ||
            movie.cast.any { it.lowercase().contains(actorCriterion) }

        val matchesGenre = genreCriterion.isEmpty() ||
            movie.genres.any { it.lowercase().contains(genreCriterion) }

        val matchesYear = if (minYear == null && maxYear == null) {
            true
        } else {
            val year = movie.releaseYear.toInt()
            year > 0 &&
                (minYear == null || year >= minYear) &&
                (maxYear == null || year <= maxYear)
        }

        matchesFormat &&
            matchesQuery &&
            matchesTitle &&
            matchesDirector &&
            matchesActor &&
            matchesGenre &&
            matchesYear
    }

    return when (filter.sortOrder) {
        VaultSortOrder.RECENT -> filtered.sortedByDescending { it.createdAt?.seconds ?: 0L }
        VaultSortOrder.HIGHEST_RATED -> filtered.sortedByDescending { it.userRating }
        VaultSortOrder.TITLE_AZ -> filtered.sortedBy { it.title.lowercase() }
        VaultSortOrder.YEAR_NEWEST -> filtered.sortedByDescending { it.releaseYear }
    }
}

private fun matchesSearchQuery(
    movie: MovieItem,
    query: String,
    tokens: List<String>,
    scope: SearchFieldScope
): Boolean {
    if (query.isEmpty()) return true
    return when (scope) {
        SearchFieldScope.ALL -> {
            matchesAnyField(movie, query) ||
                (tokens.size > 1 && tokens.all { token -> matchesAnyField(movie, token) })
        }
        SearchFieldScope.TITLE -> {
            val lower = movie.title.lowercase()
            lower.contains(query) || (tokens.size > 1 && tokens.all { lower.contains(it) })
        }
        SearchFieldScope.DIRECTOR -> {
            val lower = movie.director.lowercase()
            lower.contains(query) || (tokens.size > 1 && tokens.all { lower.contains(it) })
        }
        SearchFieldScope.ACTOR -> {
            movie.cast.any { actor ->
                val lower = actor.lowercase()
                lower.contains(query) || (tokens.size > 1 && tokens.all { lower.contains(it) })
            }
        }
        SearchFieldScope.GENRE -> {
            movie.genres.any { genre ->
                val lower = genre.lowercase()
                lower.contains(query) || (tokens.size > 1 && tokens.all { lower.contains(it) })
            }
        }
        SearchFieldScope.YEAR -> {
            movie.releaseYear > 0 && movie.releaseYear.toString().contains(query)
        }
    }
}

private fun matchesAnyField(movie: MovieItem, term: String): Boolean {
    return movie.title.lowercase().contains(term) ||
        movie.director.lowercase().contains(term) ||
        movie.cast.any { it.lowercase().contains(term) } ||
        movie.genres.any { it.lowercase().contains(term) } ||
        (movie.releaseYear > 0 && movie.releaseYear.toString().contains(term)) ||
        movie.barcode.lowercase().contains(term)
}
