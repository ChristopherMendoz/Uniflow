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
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudentCurriculumDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: StudentCurriculumDao

    private fun association(id: String, version: String, adoptedAt: Long, program: String = "prog") =
        StudentCurriculumEntity(id, program, version, adoptedAt, null, StudentCurriculumEntity.ACTIVE)

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        dao = database.studentCurriculumDao()
        database.studentProfileDao().insert(StudentProfileEntity("perfil", "Ana", 1L, 1L))
        listOf("prog", "prog2").forEach {
            database.studentProgramDao().insert(StudentProgramEntity(it, "perfil", it, "day", null, "active", null, null, 1L, 1L))
        }
        database.curriculumDao().insertCurriculumWithVersion(
            CurriculumEntity("cur", "catalog", null, null, "Oficial", null, "verified", null, 1L, 1L),
            CurriculumVersionEntity("v1", "cur", "2020", null, null, "active", null, 1L, 1L),
        )
        database.curriculumDao().insertVersion(CurriculumVersionEntity("v2", "cur", "2024", null, null, "active", null, 1L, 1L))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun adoptarOtraVersion_cierraLaAnteriorYLaConservaComoHistorial() = runTest {
        dao.adopt(association("a1", "v1", 100L))
        dao.adopt(association("a2", "v2", 200L))

        assertEquals("a2", dao.getActive("prog")?.id)
        val history = dao.observeHistory("prog").first()
        assertEquals(listOf("a2", "a1"), history.map { it.id })
        val previous = history.last()
        assertNull(previous.activeFlag)
        assertEquals("La fecha de fin es la de la nueva adopción", 200L, previous.endedAt)
        assertEquals("v1", previous.curriculumVersionId)
    }

    @Test
    fun laBaseImpideDosAsociacionesActivasPeroAdmiteVariasHistoricas() = runTest {
        dao.insert(association("a1", "v1", 100L))
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { dao.insert(association("a2", "v2", 200L)) } }

        dao.insert(StudentCurriculumEntity("h1", "prog", "v1", 10L, 20L, null))
        dao.insert(StudentCurriculumEntity("h2", "prog", "v2", 30L, 40L, null))
        // Otro programa tiene su propia asociación activa.
        dao.insert(association("b1", "v1", 100L, program = "prog2"))
        assertEquals(3, dao.observeHistory("prog").first().size)
        assertEquals("b1", dao.getActive("prog2")?.id)
    }

    @Test
    fun unaVersionOProgramaConAsociaciones_noSePuedenBorrar() = runTest {
        dao.adopt(association("a1", "v1", 100L))
        val db = database.openHelper.writableDatabase
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM curriculum_version WHERE id = 'v1'") }
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL("DELETE FROM student_program WHERE id = 'prog'") }
    }
}
