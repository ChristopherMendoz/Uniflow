package com.uniflow.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.uniflow.app.core.datastore.createUserPreferencesDataStore
import com.uniflow.app.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class DataStoreUserPreferencesRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val file: File by lazy { File(tmp.root, "test.preferences_pb") }

    /** Abre el DataStore sobre [file] con un ciclo de vida propio, para poder "reiniciar". */
    private fun TestScope.openStore(): Pair<DataStore<Preferences>, Job> {
        val job = Job()
        val store = createUserPreferencesDataStore(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job),
            produceFile = { file },
        )
        return store to job
    }

    @Test
    fun sinDatosGuardados_emiteLosValoresPorDefecto() = runTest {
        val (store, job) = openStore()
        assertEquals(UserPreferences.DEFAULT, DataStoreUserPreferencesRepository(store).preferences.first())
        assertEquals(false, UserPreferences.DEFAULT.onboardingCompleted)
        assertNull(UserPreferences.DEFAULT.activeProgramId)
        job.cancelAndJoin()
    }

    @Test
    fun guardaYEmiteCadaPreferencia() = runTest {
        val (store, job) = openStore()
        val repository = DataStoreUserPreferencesRepository(store)

        repository.setOnboardingCompleted(true)
        repository.setActiveProgramId("prog-1")

        assertEquals(UserPreferences(onboardingCompleted = true, activeProgramId = "prog-1"), repository.preferences.first())
        job.cancelAndJoin()
    }

    @Test
    fun activeProgramIdNulo_olvidaElProgramaSinTocarLoDemas() = runTest {
        val (store, job) = openStore()
        val repository = DataStoreUserPreferencesRepository(store)
        repository.setOnboardingCompleted(true)
        repository.setActiveProgramId("prog-1")

        repository.setActiveProgramId(null)

        assertEquals(UserPreferences(onboardingCompleted = true, activeProgramId = null), repository.preferences.first())
        job.cancelAndJoin()
    }

    @Test
    fun activeProgramIdEnBlanco_seRechazaSinModificarNada() = runTest {
        val (store, job) = openStore()
        val repository = DataStoreUserPreferencesRepository(store)
        repository.setActiveProgramId("prog-1")

        val error = runCatching { repository.setActiveProgramId("  ") }.exceptionOrNull()
        assertTrue("Se esperaba IllegalArgumentException, fue $error", error is IllegalArgumentException)
        assertEquals("prog-1", repository.preferences.first().activeProgramId)
        job.cancelAndJoin()
    }

    @Test
    fun lasPreferenciasPersistenAlReabrirElArchivo() = runTest {
        val (first, firstJob) = openStore()
        DataStoreUserPreferencesRepository(first).apply {
            setOnboardingCompleted(true)
            setActiveProgramId("prog-1")
        }
        // Equivale a cerrar la app: se libera la única instancia activa sobre el archivo.
        firstJob.cancelAndJoin()

        val (second, secondJob) = openStore()
        assertEquals(
            UserPreferences(onboardingCompleted = true, activeProgramId = "prog-1"),
            DataStoreUserPreferencesRepository(second).preferences.first(),
        )
        secondJob.cancelAndJoin()
    }

    @Test
    fun archivoCorrupto_seSustituyePorValoresPorDefecto() = runTest {
        file.writeBytes(byteArrayOf(0x7F, 0x01, 0x02, 0x03, 0x04))
        val (store, job) = openStore()
        val repository = DataStoreUserPreferencesRepository(store)

        assertEquals(UserPreferences.DEFAULT, repository.preferences.first())
        // Y vuelve a ser escribible.
        repository.setOnboardingCompleted(true)
        assertTrue(repository.preferences.first().onboardingCompleted)
        job.cancelAndJoin()
    }

    @Test
    fun errorDeLectura_emiteLosValoresPorDefecto() = runTest {
        val repository = DataStoreUserPreferencesRepository(FailingDataStore(IOException("disco no disponible")))
        assertEquals(UserPreferences.DEFAULT, repository.preferences.first())
    }

    @Test
    fun errorQueNoEsDeEntradaSalida_sePropaga() = runTest {
        val repository = DataStoreUserPreferencesRepository(FailingDataStore(IllegalStateException("defecto")))
        val error = runCatching { repository.preferences.first() }.exceptionOrNull()
        assertTrue("Se esperaba IllegalStateException, fue $error", error is IllegalStateException)
    }

    private class FailingDataStore(private val error: Throwable) : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw error }
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw error
    }
}
