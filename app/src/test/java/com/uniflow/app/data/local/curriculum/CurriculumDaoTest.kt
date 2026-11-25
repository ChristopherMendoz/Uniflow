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
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CurriculumDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: CurriculumDao

    private fun curriculum(id: String = "cur", derivedFrom: String? = null) = CurriculumEntity(
        id = id, origin = "custom", ownerProgramId = "prog", academicProgramId = null, name = "Pensum $id",
        description = null, sourceStatus = null, derivedFromVersionId = derivedFrom, createdAt = 1L, updatedAt = 1L,
    )

    private fun version(id: String = "v1", curriculumId: String = "cur", label: String = "2024") = CurriculumVersionEntity(
        id = id, curriculumId = curriculumId, versionLabel = label, effectiveFrom = 19_000L, effectiveTo = null,
        status = "active", sourceRevision = null, createdAt = 1L, updatedAt = 1L,
    )

    private fun period(id: String, versionId: String = "v1", type: String = "semester", sequence: Int = 0) =
        CurriculumPeriodEntity(id = id, curriculumVersionId = versionId, name = "Período $id", sequence = sequence, periodType = type)

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        dao = database.curriculumDao()
        database.studentProfileDao().insert(StudentProfileEntity("perfil", "Ana", 1L, 1L))
        database.studentProgramDao().insert(
            StudentProgramEntity("prog", "perfil", "Sistemas", "day", null, "active", null, null, 1L, 1L),
        )
        dao.insertCurriculumWithVersion(curriculum(), version())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun pensumYVersion_seGuardanJuntosConTodosLosCampos() = runTest {
        assertEquals(curriculum(), dao.getCurriculum("cur"))
        assertEquals(version(), dao.getVersion("v1"))
        assertEquals(listOf(curriculum()), dao.observeCustomCurricula("prog").first())
    }

    @Test
    fun crearPensumConVersionInvalida_noDejaElPensumAMedias() = runTest {
        // La versión choca con un ID existente: la transacción revierte también el pensum.
        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking { dao.insertCurriculumWithVersion(curriculum("otro"), version(id = "v1", curriculumId = "otro")) }
        }
        assertNull(dao.getCurriculum("otro"))
    }

    @Test
    fun periodos_seAnadenEnOrdenConCualquierTipo() = runTest {
        val first = dao.appendPeriod(period("a", type = "quadrimester"))
        val second = dao.appendPeriod(period("b", type = "year"))
        val third = dao.appendPeriod(period("c", type = "other"))

        assertEquals(listOf(1, 2, 3), listOf(first, second, third).map { it.sequence })
        assertEquals(listOf("quadrimester", "year", "other"), dao.observePeriods("v1").first().map { it.periodType })
    }

    @Test
    fun secuenciaYEtiqueta_sonUnicasDentroDeSuVersionYPensum() = runTest {
        dao.appendPeriod(period("a"))
        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking { dao.insertPeriod(period("dup", sequence = 1)) }
        }
        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking { dao.insertVersion(version(id = "v2", label = "2024")) }
        }
        assertTrue(dao.versionLabelExists("cur", "2024"))

        // La misma secuencia y la misma etiqueta sí valen en otra versión u otro pensum.
        dao.insertVersion(version(id = "v2", label = "2026"))
        dao.insertPeriod(period("otra", versionId = "v2", sequence = 1))
        dao.insertCurriculumWithVersion(curriculum("cur2"), version(id = "v3", curriculumId = "cur2", label = "2024"))
    }

    @Test
    fun cadaPeriodo_perteneceAUnaVersionExistente() {
        assertThrows(SQLiteConstraintException::class.java) {
            kotlinx.coroutines.runBlocking { dao.insertPeriod(period("x", versionId = "no-existe", sequence = 1)) }
        }
    }

    @Test
    fun borrarElPensum_borraSuEstructuraEnCascada() = runTest {
        dao.appendPeriod(period("a"))
        database.openHelper.writableDatabase.execSQL("DELETE FROM curriculum WHERE id = 'cur'")
        assertNull(dao.getVersion("v1"))
        assertNull(dao.getPeriod("a"))
    }

    @Test
    fun elProgramaPropietario_noSePuedeBorrarConPensumsYLaProcedenciaSeVaciaAlBorrarElOrigen() = runTest {
        assertThrows(SQLiteConstraintException::class.java) {
            database.openHelper.writableDatabase.execSQL("DELETE FROM student_program WHERE id = 'prog'")
        }

        dao.insertCurriculumWithVersion(curriculum("copia", derivedFrom = "v1"), version(id = "vc", curriculumId = "copia"))
        database.openHelper.writableDatabase.execSQL("DELETE FROM curriculum WHERE id = 'cur'")
        assertNull("La copia conserva sus datos sin la referencia de procedencia", dao.getCurriculum("copia")?.derivedFromVersionId)
        assertEquals("Pensum copia", dao.getCurriculum("copia")?.name)
    }
}
