package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.PhysicalFormat
import com.example.ui.viewmodel.VaultCatalogFacets
import com.example.ui.viewmodel.VaultFilterState

private data class YearPreset(
    val label: String,
    val from: String,
    val to: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultFilterSheet(
    filterState: VaultFilterState,
    facets: VaultCatalogFacets,
    matchCount: Int,
    onDismiss: () -> Unit,
    onTitleFilterChange: (String) -> Unit,
    onDirectorFilterChange: (String) -> Unit,
    onActorFilterChange: (String) -> Unit,
    onGenreFilterChange: (String) -> Unit,
    onYearRangeChange: (String, String) -> Unit,
    onFormatSelected: (String) -> Unit,
    onResetFilters: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val decadePresets = remember {
        listOf(
            YearPreset("2020s", "2020", "2029"),
            YearPreset("2010s", "2010", "2019"),
            YearPreset("2000s", "2000", "2009"),
            YearPreset("1990s", "1990", "1999"),
            YearPreset("Pre-1990", "", "1989")
        )
    }
    val formatOptions = remember {
        listOf("All") + PhysicalFormat.entries.map { it.label }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Filter Vault",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "$matchCount ${if (matchCount == 1) "match" else "matches"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                TextButton(
                    onClick = onResetFilters,
                    modifier = Modifier.testTag("filter_sheet_reset_all")
                ) {
                    Text(
                        text = "Reset All",
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )

            // Scrollable Criteria Controls
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Title Filter
                FilterInputSection(
                    label = "Title",
                    value = filterState.titleFilter,
                    placeholder = "Filter by film title...",
                    leadingIcon = Icons.Rounded.Movie,
                    onValueChange = onTitleFilterChange,
                    testTag = "filter_title_input"
                )

                // Director Filter + Catalog Chips
                FilterInputSection(
                    label = "Director",
                    value = filterState.directorFilter,
                    placeholder = "Filter by director name...",
                    leadingIcon = Icons.Rounded.Person,
                    onValueChange = onDirectorFilterChange,
                    suggestions = facets.directors,
                    testTag = "filter_director_input"
                )

                // Main Actors Filter + Catalog Chips
                FilterInputSection(
                    label = "Main Actors",
                    value = filterState.actorFilter,
                    placeholder = "Filter by actor in cast...",
                    leadingIcon = Icons.Rounded.TheaterComedy,
                    onValueChange = onActorFilterChange,
                    suggestions = facets.actors,
                    testTag = "filter_actor_input"
                )

                // Genre Filter + Catalog Chips
                FilterInputSection(
                    label = "Genre",
                    value = filterState.genreFilter,
                    placeholder = "Filter by genre (e.g. Sci-Fi)...",
                    leadingIcon = Icons.Rounded.Category,
                    onValueChange = onGenreFilterChange,
                    suggestions = facets.genres,
                    testTag = "filter_genre_input"
                )

                // Release Year Section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.height(18.dp)
                        )
                        Text(
                            text = "Release Year",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = filterState.yearFromInput,
                            onValueChange = { onYearRangeChange(it, filterState.yearToInput) },
                            label = { Text("From") },
                            placeholder = { Text("1990") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            trailingIcon = {
                                if (filterState.yearFromInput.isNotEmpty()) {
                                    IconButton(onClick = { onYearRangeChange("", filterState.yearToInput) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Clear,
                                            contentDescription = "Clear start year"
                                        )
                                    }
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_year_from_input")
                        )

                        OutlinedTextField(
                            value = filterState.yearToInput,
                            onValueChange = { onYearRangeChange(filterState.yearFromInput, it) },
                            label = { Text("To") },
                            placeholder = { Text("2024") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            trailingIcon = {
                                if (filterState.yearToInput.isNotEmpty()) {
                                    IconButton(onClick = { onYearRangeChange(filterState.yearFromInput, "") }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Clear,
                                            contentDescription = "Clear end year"
                                        )
                                    }
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_year_to_input")
                        )
                    }

                    // Decade & Catalog Year Quick Chips
                    LazyRow(
                        contentPadding = PaddingValues(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(decadePresets) { preset ->
                            val selected = filterState.yearFromInput == preset.from &&
                                filterState.yearToInput == preset.to
                            QuickFacetChip(
                                label = preset.label,
                                selected = selected,
                                onClick = {
                                    if (selected) {
                                        onYearRangeChange("", "")
                                    } else {
                                        onYearRangeChange(preset.from, preset.to)
                                    }
                                }
                            )
                        }
                        items(facets.years) { year ->
                            val yearText = year.toString()
                            val selected = filterState.yearFromInput == yearText &&
                                filterState.yearToInput == yearText
                            QuickFacetChip(
                                label = yearText,
                                selected = selected,
                                onClick = {
                                    if (selected) {
                                        onYearRangeChange("", "")
                                    } else {
                                        onYearRangeChange(yearText, yearText)
                                    }
                                }
                            )
                        }
                    }
                }

                // Physical Format Quick Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Physical Format",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(formatOptions) { format ->
                            val selected = filterState.selectedFormat.equals(format, ignoreCase = true)
                            QuickFacetChip(
                                label = format,
                                selected = selected,
                                onClick = { onFormatSelected(format) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            // Footer Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onResetFilters,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("filter_sheet_clear_button")
                ) {
                    Text("Clear")
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("filter_sheet_apply_button")
                ) {
                    Text(
                        text = "Show $matchCount ${if (matchCount == 1) "Film" else "Films"}",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterInputSection(
    label: String,
    value: String,
    placeholder: String,
    leadingIcon: ImageVector,
    onValueChange: (String) -> Unit,
    testTag: String,
    suggestions: List<String> = emptyList()
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Clear $label filter"
                        )
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
        if (suggestions.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(suggestions) { item ->
                    val selected = value.equals(item, ignoreCase = true)
                    QuickFacetChip(
                        label = item,
                        selected = selected,
                        onClick = {
                            onValueChange(if (selected) "" else item)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickFacetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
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
        )
    )
}
