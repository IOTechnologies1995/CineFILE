package com.example.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.CuratorRecommendation
import com.example.data.model.CuratorReport
import com.example.data.model.FilmMetadataLookup
import com.example.data.model.MovieItem
import com.example.data.model.PhysicalFormat
import com.example.data.model.WatchLogEntry
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "CineFileAiService"

data class BarcodeLookupResult(
    val confidentMatch: Boolean,
    val matchNote: String,
    val film: FilmMetadataLookup
)

class CineFileAiService {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .callTimeout(3000, TimeUnit.MILLISECONDS)
        .build()

    private val filmSchema = Schema.obj(
        properties = mapOf(
            "confidentMatch" to Schema.boolean(description = "True if the film title and metadata are confidently identified."),
            "matchNote" to Schema.string(description = "Short explanation or note if uncertain."),
            "title" to Schema.string(description = "Official film title."),
            "releaseYear" to Schema.integer(description = "Theatrical release year."),
            "director" to Schema.string(description = "Primary director name(s)."),
            "runtimeMinutes" to Schema.integer(description = "Runtime in minutes."),
            "mpaRating" to Schema.string(description = "MPA rating like G, PG, PG-13, R, NR."),
            "genres" to Schema.array(items = Schema.string(), description = "Up to 4 film genres."),
            "synopsis" to Schema.string(description = "Concise 2-sentence plot synopsis."),
            "cast" to Schema.array(items = Schema.string(), description = "Up to 5 principal cast members."),
            "detectedFormat" to Schema.enumeration(
                values = listOf("4K UHD", "Blu-ray", "DVD", "Steelbook", "VHS", "Other"),
                description = "Detected physical disc format."
            ),
            "editionNotes" to Schema.string(description = "Edition or release notes such as Criterion Collection or Standard Edition."),
            "streamingPlatforms" to Schema.array(
                items = Schema.string(),
                description = "Major streaming, subscription, or digital rental platforms where this film is commonly available (e.g., Max, Netflix, Prime Video, Apple TV+, Criterion Channel, Disney+, Hulu, Peacock, Paramount+, Tubi)."
            )
        ),
        optionalProperties = listOf("matchNote", "editionNotes")
    )

