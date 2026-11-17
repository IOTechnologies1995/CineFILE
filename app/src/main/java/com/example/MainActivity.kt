package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.auth.authStateFlow
import com.example.data.auth.signOut
import com.example.data.remote.CineFileAiService
import com.example.data.remote.configureAppCheck
import com.example.data.repository.CineFileRepository
import com.example.ui.components.CineFileLogoHeader
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CuratorScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MovieDetailScreen
import com.example.ui.screens.ScanScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.CineFileTheme
import com.example.ui.viewmodel.CineFileViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable

@Serializable
object VaultRoute

@Serializable
object ScanRoute

@Serializable
object HistoryRoute

@Serializable
object CuratorRoute

@Serializable
data class MovieDetailRoute(val movieId: String)

private data class TopLevelDestination(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            var isDarkMode by rememberSaveable { mutableStateOf(true) }
            CineFileTheme(darkTheme = isDarkMode) {
                AppNavigation(
                    isDarkMode = isDarkMode,
                    onToggleTheme = { isDarkMode = !isDarkMode }
                )
            }
        }
    }
}

@Composable
fun AppNavigation(
    isDarkMode: Boolean,
    onToggleTheme: () -> Unit
) {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { })
    } else {
        key(user.uid) {
            CineFileMainShell(
                currentUserId = user.uid,
                isDarkMode = isDarkMode,
                onToggleTheme = onToggleTheme
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CineFileMainShell(
    currentUserId: String,
    isDarkMode: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CineFileViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CineFileViewModel(
                    repository = CineFileRepository(db, Firebase.auth),
                    aiService = CineFileAiService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isDetailScreen = currentDestination?.hasRoute<MovieDetailRoute>() == true

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val moviesState by viewModel.moviesState.collectAsStateWithLifecycle()
    val filteredMovies by viewModel.filteredMovies.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val catalogFacets by viewModel.catalogFacets.collectAsStateWithLifecycle()
    val watchLogsState by viewModel.watchLogsState.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val curatorState by viewModel.curatorState.collectAsStateWithLifecycle()
    val isRefreshingMovie by viewModel.isRefreshingMovie.collectAsStateWithLifecycle()

    val destinations = remember {
        listOf(
            TopLevelDestination(
                route = VaultRoute,
                label = "Vault",
                selectedIcon = Icons.Rounded.VideoLibrary,
                unselectedIcon = Icons.Outlined.VideoLibrary,
                testTag = "nav_vault"
            ),
            TopLevelDestination(
                route = ScanRoute,
                label = "Scan",
                selectedIcon = Icons.Rounded.QrCodeScanner,
                unselectedIcon = Icons.Outlined.QrCodeScanner,
                testTag = "nav_scan"
            ),
            TopLevelDestination(
                route = HistoryRoute,
                label = "History",
                selectedIcon = Icons.Rounded.History,
                unselectedIcon = Icons.Outlined.History,
                testTag = "nav_history"
            ),
            TopLevelDestination(
                route = CuratorRoute,
                label = "Curator",
                selectedIcon = Icons.Rounded.AutoAwesome,
                unselectedIcon = Icons.Outlined.AutoAwesome,
                testTag = "nav_curator"
            )
        )
    }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun isRouteSelected(route: Any): Boolean {
        return when (route) {
            is VaultRoute -> currentDestination?.hasRoute<VaultRoute>() == true
            is ScanRoute -> currentDestination?.hasRoute<ScanRoute>() == true
            is HistoryRoute -> currentDestination?.hasRoute<HistoryRoute>() == true
            is CuratorRoute -> currentDestination?.hasRoute<CuratorRoute>() == true
            else -> false
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isDetailScreen) {
                    TopAppBar(
                        title = { CineFileLogoHeader() },
                        actions = {
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = if (isDarkMode) "Switch to Light Mode" else "Switch to Dark Mode",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            IconButton(
                                onClick = {
                                    signOut(credentialManager = credentialManager, scope = scope)
                                },
                                modifier = Modifier.testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Sign out",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            },
            floatingActionButton = {
                if (currentDestination?.hasRoute<VaultRoute>() == true) {
                    FloatingActionButton(
                        onClick = { navigateTopLevel(ScanRoute) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("vault_fab_scan")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "Scan movie barcode"
                        )
                    }
                }
            },
            bottomBar = {
                if (!useNavRail && !isDetailScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        destinations.forEach { dest ->
                            val selected = isRouteSelected(dest.route)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && !isDetailScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.width(4.dp))
                        destinations.forEach { dest ->
                            val selected = isRouteSelected(dest.route)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = VaultRoute
                    ) {
                        composable<VaultRoute> {
                            VaultScreen(
                                moviesState = moviesState,
                                filteredMovies = filteredMovies,
                                filterState = filterState,
                                catalogFacets = catalogFacets,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSearchScopeSelected = viewModel::updateSearchScope,
                                onFormatSelected = viewModel::updateSelectedFormat,
                                onSortSelected = viewModel::updateSortOrder,
                                onTitleFilterChange = viewModel::updateTitleFilter,
                                onDirectorFilterChange = viewModel::updateDirectorFilter,
                                onActorFilterChange = viewModel::updateActorFilter,
                                onGenreFilterChange = viewModel::updateGenreFilter,
                                onYearRangeChange = viewModel::updateYearRange,
                                onClearAdvancedFilters = viewModel::clearAdvancedFilters,
                                onResetAllFilters = viewModel::resetAllFilters,
                                onMovieClick = { movieId ->
                                    navController.navigate(MovieDetailRoute(movieId))
                                },
                                onQuickRateSave = viewModel::updateMovieRating,
                                onNavigateToScan = { navigateTopLevel(ScanRoute) }
                            )
                        }

                        composable<ScanRoute> {
                            ScanScreen(
                                scanState = scanState,
                                onBarcodeDetected = viewModel::onLiveBarcodeDetected,
                                onLookupBarcode = viewModel::lookupBarcode,
                                onLookupTitle = viewModel::lookupByTitle,
                                onIdentifyCoverBitmap = viewModel::identifyCoverBitmap,
                                onRetryLookup = viewModel::retryLastLookup,
                                onCancelLookup = viewModel::cancelLookup,
                                onClearScan = viewModel::clearScanState,
                                onSaveFilm = { film, format, edition, rating, watched, notes ->
                                    viewModel.saveFilmToVault(
                                        lookup = film,
                                        format = format,
                                        editionNotes = edition,
                                        rating = rating,
                                        watched = watched,
                                        personalNotes = notes,
                                        onSaved = { newId ->
                                            navController.navigate(MovieDetailRoute(newId))
                                        }
                                    )
                                }
                            )
                        }

                        composable<HistoryRoute> {
                            HistoryScreen(
                                watchLogsState = watchLogsState,
                                onAddWatchLog = viewModel::addStandaloneWatchLog,
                                onDeleteWatchLog = viewModel::deleteWatchLog
                            )
                        }

                        composable<CuratorRoute> {
                            CuratorScreen(
                                curatorState = curatorState,
                                moviesState = moviesState,
                                watchLogsState = watchLogsState,
                                onCurate = viewModel::generateCuratorRecommendations,
                                onAddToVault = viewModel::addCuratorPickToVault,
                                onLogWatched = viewModel::logCuratorPickWatched
                            )
                        }

                        composable<MovieDetailRoute> { backStackEntry ->
                            val detailRoute = backStackEntry.toRoute<MovieDetailRoute>()
                            val allMovies = (moviesState as? UiState.Success)?.data.orEmpty()
                            val movie = allMovies.firstOrNull { it.id == detailRoute.movieId }
                            MovieDetailScreen(
                                movie = movie,
                                isRefreshing = isRefreshingMovie,
                                onBack = { navController.popBackStack() },
                                onRatingChange = viewModel::updateMovieRating,
                                onUpdateMovie = viewModel::updateMovie,
                                onLogViewing = viewModel::logMovieViewing,
                                onRefreshStreaming = viewModel::refreshMovieStreaming,
                                onDeleteMovie = { id ->
                                    viewModel.deleteMovie(id) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
