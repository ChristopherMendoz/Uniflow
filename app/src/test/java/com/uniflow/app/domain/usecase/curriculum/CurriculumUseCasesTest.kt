package com.uniflow.app.domain.usecase.curriculum

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.data.repository.LocalCurriculumRepository
import com.uniflow.app.data.repository.LocalStudentProfileRepository
import com.uniflow.app.data.repository.LocalStudentProgramRepository
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudyMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Casos de uso sobre Room real (en memoria) para cubrir también transacciones y restricciones. */
@RunWith(AndroidJUnit4::class)
class CurriculumUseCasesTest {

    private lateinit var database: AppDatabase
    private lateinit var curricula: LocalCurriculumRepository
    private lateinit var createCurriculum: CreateCustomCurriculumUseCase
    private lateinit var createVersion: CreateCurriculumVersionUseCase
    private lateinit var addPeriod: AddCurriculumPeriodUseCase
    private lateinit var updatePeriod: UpdateCurriculumPeriodUseCase

    private val now = Instant.parse("2026-11-24T12:00:00Z")
    private var nextId = 0

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .build()
        val io = Dispatchers.Unconfined
        val profiles = LocalStudentProfileRepository(database.studentProfileDao(), io)
        val programs = LocalStudentProgramRepository(database.studentProgramDao(), io)
        curricula = LocalCurriculumRepository(database.curriculumDao(), io)
        val ids = { "id-${++nextId}" }
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        createCurriculum = CreateCustomCurriculumUseCase(profiles, programs, curricula, ids, clock)
        createVersion = CreateCurriculumVersionUseCase(curricula, ids, clock)
        addPeriod = AddCurriculumPeriodUseCase(curricula, ids)
        updatePeriod = UpdateCurriculumPeriodUseCase(curricula)

        profiles.createProfile(StudentProfile("perfil", "Ana", now, now))
        programs.createProgram(
            StudentProgram("prog", "perfil", "Sistemas", StudyMode.DAY, null, ProgramStatus.ACTIVE, null, null, now, now),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun createdCurriculum() =
        (createCurriculum("prog", "  Mi pensum  ", version = VersionInput("2024")) as CurriculumResult.Success).value

    @Test
    fun crearPensumPersonal_conSuPrimeraVersion() = runTest {
        val (curriculum, version) = createdCurriculum()

        assertEquals(CurriculumOrigin.CUSTOM, curriculum.origin)
        assertEquals("prog", curriculum.ownerProgramId)
        assertEquals("Mi pensum", curriculum.name)
        assertEquals(curriculum.id, version.curriculumId)
        assertEquals(listOf(curriculum), curricula.observeCustomCurricula("prog").first())
        assertEquals(listOf(version), curricula.observeVersions(curriculum.id).first())
    }

    @Test
    fun crearPensum_validaNombreEtiquetaYVigencia() = runTest {
        val result = createCurriculum(
            "prog", " ", version = VersionInput(" ", LocalDate.of(2026, 1, 1), LocalDate.of(2025, 1, 1)),
        )
        assertEquals(
            CurriculumResult.Invalid(
                setOf(
                    CurriculumValidationError.NAME_REQUIRED,
                    CurriculumValidationError.VERSION_LABEL_REQUIRED,
                    CurriculumValidationError.EFFECTIVE_RANGE_INVALID,
                ),
            ),
            result,
        )
        assertTrue(curricula.observeCustomCurricula("prog").first().isEmpty())
    }

    @Test
    fun crearPensum_paraUnProgramaInexistente_noGuardaNada() = runTest {
        assertEquals(CurriculumResult.NotFound, createCurriculum("otro", "X", version = VersionInput("1")))
    }

    @Test
    fun nuevaVersion_noRepiteEtiqueta() = runTest {
        val (curriculum, _) = createdCurriculum()

        assertTrue(createVersion(curriculum.id, VersionInput("2026")) is CurriculumResult.Success)
        assertEquals(
            CurriculumResult.Invalid(setOf(CurriculumValidationError.VERSION_LABEL_DUPLICATE)),
            createVersion(curriculum.id, VersionInput(" 2024 ")),
        )
        assertEquals(listOf("2024", "2026"), curricula.observeVersions(curriculum.id).first().map { it.versionLabel })
    }

    @Test
    fun periodos_noSemestrales_seAnadenEnOrdenYSeRenombran() = runTest {
        val (_, version) = createdCurriculum()

        val first = (addPeriod(version.id, "Cuatrimestre 1", PeriodType.QUADRIMESTER) as CurriculumResult.Success).value
        addPeriod(version.id, "Año 2", PeriodType.YEAR)
        addPeriod(version.id, "Bloque final", PeriodType.BLOCK)

        assertEquals(listOf(1, 2, 3), curricula.observePeriods(version.id).first().map { it.sequence })
        val renamed = updatePeriod(first.id, " Primer cuatrimestre ", PeriodType.QUADRIMESTER)
        assertEquals("Primer cuatrimestre", (renamed as CurriculumResult.Success).value.name)
        assertEquals(1, renamed.value.sequence)
        assertEquals(
            CurriculumResult.Invalid(setOf(CurriculumValidationError.PERIOD_NAME_REQUIRED)),
            addPeriod(version.id, "  ", PeriodType.SEMESTER),
        )
    }

    @Test
    fun pensumDelCatalogo_noSePuedeModificar() = runTest {
        database.curriculumDao().insertCurriculumWithVersion(
            CurriculumEntity("cat", "catalog", null, null, "Oficial", null, "verified", null, 1L, 1L),
            CurriculumVersionEntity("cat-v", "cat", "2020", null, null, "active", "r1", 1L, 1L),
        )

        assertEquals(CurriculumResult.NotEditable, createVersion("cat", VersionInput("2026")))
        assertEquals(CurriculumResult.NotEditable, addPeriod("cat-v", "Semestre 1", PeriodType.SEMESTER))
        assertTrue(curricula.observePeriods("cat-v").first().isEmpty())
        assertEquals(listOf("2020"), curricula.observeVersions("cat").first().map { it.versionLabel })
    }

    @Test
    fun versionOPeriodoInexistente_devuelveNotFound() = runTest {
        assertEquals(CurriculumResult.NotFound, addPeriod("no-existe", "X", PeriodType.SEMESTER))
        assertEquals(CurriculumResult.NotFound, updatePeriod("no-existe", "X", PeriodType.SEMESTER))
        assertNull(curricula.getPeriod("no-existe"))
    }
}