    private val curatorSchema = Schema.obj(
        properties = mapOf(
            "tasteSummary" to Schema.string(
                description = "A concise 2-sentence editorial analysis of the user's cinema taste based on their viewing history and ratings."
            ),
            "recommendations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Recommended movie title."),
                        "releaseYear" to Schema.integer(description = "Release year."),
                        "director" to Schema.string(description = "Director name."),
                        "genres" to Schema.array(items = Schema.string(), description = "Up to 3 genres."),
                        "runtimeMinutes" to Schema.integer(description = "Runtime in minutes."),
                        "whyItMatches" to Schema.string(description = "Specific reason this matches their personal viewing history and ratings."),
                        "streamingPlatforms" to Schema.array(items = Schema.string(), description = "Where it can be streamed or rented."),
                        "physicalEditionTip" to Schema.string(description = "Best physical edition to look for (e.g., 4K UHD Steelbook, Criterion Blu-ray)."),
                        "synopsis" to Schema.string(description = "Short compelling 2-sentence synopsis.")
                    )
                ),
                description = "5 tailored movie recommendations."
            )
        )
    )

    // Ultra-fast Gemini 3 Flash-Lite with MINIMAL thinking for low-latency structured film lookups
    private val filmModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = filmSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    // Gemini 3.8 Flash with LOW thinking for multimodal disc cover recognition
    private val visionFilmModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = filmSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    // Gemini 3.8 Flash with LOW thinking for personalized film curation
    private val curatorModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = curatorSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    suspend fun lookupBarcode(barcode: String): Result<BarcodeLookupResult> {
        val cleanCode = barcode.trim()
        if (cleanCode.isEmpty()) {
            return Result.failure(IllegalArgumentException("Barcode cannot be empty."))
        }
        return try {
            val productTitle = fetchProductTitleFromUpcDb(cleanCode)
            val prompt = if (!productTitle.isNullOrBlank()) {
                """
                Identify the film and physical media edition for UPC/EAN barcode "$cleanCode".
                Product catalog match: "$productTitle".
                Extract the clean film title, release year, director, runtime in minutes, MPA rating, genres, cast, synopsis,
                physical format (4K UHD, Blu-ray, DVD, Steelbook, VHS, or Other), edition notes, and major streaming/digital platforms where the film is available.
                Set confidentMatch to true if the product title corresponds to a known film.
                """.trimIndent()
            } else {
                """
                Look up physical movie UPC/EAN barcode "$cleanCode".
                If you are confident about which specific movie and disc release this exact barcode belongs to, set confidentMatch to true and populate all fields including streaming platforms.
                If you are NOT certain which movie corresponds to "$cleanCode", set confidentMatch to false, set title to "", and explain in matchNote that the barcode was scanned cleanly and the user can enter the title or snap the disc cover.
                """.trimIndent()
            }

            val rawJson = collectStreamedJson(
                timeoutMs = AI_LOOKUP_TIMEOUT_MS,
                stream = filmModel.generateContentStream(prompt)
            )
            val parsed = parseFilmJson(rawJson, cleanCode, productTitle.orEmpty())
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Barcode lookup timed out", e)
            Result.failure(
                IllegalStateException("Barcode lookup timed out after 60 seconds. Check your network connection and try again.", e)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Barcode lookup failed", e)
            Result.failure(e)
        }
    }

    suspend fun lookupByTitle(titleQuery: String, preferredFormat: String): Result<BarcodeLookupResult> {
        val cleanTitle = titleQuery.trim()
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a film title to look up."))
        }
        return try {
            val prompt = """
                Provide accurate film encyclopedia information and streaming/rental platform availability for the movie: "$cleanTitle".
                The user's physical copy format is "$preferredFormat".
                Include director, releaseYear, runtimeMinutes, mpaRating, up to 4 genres, concise 2-sentence synopsis, up to 5 cast members,
                detectedFormat matching "$preferredFormat", typical collector editionNotes if relevant, and major streaming/digital platforms (e.g., Max, Netflix, Prime Video, Apple TV+, Criterion Channel, Disney+, Hulu, Peacock, Paramount+, Tubi).
                Set confidentMatch to true if this is a real film.
            """.trimIndent()

            val rawJson = collectStreamedJson(
                timeoutMs = AI_LOOKUP_TIMEOUT_MS,
                stream = filmModel.generateContentStream(prompt)
            )
            Result.success(parseFilmJson(rawJson, barcode = "", productTitle = ""))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Title lookup timed out", e)
            Result.failure(
                IllegalStateException("Film lookup timed out after 60 seconds. Check your network connection and try again.", e)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Title lookup failed", e)
            Result.failure(e)
        }
    }

    suspend fun identifyFromCoverImage(
        bitmap: Bitmap,
        detectedBarcode: String = ""
    ): Result<BarcodeLookupResult> {
        return try {
            val cleanCode = detectedBarcode.trim()
            val upcTitle = if (cleanCode.isNotEmpty()) fetchProductTitleFromUpcDb(cleanCode) else null
            val hintSection = buildString {
                if (cleanCode.isNotEmpty()) append("\nDetected barcode on image: \"$cleanCode\".")
                if (!upcTitle.isNullOrBlank()) append("\nProduct catalog match: \"$upcTitle\".")
            }
            val prompt = """
                Examine this photo of a physical movie case (4K UHD, Blu-ray, DVD, or VHS) or barcode.$hintSection
                Identify the film title, release year, director, runtime, MPA rating, genres, synopsis, cast, physical format visible on the case, edition notes, and major streaming/digital platforms where the film is available.
                Set confidentMatch to true if a movie can be identified from the cover or barcode.
            """.trimIndent()

            val rawJson = collectStreamedJson(
                timeoutMs = AI_LOOKUP_TIMEOUT_MS,
                stream = visionFilmModel.generateContentStream(
                    content {
                        image(bitmap)
                        text(prompt)
                    }
                )
            )
            Result.success(
                parseFilmJson(
                    rawJson = rawJson,
                    barcode = cleanCode,
                    productTitle = upcTitle.orEmpty()
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Cover image recognition timed out", e)
            Result.failure(
                IllegalStateException("Cover recognition timed out after 60 seconds. Check your network connection and try again.", e)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cover image recognition failed", e)
            Result.failure(e)
        }
    }

    suspend fun curateForUser(
        catalogMovies: List<MovieItem>,
        watchLogs: List<WatchLogEntry>,
        moodPrompt: String
    ): Result<CuratorReport> {
        return try {
            val likedCatalog = catalogMovies
                .filter { it.userRating >= 3.5 || it.watched }
                .sortedByDescending { it.userRating }
                .take(20)
                .joinToString("\n") { m ->
                    "- ${m.title} (${m.releaseYear}) | Dir: ${m.director.ifBlank { "Unknown" }} | Genres: ${m.genres.joinToString(", ")} | Rating: ${m.userRating}/5 | Format: ${m.physicalFormat}"
                }

            val dislikedCatalog = catalogMovies
                .filter { it.userRating in 0.5..2.5 }
                .take(10)
                .joinToString("\n") { m ->
                    "- ${m.title} (${m.releaseYear}) | Rating: ${m.userRating}/5"
                }

            val recentWatches = watchLogs
                .take(20)
                .joinToString("\n") { w ->
                    "- ${w.title} (${w.releaseYear}) | Genres: ${w.genres.joinToString(", ")} | Rating: ${w.userRating}/5 | Source: ${w.source}"
                }

            val alreadyKnownTitles = (catalogMovies.map { it.title } + watchLogs.map { it.title })
                .distinct()
                .take(40)
                .joinToString(", ")

            val prompt = """
                You are the CineFile Curator, an expert cinema programmer and physical media archivist.
                Recommend 5 films the user has NOT cataloged or watched yet, tailored deeply to their personal viewing history and ratings.

                User's Physical Vault & Rated Films:
                ${likedCatalog.ifBlank { "(No rated vault titles yet)" }}

                Lower-rated Films (avoid similar flaws):
                ${dislikedCatalog.ifBlank { "(None)" }}

                Personal Viewing History (Recent Watch Logs):
                ${recentWatches.ifBlank { "(No watch logs yet — curate iconic essential cinema across acclaimed genres)" }}

                Titles already owned or watched (DO NOT recommend these):
                ${alreadyKnownTitles.ifBlank { "(None)" }}

                User mood / curator request:
                ${moodPrompt.ifBlank { "Curate 5 cohesive, high-craft films tailored to my viewing profile." }}
            """.trimIndent()

            val rawJson = collectStreamedJson(
                timeoutMs = CURATOR_TIMEOUT_MS,
                stream = curatorModel.generateContentStream(prompt)
            )
            val json = JSONObject(rawJson)
            val summary = json.optString("tasteSummary", "Curated from your CineFile viewing profile.")
            val recsArray = json.optJSONArray("recommendations")
            val recs = buildList {
                if (recsArray != null) {
                    for (i in 0 until recsArray.length()) {
                        val obj = recsArray.getJSONObject(i)
                        add(
                            CuratorRecommendation(
                                title = obj.optString("title", "Untitled"),
                                releaseYear = obj.optInt("releaseYear", 2000),
                                director = obj.optString("director", "Unknown"),
                                genres = obj.optJSONArray("genres").toStringList(3),
                                runtimeMinutes = obj.optInt("runtimeMinutes", 110),
                                whyItMatches = obj.optString("whyItMatches", ""),
                                streamingPlatforms = obj.optJSONArray("streamingPlatforms").toStringList(6),
                                physicalEditionTip = obj.optString("physicalEditionTip", "4K UHD / Blu-ray"),
                                synopsis = obj.optString("synopsis", "")
                            )
                        )
                    }
                }
            }
            Result.success(CuratorReport(tasteSummary = summary, recommendations = recs))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Curator generation timed out", e)
            Result.failure(
                IllegalStateException("Curator request timed out after 60 seconds. Please try again.", e)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Curator generation failed", e)
            Result.failure(e)
        }
    }

    private suspend fun collectStreamedJson(
        timeoutMs: Long,
        stream: Flow<GenerateContentResponse>
    ): String = withTimeout(timeoutMs) {
        withContext(Dispatchers.IO) {
            val builder = StringBuilder()
            stream.collect { chunk ->
                val chunkText = chunk.text
                if (!chunkText.isNullOrEmpty()) {
                    builder.append(chunkText)
                }
            }
            val result = builder.toString().trim()
            if (result.isEmpty()) {
                throw IllegalStateException("AI returned an empty response.")
            }
            result
        }
    }

    private suspend fun fetchProductTitleFromUpcDb(upc: String): String? = withTimeoutOrNull(3_100L) {
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://api.upcitemdb.com/prod/trial/lookup?upc=$upc")
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string() ?: return@withContext null
                    val json = JSONObject(body)
                    val items = json.optJSONArray("items") ?: return@withContext null
                    if (items.length() == 0) return@withContext null
                    items.getJSONObject(0).optString("title").takeIf { it.isNotBlank() }
                }
            } catch (e: Exception) {
                Log.d(TAG, "UPC DB lookup skipped/unavailable: ${e.message}")
                null
            }
        }
    }

    private fun parseFilmJson(
        rawJson: String,
        barcode: String,
        productTitle: String
    ): BarcodeLookupResult {
        val json = JSONObject(rawJson)
        val confident = json.optBoolean("confidentMatch", true)
        val matchNote = json.optString("matchNote", "")
        val detectedFormat = PhysicalFormat.fromLabel(
            json.optString("detectedFormat", PhysicalFormat.BLU_RAY.label)
        ).label

        val lookup = FilmMetadataLookup(
            barcode = barcode,
            title = json.optString("title", ""),
            releaseYear = json.optInt("releaseYear", 2024),
            director = json.optString("director", ""),
            runtimeMinutes = json.optInt("runtimeMinutes", 0),
            mpaRating = json.optString("mpaRating", "NR"),
            genres = json.optJSONArray("genres").toStringList(6),
            synopsis = json.optString("synopsis", ""),
            cast = json.optJSONArray("cast").toStringList(8),
            detectedFormat = detectedFormat,
            editionNotes = json.optString("editionNotes", ""),
            streamingPlatforms = json.optJSONArray("streamingPlatforms").toStringList(10),
            resolvedFromProductName = productTitle
        )
        return BarcodeLookupResult(
            confidentMatch = confident && lookup.title.isNotBlank(),
            matchNote = matchNote,
            film = lookup
        )
    }

    private fun org.json.JSONArray?.toStringList(maxItems: Int): List<String> {
        if (this == null) return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until minOf(length(), maxItems)) {
            val value = optString(i).trim()
            if (value.isNotEmpty()) result.add(value)
        }
        return result
    }

    private companion object {
        const val AI_LOOKUP_TIMEOUT_MS = 60_000L
        const val CURATOR_TIMEOUT_MS = 60_000L
    }
}
