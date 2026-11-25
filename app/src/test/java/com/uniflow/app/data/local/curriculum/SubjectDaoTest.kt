package com.uniflow.app.data.local.curriculum

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.local.profile.StudentProfileEntity
import com.uniflow.app.data.local.program.StudentProgramEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SubjectDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: CurriculumDao

    private fun sql(statement: String) = database.openHelper.writableDatabase.execSQL(statement)

    private fun subject(id: String, code: String? = null, credits: Int? = null) =
        SubjectEntity(id, "custom", "prog", code, "Asignatura $id", null, credits)

    private fun placement(id: String, subjectId: String, periodId: String?, versionId: String = "v1") =
        CurriculumSubjectEntity(id, versionId, subjectId, periodId, 0, null, null, null)

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        dao = database.curriculumDao()
        database.studentProfileDao().insert(StudentProfileEntity("perfil", "Ana", 1L, 1L))
        database.studentProgramDao().insert(StudentProgramEntity("prog", "perfil", "Sistemas", "day", null, "active", null, null, 1L, 1L))
        dao.insertCurriculumWithVersion(
            CurriculumEntity("cur", "custom", "prog", null, "Pensum", null, null, null, 1L, 1L),
            CurriculumVersionEntity("v1", "cur", "2024", null, null, "active", null, 1L, 1L),
        )
        dao.insertVersion(CurriculumVersionEntity("v2", "cur", "2026", null, null, "active", null, 1L, 1L))
        dao.appendPeriod(CurriculumPeriodEntity("p1", "v1", "Semestre 1", 0, "semester"))
        dao.appendPeriod(CurriculumPeriodEntity("p2", "v1", "Semestre 2", 0, "semester"))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun datosDesconocidos_seGuardanComoNull() = runTest {
        dao.addSubject(subject("s1"), placement("cs1", "s1", null))

        val row = dao.getPlacedSubject("cs1")!!
        assertNull(row.subject.code)
        assertNull(row.subject.defaultCredits)
        assertNull(row.placement.credits)
        assertNull(row.placement.curriculumPeriodId)
    }

    @Test
    fun asignaturas_seOrdenanPorPeriodoYOrdenConLasSinPeriodoAlFinal() = runTest {
        dao.addSubject(subject("libre"), placement("cs-libre", "libre", null))
        dao.addSubject(subject("b"), placement("cs-b", "b", "p2"))
        dao.addSubject(subject("a1"), placement("cs-a1", "a1", "p1"))
        dao.addSubject(subject("a2"), placement("cs-a2", "a2", "p1"))

        val rows = dao.observePlacedSubjects("v1").first()
        assertEquals(listOf("cs-a1", "cs-a2", "cs-b", "cs-libre"), rows.map { it.placement.id })
        assertEquals(listOf(1, 2, 1, 1), rows.map { it.placement.displayOrder })
        assertEquals("Asignatura a1", rows.first().subject.name)
    }

    @Test
    fun unaAsignatura_apareceUnaVezPorVersionPeroPuedeEstarEnVariosPensums() = runTest {
        dao.addSubject(subject("s1"), placement("cs1", "s1", "p1"))
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { dao.insertCurriculumSubject(placement("cs1-dup", "s1", "p2")) }
        }
        // La misma asignatura en otra versión sí es válida.
        dao.insertCurriculumSubject(placement("cs1-v2", "s1", null, versionId = "v2"))
        assertEquals(1, dao.observePlacedSubjects("v2").first().size)
    }

    @Test
    fun borrarUnPeriodoConAsignaturas_falla() = runTest {
        dao.addSubject(subject("s1"), placement("cs1", "s1", "p1"))
        assertThrows(SQLiteConstraintException::class.java) { sql("DELETE FROM curriculum_period WHERE id = 'p1'") }
        assertNotNull(dao.getPeriod("p1"))
    }

    @Test
    fun borrarLaVersion_borraPeriodosYUbicacionesEnCascadaPeroConservaLasAsignaturas() = runTest {
        dao.addSubject(subject("s1"), placement("cs1", "s1", "p1"))
        dao.addSubject(subject("s2"), placement("cs2", "s2", "p2"))

        sql("DELETE FROM curriculum_version WHERE id = 'v1'")

        assertNull(dao.getPeriod("p1"))
        assertNull(dao.getCurriculumSubject("cs1"))
        database.openHelper.writableDatabase.query("SELECT COUNT(*) FROM subject").use {
            it.moveToFirst()
            assertEquals(2, it.getInt(0))
        }
    }

    @Test
    fun unaAsignaturaUbicada_noSePuedeBorrarYElPeriodoDebeExistir() = runTest {
        dao.addSubject(subject("s1"), placement("cs1", "s1", "p1"))
        assertThrows(SQLiteConstraintException::class.java) { sql("DELETE FROM subject WHERE id = 's1'") }
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { dao.addSubject(subject("s2"), placement("cs2", "s2", "no-existe")) }
        }
    }

    @Test
    fun mover_cambiaElPeriodoYLaColocaAlFinal() = runTest {
        dao.addSubject(subject("a"), placement("cs-a", "a", "p2"))
        dao.addSubject(subject("b"), placement("cs-b", "b", "p1"))

        val moved = dao.movePlacement("cs-b", "p2")

        assertEquals("p2", moved?.curriculumPeriodId)
        assertEquals(2, moved?.displayOrder)
        assertEquals(moved, dao.getCurriculumSubject("cs-b"))
    }
}
