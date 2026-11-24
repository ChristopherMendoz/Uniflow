package com.uniflow.app.data.local.profile

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudentProfileDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: StudentProfileDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
        ).build()
        dao = database.studentProfileDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun sinPerfil_devuelveNulo() = runTest {
        assertNull(dao.getProfile())
        assertNull(dao.observeProfile().first())
    }

    @Test
    fun insertarYConsultar_devuelveElMismoPerfil() = runTest {
        val profile = profile()

        dao.insert(profile)

        assertEquals(profile, dao.getProfile())
        assertEquals(profile, dao.observeProfile().first())
    }

    @Test(expected = SQLiteConstraintException::class)
    fun insertarIdDuplicado_fallaSinSobrescribir() = runTest {
        dao.insert(profile(displayName = "Original"))
        try {
            dao.insert(profile(displayName = "Duplicado"))
        } finally {
            assertEquals("Original", dao.getProfile()?.displayName)
        }
    }

    @Test
    fun actualizar_modificaElPerfilExistente() = runTest {
        dao.insert(profile())

        val updated = profile(displayName = "Nombre nuevo", updatedAt = 2_000L)
        val rows = dao.update(updated)

        assertEquals(1, rows)
        assertEquals(updated, dao.getProfile())
    }

    @Test
    fun actualizarPerfilInexistente_noAfectaFilas() = runTest {
        assertEquals(0, dao.update(profile()))
        assertNull(dao.getProfile())
    }

    @Test
    fun variosPerfiles_devuelveElMasAntiguoDeFormaDeterminista() = runTest {
        dao.insert(profile(id = "b", createdAt = 2_000L))
        dao.insert(profile(id = "a", createdAt = 1_000L))

        assertEquals("a", dao.getProfile()?.id)
    }

    @Test
    fun perfilPersisteAlReabrirLaBaseEnArchivo() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "persistencia-test.db"
        context.deleteDatabase(name)
        val profile = profile()

        Room.databaseBuilder(context, AppDatabase::class.java, name).build().also {
            it.studentProfileDao().insert(profile)
            it.close()
        }
        val reopened = Room.databaseBuilder(context, AppDatabase::class.java, name).build()

        assertEquals(profile, reopened.studentProfileDao().getProfile())
        reopened.close()
        context.deleteDatabase(name)
    }

    private fun profile(
        id: String = "8f14e45f-ceea-467f-a0e6-1a2b3c4d5e6f",
        displayName: String = "Estudiante",
        createdAt: Long = 1_000L,
        updatedAt: Long = createdAt,
    ) = StudentProfileEntity(id, displayName, createdAt, updatedAt)
}
