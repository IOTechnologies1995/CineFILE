package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.util.Size
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.FilmMetadataLookup
import com.example.data.model.PhysicalFormat
import com.example.ui.components.AppCheckDiagnosticNotice
import com.example.ui.components.FormatBadge
import com.example.ui.components.InteractiveStarRatingBar
import com.example.ui.components.StreamingPlatformChip
import com.example.ui.viewmodel.ScanUiState
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun ScanScreen(
    scanState: ScanUiState,
    onBarcodeDetected: (String) -> Unit,
    onLookupBarcode: (String) -> Unit,
    onLookupTitle: (String, String, String) -> Unit,
    onIdentifyCoverBitmap: (Bitmap, String) -> Unit,
    onRetryLookup: () -> Unit,
    onCancelLookup: () -> Unit,
    onClearScan: () -> Unit,
    onSaveFilm: (FilmMetadataLookup, String, String, Double, Boolean, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraPermissionDenied by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        cameraPermissionDenied = !granted
    }

    var manualBarcode by remember { mutableStateOf("") }
    var manualTitle by remember { mutableStateOf("") }
    var preferredFormat by remember { mutableStateOf(PhysicalFormat.FOUR_K_UHD.label) }
    var torchEnabled by remember { mutableStateOf(false) }
    var isCameraActive by remember { mutableStateOf(true) }
    var lastLiveScanCode by remember { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            decodeScaledBitmap(context, uri)?.let { bmp ->
                val photoScanner = BarcodeScanning.getClient(
                    BarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                        .build()
                )
                val inputImage = runCatching { InputImage.fromFilePath(context, uri) }
                    .getOrElse { InputImage.fromBitmap(bmp, 0) }
                photoScanner.process(inputImage)
                    .addOnSuccessListener { barcodes ->
                        val foundCode = extractBarcodeValue(barcodes).orEmpty()
                        if (foundCode.isNotEmpty()) {
                            manualBarcode = foundCode
                        }
                        photoScanner.close()
                        onIdentifyCoverBitmap(bmp, foundCode)
                    }
                    .addOnFailureListener {
                        photoScanner.close()
                        onIdentifyCoverBitmap(bmp, "")
                    }
            }
        }
    }

    val isLookingUp = scanState is ScanUiState.LookingUp

    LaunchedEffect(scanState) {
        if (scanState !is ScanUiState.Idle) {
            scrollState.animateScrollTo(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Live Camera Barcode Scanner Card
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "OPTICAL BARCODE SCANNER",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Point at a Blu-ray, 4K UHD, or DVD UPC",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (hasCameraPermission) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                IconButton(
                                    onClick = { torchEnabled = !torchEnabled },
                                    modifier = Modifier.testTag("torch_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = if (torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                                        contentDescription = "Toggle flashlight",
                                        tint = if (torchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                IconButton(
                                    onClick = { isCameraActive = !isCameraActive },
                                    modifier = Modifier.testTag("camera_pause_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = if (isCameraActive) "Pause camera" else "Resume camera",
                                        tint = if (isCameraActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(Color(0xFF08090B)),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasCameraPermission && isCameraActive) {
                        CameraBarcodePreview(
                            torchEnabled = torchEnabled,
                            onBarcodeScanned = { code ->
                                lastLiveScanCode = code
                                manualBarcode = code
                                onBarcodeDetected(code)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        CyanReticleOverlay(modifier = Modifier.fillMaxSize())
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xAA08090B),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                        ) {
                            Text(
                                text = if (lastLiveScanCode.isNotEmpty()) {
                                    "Detected: $lastLiveScanCode • Tap preview to focus"
                                } else {
                                    "Hold barcode inside frame • Tap preview to focus"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    } else if (hasCameraPermission) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Scanner Paused",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = { isCameraActive = true }) {
                                Text("Resume Live Scanner")
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (cameraPermissionDenied) {
                                    "Camera permission denied. Use manual UPC/Title lookup or disc cover photo below."
                                } else {
                                    "Enable camera access to scan physical disc barcodes live."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFA0A8B4)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                modifier = Modifier.testTag("enable_camera_button")
                            ) {
                                Text("Enable Camera Scanner")
                            }
                        }
                    }
                }
            }
        }

        // Lookup Result / Active State
        when (scanState) {
            is ScanUiState.LookingUp -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = scanState.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onCancelLookup,
                            modifier = Modifier.testTag("cancel_lookup_button")
                        ) {
                            Text("Cancel", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            is ScanUiState.UncertainBarcode -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "BARCODE LOCKED: ${scanState.barcode}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = scanState.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = manualTitle,
                            onValueChange = { manualTitle = it },
                            label = { Text("Attach Film Title to This Barcode") },
                            placeholder = { Text("e.g., Interstellar") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    onLookupTitle(manualTitle, preferredFormat, scanState.barcode)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("uncertain_barcode_title_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    onLookupTitle(manualTitle, preferredFormat, scanState.barcode)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("attach_title_to_barcode_button")
                            ) {
                                Text("Fetch Film & Save")
                            }
                            OutlinedButton(onClick = onClearScan) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            is ScanUiState.Error -> {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = scanState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = onRetryLookup,
                                modifier = Modifier.testTag("retry_lookup_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Retry lookup",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Retry", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        AppCheckDiagnosticNotice(errorMessage = scanState.message)
                        TextButton(
                            onClick = onClearScan,
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("clear_error_button")
                        ) {
                            Text(
                                text = "Dismiss",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            is ScanUiState.MatchFound -> {
                ScannedFilmPreviewCard(
                    film = scanState.result.film,
                    onSave = { format, editionNotes, rating, watched, personalNotes ->
                        onSaveFilm(
                            scanState.result.film,
                            format,
                            editionNotes,
                            rating,
                            watched,
                            personalNotes
                        )
                    },
                    onDiscard = onClearScan
                )
            }

            ScanUiState.Idle -> Unit
        }

        // Manual Barcode, Title Lookup & Cover Photo Card
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "MANUAL UPC / TITLE / COVER LOOKUP",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )

                // UPC Entry
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualBarcode,
                        onValueChange = { manualBarcode = it },
                        label = { Text("UPC / EAN Barcode") },
                        placeholder = { Text("e.g., 012569828346") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onLookupBarcode(manualBarcode)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_barcode_input")
                    )
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onLookupBarcode(manualBarcode)
                        },
                        enabled = !isLookingUp,
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("lookup_barcode_button")
                    ) {
                        Text("Decode")
                    }
                }

                // Title Lookup
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualTitle,
                        onValueChange = { manualTitle = it },
                        label = { Text("Search Film by Title") },
                        placeholder = { Text("e.g., Dune: Part Two") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                onLookupTitle(manualTitle, preferredFormat, manualBarcode)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_title_input")
                    )
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onLookupTitle(manualTitle, preferredFormat, manualBarcode)
                        },
                        enabled = !isLookingUp,
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("lookup_title_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search title"
                        )
                    }
                }

                // Default Physical Format Picker
                Text(
                    text = "Physical Copy Format",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FormatChipSelector(
                    selectedFormat = preferredFormat,
                    onSelect = { preferredFormat = it }
                )

                // Zero-permission Photo Picker for Disc Cover Identification
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isLookingUp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pick_cover_photo_button"),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ImageSearch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Identify from Disc Cover Photo",
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(80.dp))
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScannedFilmPreviewCard(
    film: FilmMetadataLookup,
    onSave: (String, String, Double, Boolean, String) -> Unit,
    onDiscard: () -> Unit
) {
    var selectedFormat by remember(film) { mutableStateOf(film.detectedFormat) }
    var editionNotes by remember(film) { mutableStateOf(film.editionNotes) }
    var initialRating by remember(film) { mutableDoubleStateOf(0.0) }
    var watched by remember(film) { mutableStateOf(false) }
    var personalNotes by remember(film) { mutableStateOf("") }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scanned_film_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "IDENTIFIED FILM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = film.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val meta = buildList {
                        if (film.releaseYear > 0) add(film.releaseYear.toString())
                        if (film.director.isNotBlank()) add(film.director)
                        if (film.runtimeMinutes > 0) add("${film.runtimeMinutes} min")
                        if (film.mpaRating.isNotBlank()) add(film.mpaRating)
                    }.joinToString(" • ")
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FormatBadge(format = selectedFormat)
            }

            if (film.barcode.isNotBlank()) {
                Text(
                    text = "UPC/EAN: ${film.barcode}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (film.synopsis.isNotBlank()) {
                Text(
                    text = film.synopsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (film.streamingPlatforms.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "STREAMING & DIGITAL AVAILABILITY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        film.streamingPlatforms.forEach { platform ->
                            StreamingPlatformChip(platform = platform)
                        }
                    }
                }
            }

            Text(
                text = "Disc Format",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FormatChipSelector(
                selectedFormat = selectedFormat,
                onSelect = { selectedFormat = it }
            )

            OutlinedTextField(
                value = editionNotes,
                onValueChange = { editionNotes = it },
                label = { Text("Edition / Release Notes") },
                placeholder = { Text("e.g., Criterion Collection, Steelbook") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column {
                Text(
                    text = "Your Rating",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                InteractiveStarRatingBar(
                    rating = initialRating,
                    onRatingChanged = { initialRating = it },
                    testTagPrefix = "scan_preview_star"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Log to Viewing History (Watched)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = watched,
                    onCheckedChange = { watched = it },
                    modifier = Modifier.testTag("scan_watched_switch")
                )
            }

            OutlinedTextField(
                value = personalNotes,
                onValueChange = { personalNotes = it },
                label = { Text("Personal Notes (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDiscard,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Discard")
                }
                Button(
                    onClick = {
                        onSave(selectedFormat, editionNotes, initialRating, watched, personalNotes)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_scanned_movie_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save to Vault", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormatChipSelector(
    selectedFormat: String,
    onSelect: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PhysicalFormat.entries.forEach { fmt ->
            val selected = fmt.label.equals(selectedFormat, ignoreCase = true)
            FilterChip(
                selected = selected,
                onClick = { onSelect(fmt.label) },
                label = { Text(fmt.label, style = MaterialTheme.typography.labelMedium) },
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
    }
}

@SuppressLint("ClickableViewAccessibility")
@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraBarcodePreview(
    torchEnabled: Boolean,
    onBarcodeScanned: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val isDisposed = remember { AtomicBoolean(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraBindError by remember { mutableStateOf<String?>(null) }

    val scanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(torchEnabled, boundCamera) {
        boundCamera?.cameraControl?.enableTorch(torchEnabled)
        onDispose {}
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            runCatching { boundCameraProvider?.unbindAll() }
            runCatching { scanner.close() }
            runCatching { cameraExecutor.shutdown() }
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    if (isDisposed.get()) return@addListener
                    try {
                        val cameraProvider = cameraProviderFuture.get()
                        boundCameraProvider = cameraProvider

                        val selector = when {
                            cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                                CameraSelector.DEFAULT_BACK_CAMERA
                            cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            else -> throw IllegalStateException("No camera hardware detected.")
                        }

                        val previewResolution = ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(1280, 720),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                )
                            )
                            .build()

                        val preview = Preview.Builder()
                            .setResolutionSelector(previewResolution)
                            .build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                        val analysisResolution = ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(1280, 720),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                )
                            )
                            .build()

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setResolutionSelector(analysisResolution)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                            .build()

                        imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                            if (isDisposed.get()) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            val mediaImage = imageProxy.image
                            if (mediaImage != null) {
                                val inputImage = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees
                                )
                                scanner.process(inputImage)
                                    .addOnSuccessListener(mainExecutor) { barcodes ->
                                        if (!isDisposed.get()) {
                                            val value = extractBarcodeValue(barcodes)
                                            if (!value.isNullOrBlank()) {
                                                onBarcodeScanned(value)
                                            }
                                        }
                                    }
                                    .addOnFailureListener { e ->
                                        Log.w("CameraBarcodePreview", "Frame scan failed", e)
                                    }
                                    .addOnCompleteListener {
                                        imageProxy.close()
                                    }
                            } else {
                                imageProxy.close()
                            }
                        }

                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imageAnalysis
                        )
                        boundCamera = camera
                        cameraBindError = null
                        camera.cameraControl.enableTorch(torchEnabled)

                        // Trigger initial center auto-focus and enable tap-to-focus
                        previewView.post {
                            if (!isDisposed.get() && previewView.width > 0 && previewView.height > 0) {
                                val point = previewView.meteringPointFactory.createPoint(
                                    previewView.width / 2f,
                                    previewView.height / 2f
                                )
                                val focusAction = FocusMeteringAction.Builder(
                                    point,
                                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                                camera.cameraControl.startFocusAndMetering(focusAction)
                            }
                        }

                        previewView.setOnTouchListener { _, event ->
                            if (event.action == MotionEvent.ACTION_UP) {
                                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                                val focusAction = FocusMeteringAction.Builder(
                                    point,
                                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                                camera.cameraControl.startFocusAndMetering(focusAction)
                                true
                            } else {
                                true
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("CameraBarcodePreview", "CameraX bind failed", e)
                        cameraBindError = e.localizedMessage ?: "Unable to start camera preview."
                    }
                }, mainExecutor)
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        val err = cameraBindError
        if (err != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xDD08090B))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Camera unavailable: $err\nUse manual UPC, Title search, or Disc Cover photo below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD0D7DE)
                )
            }
        }
    }
}

private fun extractBarcodeValue(barcodes: List<Barcode>): String? {
    val prioritized = barcodes.firstOrNull {
        it.format == Barcode.FORMAT_UPC_A ||
            it.format == Barcode.FORMAT_UPC_E ||
            it.format == Barcode.FORMAT_EAN_13 ||
            it.format == Barcode.FORMAT_EAN_8
    }
    val ordered = if (prioritized != null) listOf(prioritized) + barcodes else barcodes
    return ordered.firstNotNullOfOrNull { barcode ->
        barcode.rawValue?.trim()?.takeIf { it.isNotEmpty() }
            ?: barcode.displayValue?.trim()?.takeIf { it.isNotEmpty() }
    }
}

@Composable
private fun CyanReticleOverlay(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "scanline")
    val lineProgress by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanline_y"
    )
    val cyanColor = MaterialTheme.colorScheme.primary

    Canvas(modifier = modifier) {
        val boxW = size.width * 0.72f
        val boxH = size.height * 0.56f
        val left = (size.width - boxW) / 2f
        val top = (size.height - boxH) / 2f
        val right = left + boxW
        val bottom = top + boxH
        val cornerLen = 28.dp.toPx()
        val stroke = 3.dp.toPx()

        // Top-left bracket
        drawLine(cyanColor, Offset(left, top), Offset(left + cornerLen, top), stroke, StrokeCap.Round)
        drawLine(cyanColor, Offset(left, top), Offset(left, top + cornerLen), stroke, StrokeCap.Round)
        // Top-right bracket
        drawLine(cyanColor, Offset(right, top), Offset(right - cornerLen, top), stroke, StrokeCap.Round)
        drawLine(cyanColor, Offset(right, top), Offset(right, top + cornerLen), stroke, StrokeCap.Round)
        // Bottom-left bracket
        drawLine(cyanColor, Offset(left, bottom), Offset(left + cornerLen, bottom), stroke, StrokeCap.Round)
        drawLine(cyanColor, Offset(left, bottom), Offset(left, bottom - cornerLen), stroke, StrokeCap.Round)
        // Bottom-right bracket
        drawLine(cyanColor, Offset(right, bottom), Offset(right - cornerLen, bottom), stroke, StrokeCap.Round)
        drawLine(cyanColor, Offset(right, bottom), Offset(right, bottom - cornerLen), stroke, StrokeCap.Round)

        // Animated cyan laser scanline
        val scanY = top + (bottom - top) * lineProgress
        drawLine(
            color = cyanColor.copy(alpha = 0.85f),
            start = Offset(left + 12f, scanY),
            end = Offset(right - 12f, scanY),
            strokeWidth = 2.dp.toPx()
        )
    }
}

private fun decodeScaledBitmap(context: android.content.Context, uri: Uri): Bitmap? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val original = BitmapFactory.decodeStream(stream) ?: return null
            val maxDim = 1280
            if (original.width <= maxDim && original.height <= maxDim) {
                original
            } else {
                val scale = minOf(
                    maxDim.toFloat() / original.width,
                    maxDim.toFloat() / original.height
                )
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * scale).toInt().coerceAtLeast(1),
                    (original.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }
        }
    } catch (e: Exception) {
        Log.e("ScanScreen", "Failed to decode selected cover image", e)
        null
    }
}
