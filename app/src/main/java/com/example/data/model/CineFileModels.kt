package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PhysicalFormat(val label: String) {
    FOUR_K_UHD("4K UHD"),
    BLU_RAY("Blu-ray"),
    DVD("DVD"),
    STEELBOOK("Steelbook"),
    VHS("VHS"),
    OTHER("Other");

    companion object {
        fun fromLabel(label: String): PhysicalFormat =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: BLU_RAY
    }
}

enum class WatchSource(val label: String) {
    PHYSICAL_DISC("Physical Disc"),
    STREAMING("Streaming"),
    THEATER("Theater"),
    OTHER("Other");

    companion object {
        fun fromLabel(label: String): WatchSource =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: STREAMING
    }
}

@IgnoreExtraProperties
data class MovieItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val barcode: String = "",
    val title: String = "",
    val releaseYear: Long = 0L,
    val director: String = "",
    val runtimeMinutes: Long = 0L,
    val mpaRating: String = "",
    val genres: List<String> = emptyList(),
    val synopsis: String = "",
    val cast: List<String> = emptyList(),
    val physicalFormat: String = PhysicalFormat.BLU_RAY.label,
    val editionNotes: String = "",
    val streamingPlatforms: List<String> = emptyList(),
    val userRating: Double = 0.0,
    val watched: Boolean = false,
    val watchCount: Long = 0L,
    val personalNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class WatchLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val movieId: String = "",
    val title: String = "",
    val releaseYear: Long = 0L,
    val director: String = "",
    val genres: List<String> = emptyList(),
    val userRating: Double = 0.0,
    val source: String = WatchSource.PHYSICAL_DISC.label,
    val notes: String = "",
    @ServerTimestamp val watchedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class FilmMetadataLookup(
    val barcode: String = "",
    val title: String = "",
    val releaseYear: Int = 2024,
    val director: String = "",
    val runtimeMinutes: Int = 0,
    val mpaRating: String = "NR",
    val genres: List<String> = emptyList(),
    val synopsis: String = "",
    val cast: List<String> = emptyList(),
    val detectedFormat: String = PhysicalFormat.BLU_RAY.label,
    val editionNotes: String = "",
    val streamingPlatforms: List<String> = emptyList(),
    val resolvedFromProductName: String = ""
)

data class CuratorRecommendation(
    val title: String,
    val releaseYear: Int,
    val director: String,
    val genres: List<String>,
    val runtimeMinutes: Int,
    val whyItMatches: String,
    val streamingPlatforms: List<String>,
    val physicalEditionTip: String,
    val synopsis: String
)

data class CuratorReport(
    val tasteSummary: String,
    val recommendations: List<CuratorRecommendation>
)
