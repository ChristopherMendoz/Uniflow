package com.uniflow.app.data.local.program

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.local.profile.StudentProfileEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudentProgramDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: StudentProgramDao

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
        ).build()
        dao = database.studentProgramDao()
        database.studentProfileDao().insert(StudentProfileEntity(PROFILE_A, "A", 1L, 1L))
        database.studentProfileDao().insert(StudentProfileEntity(PROFILE_B, "B", 2L, 2L))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertarYConsultar_conservaTodosLosCampos() = runTest {
        val program = program(startDate = 20_500L, expectedEndDate = 22_000L)

        dao.insert(program)

        assertEquals(program, dao.getProgram(program.id))
    }

    @Test
    fun observar_filtraPorPerfilYEstadoEnOrdenDeCreacion() = runTest {
        dao.insert(program(id = "a2", createdAt = 20L))
        dao.insert(program(id = "a1", createdAt = 10L))
        dao.insert(program(id = "a-arch", status = "archived"))
        dao.insert(program(id = "b1", studentId = PROFILE_B))

        val active = dao.observePrograms(PROFILE_A, "active").first()
        val archived = dao.observePrograms(PROFILE_A, "archived").first()

        assertEquals(listOf("a1", "a2"), active.map { it.id })
        assertEquals(listOf("a-arch"), archived.map { it.id })
        assertEquals(listOf("b1"), dao.observePrograms(PROFILE_B, "active").first().map { it.id })
    }

    @Test
    fun programaDePerfilInexistente_esRechazadoPorLaClaveForanea() = runTest {
        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking { dao.insert(program(studentId = "no-existe")) }
        }
    }

    @Test
    fun borrarPerfilConProgramas_esRechazadoYNoEliminaProgramas() = runTest {
        dao.insert(program())

        assertThrows(SQLiteConstraintException::class.java) {
            database.openHelper.writableDatabase.execSQL("DELETE FROM student_profile WHERE id = '$PROFILE_A'")
        }
        assertEquals("p1", dao.getProgram("p1")?.id)
    }

    @Test
    fun idDuplicado_esRechazadoSinSobrescribir() = runTest {
        dao.insert(program(name = "Original"))

        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking { dao.insert(program(name = "Duplicado")) }
        }
        assertEquals("Original", dao.getProgram("p1")?.customProgramName)
    }

    @Test
    fun archivar_esUnaActualizacionQueConservaElPrograma() = runTest {
        dao.insert(program())

        val rows = dao.update(program(status = "archived", updatedAt = 99L))

        assertEquals(1, rows)
        assertEquals("archived", dao.getProgram("p1")?.status)
        assertEquals(emptyList<StudentProgramEntity>(), dao.observePrograms(PROFILE_A, "active").first())
    }

    @Test
    fun actualizarProgramaInexistente_noAfectaFilas() = runTest {
        assertEquals(0, dao.update(program()))
        assertNull(dao.getProgram("p1"))
    }


    @Test
    fun borrarProgramaVacio_loElimina() = runTest {
        dao.insert(program())

        assertEquals(1, dao.delete("p1"))
        assertNull(dao.getProgram("p1"))
        assertEquals(0, dao.delete("p1"))
    }

    @Test
    fun borrarProgramaConDatos_esRechazadoPorLaClaveForanea() = runTest {
        dao.insert(program())
        database.openHelper.writableDatabase.execSQL(
            "INSERT INTO academic_period (id, student_program_id, name, period_type, start_date, end_date, status, created_at, updated_at) " +
                "VALUES ('per-1', 'p1', 'Período de prueba', 'semester', 20000, 20100, 'planned', 1, 1)",
        )

        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking { dao.delete("p1") }
        }
        assertEquals("p1", dao.getProgram("p1")?.id)
    }
    private fun program(
        id: String = "p1",
        studentId: String = PROFILE_A,
        name: String? = "Ingeniería",
        status: String = "active",
        startDate: Long? = null,
        expectedEndDate: Long? = null,
        createdAt: Long = 10L,
        updatedAt: Long = createdAt,
    ) = StudentProgramEntity(
        id = id,
        studentId = studentId,
        customProgramName = name,
        studyMode = "day",
        dayShift = null,
        status = status,
        startDate = startDate,
        expectedEndDate = expectedEndDate,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private companion object {
        const val PROFILE_A = "perfil-a"
        const val PROFILE_B = "perfil-b"
    }
}
