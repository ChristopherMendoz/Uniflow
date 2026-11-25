package com.uniflow.app.data.local.period

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.local.profile.StudentProfileEntity
import com.uniflow.app.data.local.program.StudentProgramEntity
import com.uniflow.app.data.mapper.toDomain
import com.uniflow.app.data.mapper.toEntity
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.PeriodType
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
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class AcademicPeriodDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: AcademicPeriodDao

    private fun period(
        id: String,
        name: String = id,
        program: String = "prog",
        start: Long? = null,
        createdAt: Long = 1L,
        status: String = "planned",
    ) = AcademicPeriodEntity(id, program, name, "semester", start, null, status, createdAt, createdAt)

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        dao = database.academicPeriodDao()
        database.studentProfileDao().insert(StudentProfileEntity("perfil", "Ana", 1L, 1L))
        listOf("prog", "prog2").forEach {
            database.studentProgramDao().insert(StudentProgramEntity(it, "perfil", it, "day", null, "active", null, null, 1L, 1L))
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun losPeriodosDeUnProgramaNoAparecenEnOtro() = runTest {
        dao.insert(period("a", program = "prog"))
        dao.insert(period("b", program = "prog2"))

        assertEquals(listOf("a"), dao.observeByProgram("prog").first().map { it.id })
        assertEquals(listOf("b"), dao.getByProgram("prog2").map { it.id })
    }

    @Test
    fun ordenaPorFechaDeInicio_sinFechaAlFinal_yLuegoPorCreacion() = runTest {
        dao.insert(period("sin-fecha-1", createdAt = 1L))
        dao.insert(period("tarde", start = 200L, createdAt = 2L))
        dao.insert(period("temprano", start = 100L, createdAt = 3L))
        dao.insert(period("sin-fecha-2", createdAt = 4L))

        assertEquals(
            listOf("temprano", "tarde", "sin-fecha-1", "sin-fecha-2"),
            dao.observeByProgram("prog").first().map { it.id },
        )
    }

    @Test
    fun nombreUnicoPorPrograma_yProgramaObligatorio() = runTest {
        dao.insert(period("a", name = "2026 – I"))
        dao.insert(period("b", name = "2026 – I", program = "prog2"))
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { dao.insert(period("c", name = "2026 – I")) } }
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { dao.insert(period("d", program = "no-existe")) } }
    }

    @Test
    fun unProgramaConPeriodosNoSePuedeBorrar() = runTest {
        dao.insert(period("a"))
        assertThrows(SQLiteConstraintException::class.java) {
            database.openHelper.writableDatabase.execSQL("DELETE FROM student_program WHERE id = 'prog'")
        }
    }

    @Test
    fun actualizarYBorrar() = runTest {
        dao.insert(period("a"))
        assertEquals(1, dao.update(period("a", name = "Renombrado", status = "closed")))
        assertEquals(0, dao.update(period("no-existe")))
        assertEquals("Renombrado", dao.get("a")?.name)

        assertEquals(1, dao.delete("a"))
        assertEquals(0, dao.delete("a"))
        assertNull(dao.get("a"))
    }

    @Test
    fun mapper_convierteFechasEstadoYTipo() = runTest {
        val start = LocalDate.of(2026, 2, 2)
        dao.insert(
            AcademicPeriodEntity("a", "prog", "2026 – I", "quadrimester", start.toEpochDay(), null, "in_progress", 5L, 6L),
        )
        val period = dao.get("a")!!.toDomain()
        assertEquals(PeriodType.QUADRIMESTER, period.periodType)
        assertEquals(AcademicPeriodStatus.IN_PROGRESS, period.status)
        assertEquals(start, period.startDate)
        assertNull(period.endDate)
        assertEquals("La conversión es reversible", dao.get("a"), period.toEntity())
    }

    @Test
    fun mapper_estadoDesconocidoEsUnError() {
        assertThrows(IllegalStateException::class.java) { period("a", status = "pausado").toDomain() }
    }
}
