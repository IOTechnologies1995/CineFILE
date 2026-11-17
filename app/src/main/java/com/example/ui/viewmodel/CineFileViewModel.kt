package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CuratorRecommendation
import com.example.data.model.CuratorReport
import com.example.data.model.FilmMetadataLookup
import com.example.data.model.MovieItem
import com.example.data.model.PhysicalFormat
import com.example.data.model.WatchLogEntry
import com.example.data.model.WatchSource
import com.example.data.remote.BarcodeLookupResult
import com.example.data.remote.CineFileAiService
import com.example.data.repository.CineFileRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class LookingUp(val label: String) : ScanUiState
    data class MatchFound(val result: BarcodeLookupResult) : ScanUiState
    data class UncertainBarcode(val barcode: String, val note: String) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface CuratorUiState {
    data object Idle : CuratorUiState
    data object Loading : CuratorUiState
    data class Success(val report: CuratorReport) : CuratorUiState
    data class Error(val message: String) : CuratorUiState
}

class CineFileViewModel(
    private val repository: CineFileRepository,
    private val aiService: CineFileAiService,
    private val currentUserId: String
) : ViewModel() {

    val moviesState: StateFlow<UiState<List<MovieItem>>> =
        repository.observeMovies(currentUserId)
            .map<List<MovieItem>, UiState<List<MovieItem>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing movies", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load movie vault"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val watchLogsState: StateFlow<UiState<List<WatchLogEntry>>> =
        repository.observeWatchLogs(currentUserId)
            .map<List<WatchLogEntry>, UiState<List<WatchLogEntry>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing watch logs", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load viewing history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _filterState = MutableStateFlow(VaultFilterState())
    val filterState: StateFlow<VaultFilterState> = _filterState.asStateFlow()

    val catalogFacets: StateFlow<VaultCatalogFacets> = moviesState
        .map { state ->
            val list = (state as? UiState.Success)?.data.orEmpty()
            extractCatalogFacets(list)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = VaultCatalogFacets()
        )

    val filteredMovies: StateFlow<List<MovieItem>> = combine(
        moviesState,
        _filterState
    ) { state, filter ->
        val list = (state as? UiState.Success)?.data.orEmpty()
        filterAndSortMovies(list, filter)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _curatorState = MutableStateFlow<CuratorUiState>(CuratorUiState.Idle)
    val curatorState: StateFlow<CuratorUiState> = _curatorState.asStateFlow()

    private val _isRefreshingMovie = MutableStateFlow(false)
    val isRefreshingMovie: StateFlow<Boolean> = _isRefreshingMovie.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var lastDetectedBarcode: String = ""
    private var lastBarcodeTimestamp: Long = 0L
    private var lookupJob: Job? = null
    private var lastLookupAction: (() -> Unit)? = null

    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(searchQuery = query)
    }

    fun updateSearchScope(scope: SearchFieldScope) {
        _filterState.value = _filterState.value.copy(searchScope = scope)
    }

    fun updateSelectedFormat(format: String) {
        _filterState.value = _filterState.value.copy(selectedFormat = format)
    }

    fun updateSortOrder(order: VaultSortOrder) {
        _filterState.value = _filterState.value.copy(sortOrder = order)
    }

    fun updateTitleFilter(title: String) {
        _filterState.value = _filterState.value.copy(titleFilter = title)
    }

    fun updateDirectorFilter(director: String) {
        _filterState.value = _filterState.value.copy(directorFilter = director)
    }

    fun updateActorFilter(actor: String) {
        _filterState.value = _filterState.value.copy(actorFilter = actor)
    }

    fun updateGenreFilter(genre: String) {
        _filterState.value = _filterState.value.copy(genreFilter = genre)
    }

    fun updateYearRange(yearFromInput: String, yearToInput: String) {
        val cleanFrom = yearFromInput.filter { it.isDigit() }.take(4)
        val cleanTo = yearToInput.filter { it.isDigit() }.take(4)
        _filterState.value = _filterState.value.copy(
            yearFromInput = cleanFrom,
            yearToInput = cleanTo
        )
    }

    fun clearAdvancedFilters() {
        _filterState.value = _filterState.value.copy(
            titleFilter = "",
            directorFilter = "",
            actorFilter = "",
            genreFilter = "",
            yearFromInput = "",
            yearToInput = ""
        )
    }

    fun resetAllFilters() {
        _filterState.value = VaultFilterState(sortOrder = _filterState.value.sortOrder)
    }

    fun onLiveBarcodeDetected(rawCode: String) {
        val code = rawCode.trim()
        if (code.isEmpty()) return
        if (_scanState.value !is ScanUiState.Idle) return
        val now = System.currentTimeMillis()
        if (code == lastDetectedBarcode && now - lastBarcodeTimestamp < 4000L) return
        lastDetectedBarcode = code
        lastBarcodeTimestamp = now
        lookupBarcode(code)
    }

    fun lookupBarcode(barcode: String) {
        val clean = barcode.trim()
        if (clean.isEmpty()) {
            _snackbarEvents.tryEmit("Enter or scan a valid UPC/EAN barcode.")
            return
        }
        lastLookupAction = { lookupBarcode(clean) }
        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            _scanState.value = ScanUiState.LookingUp("Decoding barcode $clean...")
            val result = aiService.lookupBarcode(clean)
            result.fold(
                onSuccess = { lookup ->
                    if (lookup.confidentMatch) {
                        _scanState.value = ScanUiState.MatchFound(lookup)
                    } else {
                        _scanState.value = ScanUiState.UncertainBarcode(
                            barcode = clean,
                            note = lookup.matchNote.ifBlank {
                                "Barcode $clean captured. Enter the film title below to fetch details & streaming platforms."
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _scanState.value = ScanUiState.Error(
                        err.localizedMessage ?: "Failed to decode barcode."
                    )
                }
            )
        }
    }

    fun lookupByTitle(title: String, preferredFormat: String, attachBarcode: String = "") {
        val clean = title.trim()
        if (clean.isEmpty()) {
            _snackbarEvents.tryEmit("Enter a film title first.")
            return
        }
        lastLookupAction = { lookupByTitle(clean, preferredFormat, attachBarcode) }
        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            _scanState.value = ScanUiState.LookingUp("Fetching film & streaming info for \"$clean\"...")
            val result = aiService.lookupByTitle(clean, preferredFormat)
            result.fold(
                onSuccess = { lookup ->
                    val merged = if (attachBarcode.isNotBlank()) {
                        lookup.copy(film = lookup.film.copy(barcode = attachBarcode))
                    } else {
                        lookup
                    }
                    if (merged.confidentMatch) {
                        _scanState.value = ScanUiState.MatchFound(merged)
                    } else {
                        _scanState.value = ScanUiState.Error(
                            merged.matchNote.ifBlank { "Could not find a matching film for \"$clean\"." }
                        )
                    }
                },
                onFailure = { err ->
                    _scanState.value = ScanUiState.Error(
                        err.localizedMessage ?: "Film lookup failed."
                    )
                }
            )
        }
    }

    fun identifyCoverBitmap(bitmap: Bitmap, detectedBarcode: String = "") {
        lastLookupAction = { identifyCoverBitmap(bitmap, detectedBarcode) }
        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            _scanState.value = ScanUiState.LookingUp("Analyzing disc cover art...")
            val result = aiService.identifyFromCoverImage(bitmap, detectedBarcode)
            result.fold(
                onSuccess = { lookup ->
                    if (lookup.confidentMatch) {
                        _scanState.value = ScanUiState.MatchFound(lookup)
                    } else {
                        _scanState.value = ScanUiState.Error(
                            lookup.matchNote.ifBlank { "Could not identify the film from that cover image." }
                        )
                    }
                },
                onFailure = { err ->
                    _scanState.value = ScanUiState.Error(
                        err.localizedMessage ?: "Cover recognition failed."
                    )
                }
            )
        }
    }

    fun retryLastLookup() {
        val action = lastLookupAction
        if (action != null) {
            action.invoke()
        } else {
            clearScanState()
        }
    }

    fun cancelLookup() {
        lookupJob?.cancel()
        lookupJob = null
        _scanState.value = ScanUiState.Idle
    }

    fun clearScanState() {
        lookupJob?.cancel()
        lookupJob = null
        lastLookupAction = null
        _scanState.value = ScanUiState.Idle
        lastDetectedBarcode = ""
    }

    fun saveFilmToVault(
        lookup: FilmMetadataLookup,
        format: String,
        editionNotes: String,
        rating: Double,
        watched: Boolean,
        personalNotes: String,
        onSaved: (String) -> Unit
    ) {
        viewModelScope.launch {
            val item = MovieItem(
                barcode = lookup.barcode,
                title = lookup.title,
                releaseYear = lookup.releaseYear.toLong(),
                director = lookup.director,
                runtimeMinutes = lookup.runtimeMinutes.toLong(),
                mpaRating = lookup.mpaRating,
                genres = lookup.genres,
                synopsis = lookup.synopsis,
                cast = lookup.cast,
                physicalFormat = PhysicalFormat.fromLabel(format).label,
                editionNotes = editionNotes,
                streamingPlatforms = lookup.streamingPlatforms,
                userRating = rating.coerceIn(0.0, 5.0),
                watched = watched,
                watchCount = if (watched) 1L else 0L,
                personalNotes = personalNotes
            )
            repository.addMovie(item).fold(
                onSuccess = { newId ->
                    _scanState.value = ScanUiState.Idle
                    _snackbarEvents.tryEmit("\"${lookup.title}\" added to your CineFile Vault")
                    onSaved(newId)
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to save film")
                }
            )
        }
    }

    fun updateMovieRating(movie: MovieItem, newRating: Double) {
        viewModelScope.launch {
            repository.updateMovie(movie.copy(userRating = newRating.coerceIn(0.0, 5.0))).fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Rated \"${movie.title}\" ${formatRatingText(newRating)}")
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to update rating")
                }
            )
        }
    }

    fun updateMovie(movie: MovieItem) {
        viewModelScope.launch {
            repository.updateMovie(movie).fold(
                onSuccess = { _snackbarEvents.tryEmit("Updated \"${movie.title}\"") },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to save changes")
                }
            )
        }
    }

    fun logMovieViewing(movie: MovieItem, rating: Double, notes: String) {
        viewModelScope.launch {
            repository.logMovieViewing(movie, rating, notes).fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Logged viewing of \"${movie.title}\"")
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to log viewing")
                }
            )
        }
    }

    fun refreshMovieStreaming(movie: MovieItem) {
        viewModelScope.launch {
            _isRefreshingMovie.value = true
            try {
                val query = if (movie.releaseYear > 0) "${movie.title} (${movie.releaseYear})" else movie.title
                aiService.lookupByTitle(query, movie.physicalFormat).fold(
                    onSuccess = { result ->
                        val film = result.film
                        val updated = movie.copy(
                            director = film.director.ifBlank { movie.director },
                            runtimeMinutes = if (film.runtimeMinutes > 0) film.runtimeMinutes.toLong() else movie.runtimeMinutes,
                            mpaRating = film.mpaRating.ifBlank { movie.mpaRating },
                            genres = film.genres.ifEmpty { movie.genres },
                            synopsis = film.synopsis.ifBlank { movie.synopsis },
                            cast = film.cast.ifEmpty { movie.cast },
                            streamingPlatforms = film.streamingPlatforms.ifEmpty { movie.streamingPlatforms }
                        )
                        repository.updateMovie(updated).fold(
                            onSuccess = { _snackbarEvents.tryEmit("Refreshed film & streaming info") },
                            onFailure = { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Update failed") }
                        )
                    },
                    onFailure = { err ->
                        _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not refresh film info")
                    }
                )
            } finally {
                _isRefreshingMovie.value = false
            }
        }
    }

    fun deleteMovie(movieId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteMovie(movieId).fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Removed from Vault")
                    onDeleted()
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Delete failed")
                }
            )
        }
    }

    fun addStandaloneWatchLog(
        title: String,
        releaseYear: Int,
        director: String,
        genres: List<String>,
        rating: Double,
        source: String,
        notes: String
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            _snackbarEvents.tryEmit("Film title is required.")
            return
        }
        viewModelScope.launch {
            val entry = WatchLogEntry(
                movieId = "",
                title = cleanTitle,
                releaseYear = releaseYear.toLong(),
                director = director.trim(),
                genres = genres,
                userRating = rating.coerceIn(0.0, 5.0),
                source = WatchSource.fromLabel(source).label,
                notes = notes.trim()
            )
            repository.addWatchLog(entry).fold(
                onSuccess = { _snackbarEvents.tryEmit("Added \"$cleanTitle\" to Viewing History") },
                onFailure = { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to add watch log") }
            )
        }
    }

    fun deleteWatchLog(logId: String) {
        viewModelScope.launch {
            repository.deleteWatchLog(logId).fold(
                onSuccess = { _snackbarEvents.tryEmit("Removed viewing log") },
                onFailure = { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Delete failed") }
            )
        }
    }

    fun generateCuratorRecommendations(moodPrompt: String) {
        viewModelScope.launch {
            _curatorState.value = CuratorUiState.Loading
            val catalog = (moviesState.value as? UiState.Success)?.data.orEmpty()
            val logs = (watchLogsState.value as? UiState.Success)?.data.orEmpty()
            aiService.curateForUser(catalog, logs, moodPrompt).fold(
                onSuccess = { report ->
                    _curatorState.value = CuratorUiState.Success(report)
                },
                onFailure = { err ->
                    _curatorState.value = CuratorUiState.Error(
                        err.localizedMessage ?: "Curator could not generate recommendations."
                    )
                }
            )
        }
    }

    fun addCuratorPickToVault(rec: CuratorRecommendation, format: String, rating: Double) {
        viewModelScope.launch {
            val item = MovieItem(
                barcode = "",
                title = rec.title,
                releaseYear = rec.releaseYear.toLong(),
                director = rec.director,
                runtimeMinutes = rec.runtimeMinutes.toLong(),
                mpaRating = "NR",
                genres = rec.genres,
                synopsis = rec.synopsis,
                cast = emptyList(),
                physicalFormat = PhysicalFormat.fromLabel(format).label,
                editionNotes = rec.physicalEditionTip,
                streamingPlatforms = rec.streamingPlatforms,
                userRating = rating.coerceIn(0.0, 5.0),
                watched = rating > 0.0,
                watchCount = if (rating > 0.0) 1L else 0L,
                personalNotes = "Curator Pick: ${rec.whyItMatches}"
            )
            repository.addMovie(item).fold(
                onSuccess = { _snackbarEvents.tryEmit("Saved \"${rec.title}\" to Vault") },
                onFailure = { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Save failed") }
            )
        }
    }

    fun logCuratorPickWatched(rec: CuratorRecommendation, rating: Double, source: String) {
        addStandaloneWatchLog(
            title = rec.title,
            releaseYear = rec.releaseYear,
            director = rec.director,
            genres = rec.genres,
            rating = rating,
            source = source,
            notes = "CineFile Curator recommendation"
        )
    }

    private fun formatRatingText(rating: Double): String {
        return if (rating == 0.0) "Unrated" else String.format("%.1f ★", rating)
    }

    private companion object {
        const val TAG = "CineFileVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
