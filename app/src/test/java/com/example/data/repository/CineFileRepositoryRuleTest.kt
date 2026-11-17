package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.MovieItem
import com.example.data.model.PhysicalFormat
import com.example.data.model.WatchLogEntry
import com.example.data.model.WatchSource
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CineFileRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun addMovie_and_observeMovies_succeedsForOwner() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val repository = CineFileRepository(firestore, auth)

        val movie = MovieItem(
            barcode = "012569828346",
            title = "Blade Runner 2049",
            releaseYear = 2017L,
            director = "Denis Villeneuve",
            runtimeMinutes = 164L,
            mpaRating = "R",
            genres = listOf("Sci-Fi", "Neo-Noir"),
            synopsis = "A young blade runner unearths a buried secret.",
            cast = listOf("Ryan Gosling", "Harrison Ford"),
            physicalFormat = PhysicalFormat.FOUR_K_UHD.label,
            editionNotes = "Collector's Edition",
            streamingPlatforms = listOf("Max", "Prime Video"),
            userRating = 4.5,
            watched = true,
            watchCount = 1L,
            personalNotes = "Stunning cinematography"
        )

        val createResult = withTimeout(DEFAULT_TIMEOUT_MS) { repository.addMovie(movie) }
        assertTrue(createResult.isSuccess)
        val movieId = createResult.getOrThrow()
        assertTrue(movieId.isNotBlank())

        val observed = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeMovies(aliceUid).first { list -> list.any { it.id == movieId } }
        }
        val saved = observed.first { it.id == movieId }
        assertEquals("Blade Runner 2049", saved.title)
        assertNotNull(saved.createdAt)

        val updateResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.updateMovie(saved.copy(userRating = 5.0))
        }
        assertTrue(updateResult.isSuccess)
    }

    @Test
    fun getMovieById_crossUserAccess_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = CineFileRepository(firestore, auth)
        val movieId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.addMovie(
                MovieItem(
                    title = "Arrival",
                    releaseYear = 2016L,
                    director = "Denis Villeneuve",
                    physicalFormat = PhysicalFormat.BLU_RAY.label
                )
            ).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val bobRepo = CineFileRepository(firestore, auth)
        val result = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.getMovieById(aliceUid, movieId)
        }
        assertTrue(result.isFailure)
        val firestoreException = result.exceptionOrNull()?.unwrapFirestoreException()
        assertNotNull(firestoreException)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreException?.code)
    }

    @Test
    fun observeMovies_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repository = CineFileRepository(firestore, auth)

        var caught: Throwable? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeMovies("some_alice_uid").first()
            }
        } catch (t: Throwable) {
            caught = t
        }
        assertNotNull(caught)
        val firestoreException = caught?.unwrapFirestoreException()
        assertNotNull("Expected nested FirebaseFirestoreException, got $caught", firestoreException)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreException?.code)
    }

    @Test
    fun addWatchLog_and_observeWatchLogs_succeedsForOwner() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val repository = CineFileRepository(firestore, auth)

        val logRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.addWatchLog(
                WatchLogEntry(
                    title = "Dune: Part Two",
                    releaseYear = 2024L,
                    director = "Denis Villeneuve",
                    genres = listOf("Sci-Fi", "Adventure"),
                    userRating = 5.0,
                    source = WatchSource.THEATER.label,
                    notes = "IMAX 70mm screening"
                )
            )
        }
        assertTrue(logRes.isSuccess)
        val logId = logRes.getOrThrow()

        val logs = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeWatchLogs(aliceUid).first { list -> list.any { it.id == logId } }
        }
        assertTrue(logs.any { it.id == logId && it.title == "Dune: Part Two" })
    }

    private companion object {
        const val ALICE_EMAIL = "alice_cinefile@test.com"
        const val BOB_EMAIL = "bob_cinefile@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}
