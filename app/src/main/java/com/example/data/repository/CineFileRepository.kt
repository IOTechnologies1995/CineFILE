package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.MovieItem
import com.example.data.model.PhysicalFormat
import com.example.data.model.WatchLogEntry
import com.example.data.model.WatchSource
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CineFileRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        Firebase.auth
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeMovies(userId: String): Flow<List<MovieItem>> = flow {
        val path = "users/$userId/movies"
        emitAll(
            db.collection("users").document(userId).collection("movies")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MovieItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeWatchLogs(userId: String): Flow<List<WatchLogEntry>> = flow {
        val path = "users/$userId/watchLogs"
        emitAll(
            db.collection("users").document(userId).collection("watchLogs")
                .orderBy("watchedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchLogEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun getMovieById(userId: String, movieId: String): Result<MovieItem?> {
        val docRef = db.collection("users").document(userId).collection("movies").document(movieId)
        return try {
            val snapshot = docRef.get().await()
            Result.success(
                snapshot.toObject(
                    MovieItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun addMovie(movie: MovieItem): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("users").document(uid).collection("movies").document()
        val payload = mapOf(
            "userId" to uid,
            "barcode" to movie.barcode.trim().take(64),
            "title" to movie.title.trim().take(200),
            "releaseYear" to movie.releaseYear.coerceIn(0L, 2100L),
            "director" to movie.director.trim().take(120),
            "runtimeMinutes" to movie.runtimeMinutes.coerceIn(0L, 1000L),
            "mpaRating" to movie.mpaRating.trim().take(20),
            "genres" to movie.genres.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(10),
            "synopsis" to movie.synopsis.trim().take(2000),
            "cast" to movie.cast.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(12),
            "physicalFormat" to PhysicalFormat.fromLabel(movie.physicalFormat).label,
            "editionNotes" to movie.editionNotes.trim().take(160),
            "streamingPlatforms" to movie.streamingPlatforms.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(15),
            "userRating" to movie.userRating.coerceIn(0.0, 5.0),
            "watched" to movie.watched,
            "watchCount" to movie.watchCount.coerceIn(0L, 10000L),
            "personalNotes" to movie.personalNotes.trim().take(1000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            docRef.set(payload).await()
            if (movie.watched) {
                addWatchLogInternal(
                    uid = uid,
                    entry = WatchLogEntry(
                        userId = uid,
                        movieId = docRef.id,
                        title = movie.title,
                        releaseYear = movie.releaseYear,
                        director = movie.director,
                        genres = movie.genres,
                        userRating = movie.userRating,
                        source = WatchSource.PHYSICAL_DISC.label,
                        notes = movie.personalNotes.ifBlank { "Cataloged & watched (${movie.physicalFormat})" }
                    )
                )
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun updateMovie(movie: MovieItem): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        require(movie.id.isNotBlank()) { "Movie ID must not be blank for update" }
        requireNotNull(movie.createdAt) { "Movie createdAt must not be null for update" }

        val docRef = db.collection("users").document(uid).collection("movies").document(movie.id)
        val sanitized = movie.copy(
            userId = uid,
            barcode = movie.barcode.trim().take(64),
            title = movie.title.trim().take(200),
            releaseYear = movie.releaseYear.coerceIn(0L, 2100L),
            director = movie.director.trim().take(120),
            runtimeMinutes = movie.runtimeMinutes.coerceIn(0L, 1000L),
            mpaRating = movie.mpaRating.trim().take(20),
            genres = movie.genres.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(10),
            synopsis = movie.synopsis.trim().take(2000),
            cast = movie.cast.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(12),
            physicalFormat = PhysicalFormat.fromLabel(movie.physicalFormat).label,
            editionNotes = movie.editionNotes.trim().take(160),
            streamingPlatforms = movie.streamingPlatforms.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(15),
            userRating = movie.userRating.coerceIn(0.0, 5.0),
            watchCount = movie.watchCount.coerceIn(0L, 10000L),
            personalNotes = movie.personalNotes.trim().take(1000),
            updatedAt = null
        )
        return try {
            docRef.set(sanitized).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteMovie(movieId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("users").document(uid).collection("movies").document(movieId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun logMovieViewing(
        movie: MovieItem,
        rating: Double,
        notes: String = ""
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (movie.id.isNotBlank() && movie.createdAt != null) {
            val updated = movie.copy(
                watched = true,
                watchCount = movie.watchCount + 1L,
                userRating = rating.coerceIn(0.0, 5.0)
            )
            val updateRes = updateMovie(updated)
            if (updateRes.isFailure) {
                return Result.failure(updateRes.exceptionOrNull() ?: IllegalStateException("Update failed"))
            }
        }
        return addWatchLogInternal(
            uid = uid,
            entry = WatchLogEntry(
                userId = uid,
                movieId = movie.id,
                title = movie.title,
                releaseYear = movie.releaseYear,
                director = movie.director,
                genres = movie.genres,
                userRating = rating.coerceIn(0.0, 5.0),
                source = WatchSource.PHYSICAL_DISC.label,
                notes = notes.ifBlank { "Watched ${movie.physicalFormat} copy" }
            )
        )
    }

    suspend fun addWatchLog(entry: WatchLogEntry): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return addWatchLogInternal(uid, entry)
    }

    private suspend fun addWatchLogInternal(uid: String, entry: WatchLogEntry): Result<String> {
        val docRef = db.collection("users").document(uid).collection("watchLogs").document()
        val payload = mapOf(
            "userId" to uid,
            "movieId" to entry.movieId.trim().take(128),
            "title" to entry.title.trim().take(200),
            "releaseYear" to entry.releaseYear.coerceIn(0L, 2100L),
            "director" to entry.director.trim().take(120),
            "genres" to entry.genres.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(10),
            "userRating" to entry.userRating.coerceIn(0.0, 5.0),
            "source" to WatchSource.fromLabel(entry.source).label,
            "notes" to entry.notes.trim().take(500),
            "watchedAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp()
        )
        return try {
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteWatchLog(logId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("users").document(uid).collection("watchLogs").document(logId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path, auth)
            Result.failure(e)
        }
    }
}
