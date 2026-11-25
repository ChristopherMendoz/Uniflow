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
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.model.StudentProgram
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
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class SubjectUseCasesTest {

    private lateinit var database: AppDatabase
    private lateinit var curricula: LocalCurriculumRepository
    private lateinit var addSubject: AddSubjectToCurriculumUseCase
    private lateinit var updateSubject: UpdateCurriculumSubjectUseCase
    private lateinit var moveSubject: MoveCurriculumSubjectUseCase
    private lateinit var version: CurriculumVersion
    private lateinit var period1: CurriculumPeriod
    private lateinit var period2: CurriculumPeriod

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
        addSubject = AddSubjectToCurriculumUseCase(curricula, ids)
        updateSubject = UpdateCurriculumSubjectUseCase(curricula)
        moveSubject = MoveCurriculumSubjectUseCase(curricula)

        profiles.createProfile(StudentProfile("perfil", "Ana", now, now))
        programs.createProgram(StudentProgram("prog", "perfil", "Sistemas", StudyMode.DAY, null, ProgramStatus.ACTIVE, null, null, now, now))
        val created = CreateCustomCurriculumUseCase(profiles, programs, curricula, ids, Clock.fixed(now, ZoneOffset.UTC))(
            "prog", "Pensum", version = VersionInput("2024"),
        ) as CurriculumResult.Success
        version = created.value.second
        val addPeriod = AddCurriculumPeriodUseCase(curricula, ids)
        period1 = (addPeriod(version.id, "Semestre 1", PeriodType.SEMESTER) as CurriculumResult.Success).value
        period2 = (addPeriod(version.id, "Semestre 2", PeriodType.SEMESTER) as CurriculumResult.Success).value
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun add(name: String, periodId: String? = period1.id, code: String? = null, credits: Int? = null) =
        addSubject(version.id, periodId, SubjectInput(name, code, credits))

    private fun CurriculumResult<PlacedSubject>.value() = (this as CurriculumResult.Success).value

    @Test
    fun anadir_creaAsignaturaPersonalDelProgramaEnSuPeriodo() = runTest {
        val placed = add("  Programación I  ", code = " INF-101 ", credits = 4).value()

        assertEquals("Programación I", placed.subject.name)
        assertEquals("INF-101", placed.subject.code)
        assertEquals(4, placed.effectiveCredits)
        assertEquals(CurriculumOrigin.CUSTOM, placed.subject.origin)
        assertEquals("prog", placed.subject.ownerProgramId)
        assertEquals(period1.id, placed.placement.curriculumPeriodId)
        assertEquals(listOf(placed), curricula.observePlacedSubjects(version.id).first())
    }

    @Test
    fun sinCodigoNiCreditos_seGuardanComoNull() = runTest {
        val placed = add("Seminario", code = "  ", credits = null).value()
        assertNull(placed.subject.code)
        assertNull(placed.effectiveCredits)
        assertNull(curricula.getPlacedSubject(placed.placement.id)?.subject?.code)
    }

    @Test
    fun validaNombreYCreditos() = runTest {
        assertEquals(
            CurriculumResult.Invalid(setOf(CurriculumValidationError.SUBJECT_NAME_REQUIRED, CurriculumValidationError.CREDITS_INVALID)),
            add(" ", credits = -1),
        )
        assertTrue(add("Práctica", credits = 0) is CurriculumResult.Success)
    }

    @Test
    fun duplicados_codigoEnLaVersionYNombreEnElMismoPeriodo() = runTest {
        add("Programación I", code = "INF-101")

        assertEquals(
            CurriculumResult.Invalid(setOf(CurriculumValidationError.SUBJECT_CODE_DUPLICATE)),
            add("Otra", periodId = period2.id, code = "inf-101"),
        )
        assertEquals(
            CurriculumResult.Invalid(setOf(CurriculumValidationError.SUBJECT_DUPLICATE_IN_PERIOD)),
            add("programación i"),
        )
        // El mismo nombre en otro período sí se permite ("Electiva" de cada semestre).
        assertTrue(add("Programación I", periodId = period2.id) is CurriculumResult.Success)
    }

    @Test
    fun periodoDeOtraVersion_seRechaza() = runTest {
        val other = (CreateCurriculumVersionUseCase(curricula, { "v-otra" }, Clock.systemUTC())(version.curriculumId, VersionInput("2026"))
            as CurriculumResult.Success).value
        val foreignPeriod = (AddCurriculumPeriodUseCase(curricula, { "p-otra" })(other.id, "S1", PeriodType.SEMESTER)
            as CurriculumResult.Success).value

        assertEquals(
            CurriculumResult.Invalid(setOf(CurriculumValidationError.PERIOD_NOT_IN_VERSION)),
            add("Física", periodId = foreignPeriod.id),
        )
    }

    @Test
    fun editar_conservaElPeriodoOriginalYElOrden() = runTest {
        add("Primera")
        val placed = add("Programación I", credits = 4).value()

        val updated = updateSubject(placed.placement.id, SubjectInput("Programación I (2024)", "INF-101", null)).value()

        assertEquals(period1.id, updated.placement.curriculumPeriodId)
        assertEquals(2, updated.placement.displayOrder)
        assertEquals("INF-101", updated.subject.code)
        assertNull("Créditos borrados quedan desconocidos", updated.effectiveCredits)
        assertEquals(updated, curricula.getPlacedSubject(placed.placement.id))
    }

    @Test
    fun mover_esLaUnicaFormaDeCambiarElPeriodoCurricular() = runTest {
        val placed = add("Programación I").value()
        add("Física", periodId = period2.id)

        val moved = moveSubject(placed.placement.id, period2.id)
        assertEquals(period2.id, (moved as CurriculumResult.Success).value.curriculumPeriodId)
        assertEquals(2, moved.value.displayOrder)

        // No puede llevarse a un período donde ya hay una con el mismo nombre.
        add("Química")
        val quimica2 = add("Química", periodId = period2.id).value()
        assertEquals(
            CurriculumResult.Invalid(setOf(CurriculumValidationError.SUBJECT_DUPLICATE_IN_PERIOD)),
            moveSubject(quimica2.placement.id, period1.id),
        )
    }

    @Test
    fun pensumDelCatalogo_noAdmiteAsignaturasNuevas() = runTest {
        database.curriculumDao().insertCurriculumWithVersion(
            CurriculumEntity("cat", "catalog", null, null, "Oficial", null, "verified", null, 1L, 1L),
            CurriculumVersionEntity("cat-v", "cat", "2020", null, null, "active", null, 1L, 1L),
        )
        assertEquals(CurriculumResult.NotEditable, addSubject("cat-v", null, SubjectInput("X")))
        assertTrue(curricula.observePlacedSubjects("cat-v").first().isEmpty())
        assertEquals(CurriculumResult.NotFound, addSubject("no-existe", null, SubjectInput("X")))
    }
}
