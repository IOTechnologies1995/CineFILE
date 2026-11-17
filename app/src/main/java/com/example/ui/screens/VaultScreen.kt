package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MovieItem
import com.example.data.model.PhysicalFormat
import com.example.ui.components.InteractiveStarRatingBar
import com.example.ui.components.MovieVaultCard
import com.example.ui.viewmodel.SearchFieldScope
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.VaultCatalogFacets
import com.example.ui.viewmodel.VaultFilterState
import com.example.ui.viewmodel.VaultSortOrder

@Composable
fun VaultScreen(
    moviesState: UiState<List<MovieItem>>,
    filteredMovies: List<MovieItem>,
    filterState: VaultFilterState,
    catalogFacets: VaultCatalogFacets,
    onSearchQueryChange: (String) -> Unit,
    onSearchScopeSelected: (SearchFieldScope) -> Unit,
    onFormatSelected: (String) -> Unit,
    onSortSelected: (VaultSortOrder) -> Unit,
    onTitleFilterChange: (String) -> Unit,
    onDirectorFilterChange: (String) -> Unit,
    onActorFilterChange: (String) -> Unit,
    onGenreFilterChange: (String) -> Unit,
    onYearRangeChange: (String, String) -> Unit,
    onClearAdvancedFilters: () -> Unit,
    onResetAllFilters: () -> Unit,
    onMovieClick: (String) -> Unit,
    onQuickRateSave: (MovieItem, Double) -> Unit,
    onNavigateToScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    var quickRateTarget by remember { mutableStateOf<MovieItem?>(null) }
    var quickRateValue by remember { mutableDoubleStateOf(0.0) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val allMovies = (moviesState as? UiState.Success)?.data.orEmpty()
    val ratedMovies = allMovies.filter { it.userRating > 0.0 }
    val avgRating = if (ratedMovies.isNotEmpty()) {
        ratedMovies.map { it.userRating }.average()
    } else {
        0.0
    }
    val watchedCount = allMovies.count { it.watched }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Vault Stats Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VaultStatPill(
                label = "DISCS",
                value = allMovies.size.toString(),
                highlight = true,
                modifier = Modifier.weight(1f)
            )
            VaultStatPill(
                label = "WATCHED",
                value = watchedCount.toString(),
                highlight = false,
                modifier = Modifier.weight(1f)
            )
            VaultStatPill(
                label = "AVG ★",
                value = if (avgRating > 0.0) String.format("%.1f", avgRating) else "—",
                highlight = false,
                modifier = Modifier.weight(1f)
            )
        }

        // Search + Filter Sheet Trigger + Sort Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = filterState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = filterState.searchScope.placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search vault",
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (filterState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("vault_search_input")
            )

            Spacer(modifier = Modifier.width(8.dp))

            val activeCount = filterState.activeAdvancedFilterCount
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (activeCount > 0) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    1.dp,
                    if (activeCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                IconButton(
                    onClick = { showFilterSheet = true },
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("vault_filter_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (activeCount > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Text(activeCount.toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Advanced filters",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("vault_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort movies",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    VaultSortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = order.label,
                                    color = if (order == filterState.sortOrder) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontWeight = if (order == filterState.sortOrder) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    }
                                )
                            },
                            onClick = {
                                onSortSelected(order)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // Search Field Scope Selector (All Fields / Title / Director / Actors / Genre / Year)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SearchFieldScope.entries) { scope ->
                val selected = filterState.searchScope == scope
                FilterChip(
                    selected = selected,
                    onClick = { onSearchScopeSelected(scope) },
                    label = {
                        Text(
                            text = scope.label,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = MaterialTheme.colorScheme.outline,
                        selectedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("search_scope_${scope.name.lowercase()}")
                )
            }
        }

        // Physical Format Filter Chips
        val formatOptions = remember {
            listOf("All") + PhysicalFormat.entries.map { it.label }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(formatOptions) { format ->
                val selected = filterState.selectedFormat.equals(format, ignoreCase = true)
                FilterChip(
                    selected = selected,
                    onClick = { onFormatSelected(format) },
                    label = {
                        Text(
                            text = format,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = MaterialTheme.colorScheme.outline,
                        selectedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("format_filter_${format.lowercase().replace(" ", "_")}")
                )
            }
        }

        // Active Advanced Filters Summary Bar
        AnimatedVisibility(visible = filterState.hasAnyActiveFilter && allMovies.isNotEmpty()) {
            ActiveFiltersSummaryStrip(
                filterState = filterState,
                filteredCount = filteredMovies.size,
                totalCount = allMovies.size,
                onClearTitle = { onTitleFilterChange("") },
                onClearDirector = { onDirectorFilterChange("") },
                onClearActor = { onActorFilterChange("") },
                onClearGenre = { onGenreFilterChange("") },
                onClearYear = { onYearRangeChange("", "") },
                onResetAll = onResetAllFilters
            )
        }

        when (moviesState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Text(
                            text = moviesState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (allMovies.isEmpty()) {
                    EmptyVaultState(onNavigateToScan = onNavigateToScan)
                } else if (filteredMovies.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No titles match your search or filters",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onResetAllFilters,
                                modifier = Modifier.testTag("reset_all_filters_button")
                            ) {
                                Text("Reset All Filters")
                            }
                        }
                    }
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = when {
                            maxWidth >= 840.dp -> 2
                            else -> 1
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = 96.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredMovies, key = { it.id }) { movie ->
                                MovieVaultCard(
                                    movie = movie,
                                    onClick = { onMovieClick(movie.id) },
                                    onQuickRateClick = {
                                        quickRateTarget = movie
                                        quickRateValue = movie.userRating
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        VaultFilterSheet(
            filterState = filterState,
            facets = catalogFacets,
            matchCount = filteredMovies.size,
            onDismiss = { showFilterSheet = false },
            onTitleFilterChange = onTitleFilterChange,
            onDirectorFilterChange = onDirectorFilterChange,
            onActorFilterChange = onActorFilterChange,
            onGenreFilterChange = onGenreFilterChange,
            onYearRangeChange = onYearRangeChange,
            onFormatSelected = onFormatSelected,
            onResetFilters = onClearAdvancedFilters
        )
    }

    val targetMovie = quickRateTarget
    if (targetMovie != null) {
        AlertDialog(
            onDismissRequest = { quickRateTarget = null },
            title = {
                Text(
                    text = "Rate \"${targetMovie.title}\"",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Tap stars to set full or half-star score",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    InteractiveStarRatingBar(
                        rating = quickRateValue,
                        onRatingChanged = { quickRateValue = it },
                        testTagPrefix = "quick_dialog_star"
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onQuickRateSave(targetMovie, quickRateValue)
                        quickRateTarget = null
                    },
                    modifier = Modifier.testTag("save_quick_rating_button")
                ) {
                    Text("Save Rating")
                }
            },
            dismissButton = {
                TextButton(onClick = { quickRateTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ActiveFiltersSummaryStrip(
    filterState: VaultFilterState,
    filteredCount: Int,
    totalCount: Int,
    onClearTitle: () -> Unit,
    onClearDirector: () -> Unit,
    onClearActor: () -> Unit,
    onClearGenre: () -> Unit,
    onClearYear: () -> Unit,
    onResetAll: () -> Unit
) {
    val activeChips = buildList<Pair<String, () -> Unit>> {
        if (filterState.titleFilter.isNotBlank()) {
            add("Title: ${filterState.titleFilter.trim()}" to onClearTitle)
        }
        if (filterState.directorFilter.isNotBlank()) {
            add("Director: ${filterState.directorFilter.trim()}" to onClearDirector)
        }
        if (filterState.actorFilter.isNotBlank()) {
            add("Actor: ${filterState.actorFilter.trim()}" to onClearActor)
        }
        if (filterState.genreFilter.isNotBlank()) {
            add("Genre: ${filterState.genreFilter.trim()}" to onClearGenre)
        }
        filterState.formattedYearFilterLabel()?.let { yearLabel ->
            add("Year: $yearLabel" to onClearYear)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Showing $filteredCount of $totalCount titles",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onResetAll,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.testTag("clear_all_filters_text_button")
            ) {
                Text(
                    text = "Clear All",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (activeChips.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 2.dp)
            ) {
                items(activeChips, key = { it.first }) { (label, onRemove) ->
                    InputChip(
                        selected = true,
                        onClick = onRemove,
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove $label filter",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = InputChipDefaults.inputChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedTrailingIconColor = MaterialTheme.colorScheme.primary
                        ),
                        border = InputChipDefaults.inputChipBorder(
                            enabled = true,
                            selected = true,
                            selectedBorderColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultStatPill(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (highlight) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun EmptyVaultState(
    onNavigateToScan: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_vault),
            contentDescription = "Empty physical movie shelf illustration",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(20.dp))
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Your CineFile Vault is empty",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Scan a Blu-ray, 4K UHD, or DVD barcode to catalog your physical collection, check streaming platforms, and unlock personalized AI Curator picks.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onNavigateToScan,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .height(50.dp)
                .testTag("empty_vault_scan_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.QrCodeScanner,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Scan Your First Movie", style = MaterialTheme.typography.labelLarge)
        }
    }
}
