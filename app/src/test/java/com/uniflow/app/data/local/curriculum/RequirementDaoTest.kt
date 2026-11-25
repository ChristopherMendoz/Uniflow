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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RequirementDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var curriculumDao: CurriculumDao
    private lateinit var dao: RequirementDao

    private fun sql(statement: String) = database.openHelper.writableDatabase.execSQL(statement)
    private fun count(table: String) = database.openHelper.writableDatabase.query("SELECT COUNT(*) FROM $table").use {
        it.moveToFirst()
        it.getInt(0)
    }

    private fun condition(id: String, group: String, required: String, kind: String = "passed") =
        RequirementConditionEntity(id, group, kind, required)

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        curriculumDao = database.curriculumDao()
        dao = database.requirementDao()
        database.studentProfileDao().insert(StudentProfileEntity("perfil", "Ana", 1L, 1L))
        database.studentProgramDao().insert(StudentProgramEntity("prog", "perfil", "Sistemas", "day", null, "active", null, null, 1L, 1L))
        curriculumDao.insertCurriculumWithVersion(
            CurriculumEntity("cur", "custom", "prog", null, "Pensum", null, null, null, 1L, 1L),
            CurriculumVersionEntity("v1", "cur", "2024", null, null, "active", null, 1L, 1L),
        )
        curriculumDao.appendPeriod(CurriculumPeriodEntity("p1", "v1", "S1", 0, "semester"))
        listOf("A", "B", "C", "E").forEach { id ->
            curriculumDao.addSubject(
                SubjectEntity("s$id", "custom", "prog", null, "Asignatura $id", null, null),
                CurriculumSubjectEntity(id, "v1", "s$id", "p1", 0, null, null, null),
            )
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    /** E requiere (A y B) o C. */
    private suspend fun createAndOr() {
        dao.createGroup(RequirementGroupEntity("g1", "E", 0), listOf(condition("c1", "g1", "A"), condition("c2", "g1", "B", "taken")))
        dao.createGroup(RequirementGroupEntity("g2", "E", 0), listOf(condition("c3", "g2", "C")))
    }

    @Test
    fun guardaYLeeAAndBOrC() = runTest {
        createAndOr()

        val groups = dao.observeGroups("v1").first()
        assertEquals(listOf("g1", "g2"), groups.map { it.group.id })
        assertEquals(listOf(1, 2), groups.map { it.group.displayOrder })
        assertEquals(setOf("A" to "passed", "B" to "taken"), groups[0].conditions.map { it.requiredCurriculumSubjectId to it.kind }.toSet())
        assertEquals(listOf("C"), groups[1].conditions.map { it.requiredCurriculumSubjectId })
    }

    @Test
    fun unaAsignaturaNoSeRepiteEnElMismoGrupo_yElGrupoNoQuedaAMedias() = runTest {
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking {
                dao.createGroup(RequirementGroupEntity("g1", "E", 0), listOf(condition("c1", "g1", "A"), condition("c2", "g1", "A", "taken")))
            }
        }
        assertNull("La transacción revierte también el grupo", dao.getGroup("g1"))
    }

    @Test
    fun reemplazarCondiciones_esAtomico() = runTest {
        createAndOr()
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { dao.replaceConditions("g1", listOf(condition("n1", "g1", "C"), condition("n2", "g1", "C"))) }
        }
        assertEquals(setOf("A", "B"), dao.getGroup("g1")!!.conditions.map { it.requiredCurriculumSubjectId }.toSet())

        dao.replaceConditions("g1", listOf(condition("n1", "g1", "C", "taken")))
        assertEquals(listOf("C"), dao.getGroup("g1")!!.conditions.map { it.requiredCurriculumSubjectId })
    }

    @Test
    fun borrarUnGrupo_borraSusCondiciones() = runTest {
        createAndOr()
        assertEquals(1, dao.deleteGroup("g1"))
        assertEquals(1, count("requirement_condition"))
    }

    @Test
    fun unaAsignaturaQueEsRequisito_noSePuedeBorrarDirectamente() = runTest {
        createAndOr()
        assertThrows(SQLiteConstraintException::class.java) { sql("DELETE FROM curriculum_subject WHERE id = 'A'") }
        assertNotNull(curriculumDao.getCurriculumSubject("A"))
        // Si se quita primero el requisito, sí.
        dao.deleteGroup("g1")
        sql("DELETE FROM curriculum_subject WHERE id = 'A'")
    }

    @Test
    fun borrarLaVersionConRequisitos_borraTodaSuEstructuraEnCascada() = runTest {
        createAndOr()
        dao.insertEquivalence(SubjectEquivalenceEntity("eq", "E", "C", null))

        sql("DELETE FROM curriculum_version WHERE id = 'v1'")

        assertEquals(0, count("curriculum_subject"))
        assertEquals(0, count("requirement_group"))
        assertEquals(0, count("requirement_condition"))
        assertEquals(0, count("curriculum_subject_equivalence"))
    }

    @Test
    fun equivalencias_sonUnicasPorParYSeBorranConSusAsignaturas() = runTest {
        dao.insertEquivalence(SubjectEquivalenceEntity("eq1", "E", "C", "Plan 2020"))
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { dao.insertEquivalence(SubjectEquivalenceEntity("eq2", "E", "C", null)) }
        }
        assertEquals(listOf("Plan 2020"), dao.observeEquivalences("E").first().map { it.notes })

        sql("DELETE FROM curriculum_subject WHERE id = 'C'")
        assertTrue(dao.observeEquivalences("E").first().isEmpty())
    }
}
