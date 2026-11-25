package com.uniflow.app.data.local.record

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.local.period.AcademicPeriodEntity
import com.uniflow.app.data.local.profile.StudentProfileEntity
import com.uniflow.app.data.local.program.StudentProgramEntity
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.data.mapper.toEntity
import com.uniflow.app.domain.model.AttemptStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AcademicRecordDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: AcademicRecordDao

    private fun record(id: String, program: String = "prog", subject: String = "mat", status: String = "failed") =
        AcademicRecordEntity(id, program, subject, status, 1L, 1L)

    private fun attempt(id: String, number: Int, period: String? = null, record: String = "r1", status: String = "failed") =
        CourseAttemptEntity(id, record, period, number, status, null, 1L, 1L)

    private fun sql(statement: String) = database.openHelper.writableDatabase.execSQL(statement)

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        dao = database.academicRecordDao()
        database.studentProfileDao().insert(StudentProfileEntity("perfil", "Ana", 1L, 1L))
        listOf("prog", "prog2").forEach {
            database.studentProgramDao().insert(StudentProgramEntity(it, "perfil", it, "day", null, "active", null, null, 1L, 1L))
        }
        sql(
            "INSERT INTO subject (id, origin, owner_program_id, code, name, description, default_credits) " +
                "VALUES ('mat', 'catalog', NULL, NULL, 'Matemática', NULL, NULL), ('fis', 'catalog', NULL, NULL, 'Física', NULL, NULL)",
        )
        database.academicPeriodDao().insert(AcademicPeriodEntity("p1", "prog", "2026 – I", "semester", null, null, "closed", 1L, 1L))
        database.academicPeriodDao().insert(AcademicPeriodEntity("p2", "prog", "2026 – II", "semester", null, null, "planned", 1L, 1L))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun unRegistroPorProgramaYAsignatura() = runTest {
        dao.insertRecord(record("r1"))
        dao.insertRecord(record("r2", program = "prog2"))
        dao.insertRecord(record("r3", subject = "fis"))
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { dao.insertRecord(record("r4")) } }

        assertEquals(listOf("r1", "r3"), dao.observeRecords("prog").first().map { it.id })
        assertEquals(listOf("r2"), dao.observeRecords("prog2").first().map { it.id })
    }

    @Test
    fun numeroDeIntentoYPeriodoUnicosPorRegistro() = runTest {
        dao.insertRecord(record("r1"))
        dao.insertAttempt(attempt("a1", 1, "p1"))
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { dao.insertAttempt(attempt("a2", 1, "p2")) } }
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { dao.insertAttempt(attempt("a3", 2, "p1")) } }
        // Sin período, varios intentos son válidos.
        dao.insertAttempt(attempt("a4", 2))
        dao.insertAttempt(attempt("a5", 3))
    }

    @Test
    fun historial_ordenaLosIntentosPorNumero() = runTest {
        dao.insertRecord(record("r1", status = "passed"))
        dao.insertAttempt(attempt("a3", 3, status = "passed"))
        dao.insertAttempt(attempt("a1", 1, "p1"))
        dao.insertAttempt(attempt("a2", 2, "p2", status = "withdrawn"))

        val history = dao.observeHistory("prog", "mat").first()!!.toDomain()
        assertEquals(listOf(1, 2, 3), history.attempts.map { it.attemptNumber })
        assertEquals(listOf(AttemptStatus.FAILED, AttemptStatus.WITHDRAWN, AttemptStatus.PASSED), history.attempts.map { it.status })
        assertEquals(AttemptStatus.PASSED, history.record.currentStatus)
        assertNull("Otro programa no tiene historial", dao.getHistory("prog2", "mat"))
        assertEquals("La conversión es reversible", dao.getAttempt("a2"), history.attempts[1].toEntity())
    }

    @Test
    fun nadaConHistorialSeBorraEnCascada() = runTest {
        dao.insertRecord(record("r1"))
        dao.insertAttempt(attempt("a1", 1, "p1"))

        assertThrows(SQLiteConstraintException::class.java) { runBlocking { dao.deleteRecord("r1") } }
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { database.academicPeriodDao().delete("p1") } }
        assertThrows(SQLiteConstraintException::class.java) { sql("DELETE FROM subject WHERE id = 'mat'") }
        assertThrows(SQLiteConstraintException::class.java) { sql("DELETE FROM student_program WHERE id = 'prog'") }

        // Sin intentos, el registro sí se puede borrar.
        assertEquals(1, dao.deleteAttempt("a1"))
        assertEquals(1, dao.deleteRecord("r1"))
    }

    @Test
    fun actualizarEstadoEIntento() = runTest {
        dao.insertRecord(record("r1", status = "in_progress"))
        dao.insertAttempt(attempt("a1", 1, status = "in_progress"))

        assertEquals(1, dao.updateAttempt(attempt("a1", 1, "p2", status = "passed")))
        assertEquals(1, dao.updateRecordStatus("r1", "passed", 9L))
        assertEquals(0, dao.updateRecordStatus("no-existe", "passed", 9L))
        val history = dao.getHistoryById("r1")!!
        assertEquals("passed", history.record.currentStatus)
        assertEquals(9L, history.record.updatedAt)
        assertEquals("p2", history.attempts.single().academicPeriodId)
    }

    @Test
    fun mapper_estadoDesconocidoEsUnError() {
        assertThrows(IllegalStateException::class.java) { record("r", status = "convalidada").toDomain() }
        assertThrows(IllegalStateException::class.java) { attempt("a", 1, status = "aprobado").toDomain() }
    }
}
