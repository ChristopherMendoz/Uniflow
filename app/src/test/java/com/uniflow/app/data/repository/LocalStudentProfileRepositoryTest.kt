package com.uniflow.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.domain.model.StudentProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class LocalStudentProfileRepositoryTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: AppDatabase
    private lateinit var repository: LocalStudentProfileRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
        ).build()
        repository = LocalStudentProfileRepository(database.studentProfileDao(), dispatcher)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun crearPerfil_conservaCamposYFechasEnMilisegundosUtc() = runTest(dispatcher) {
        val profile = StudentProfile(
            id = "0b8e4c2a-6f1d-4e3b-9a7c-5d2e1f0a9b8c",
            displayName = "Estudiante",
            createdAt = Instant.parse("2026-11-24T15:30:00.123Z"),
            updatedAt = Instant.parse("2026-11-24T15:30:00.123Z"),
        )

        repository.createProfile(profile)

        assertEquals(profile, repository.getProfile())
        assertEquals(profile, repository.observeProfile().first())
    }

    @Test
    fun actualizarPerfilInexistente_devuelveFalse() = runTest(dispatcher) {
        val profile = StudentProfile("id", "Nombre", Instant.EPOCH, Instant.EPOCH)

        assertFalse(repository.updateProfile(profile))
        assertNull(repository.getProfile())
    }

    @Test
    fun actualizarPerfilExistente_devuelveTrue() = runTest(dispatcher) {
        val profile = StudentProfile("id", "Nombre", Instant.EPOCH, Instant.EPOCH)
        repository.createProfile(profile)

        val updated = profile.copy(displayName = "Otro", updatedAt = Instant.ofEpochMilli(5_000))

        assertTrue(repository.updateProfile(updated))
        assertEquals(updated, repository.getProfile())
    }
}
