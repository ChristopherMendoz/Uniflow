package com.uniflow.app.feature.records

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.AttemptStatus.FAILED
import com.uniflow.app.domain.model.AttemptStatus.IN_PROGRESS
import com.uniflow.app.domain.model.AttemptStatus.PASSED
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.period.AcademicPeriodInput
import com.uniflow.app.domain.usecase.period.AcademicPeriodResult
import com.uniflow.app.domain.usecase.record.AcademicRecordResult
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.domain.usecase.record.AttemptValidationError
import com.uniflow.app.domain.usecase.record.BulkAttemptResult
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanUiState
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanViewModel
import com.uniflow.app.testing.CurriculumTestEnvironment
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Registro del mismo resultado en varias asignaturas a la vez (caso de uso y modo de selección del plan). */
@RunWith(AndroidJUnit4::class)
class BulkAttemptsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var env: CurriculumTestEnvironment

    /** Ubicaciones (para la UI) y asignaturas (para el historial) del pensum de prueba. */
    private val placements = mutableMapOf<String, String>()
    private val subjects = mutableMapOf<String, String>()

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("prog2", name = "Otra carrera")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        val s1 = env.period(version, "Semestre 1")
        val s2 = env.period(version, "Semestre 2")
        listOf("Matemática" to s1, "Física" to s1, "Química" to s1, "Programación" to s2).forEach { (name, period) ->
            val placement = env.subject(version, period, name)
            placements[name] = placement
            subjects[name] = env.curricula.getPlacedSubject(placement)!!.subject.id
        }
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private suspend fun period(name: String, program: String = "prog"): String =
        (env.createAcademicPeriod(program, AcademicPeriodInput(name, PeriodType.SEMESTER, status = AcademicPeriodStatus.CLOSED)) as AcademicPeriodResult.Success).value.id

    private suspend fun register(name: String, status: AttemptStatus, periodId: String? = null) =
        check(env.registerAttempt("prog", subjects.getValue(name), AttemptInput(periodId, status)) is AcademicRecordResult.Success)

    private suspend fun status(name: String) = env.records.getHistory("prog", subjects.getValue(name))?.record?.currentStatus

    // ---- Caso de uso ----

    @Test
    fun casoDeUso_registraLasValidas_yOmiteLasQueNoProceden() = runTest {
        val p = period("2023 – I")
        register("Física", IN_PROGRESS)
        register("Química", FAILED, p)
        register("Programación", PASSED)

        val result = env.registerAttemptsInBulk(
            "prog",
            listOf("Matemática", "Física", "Química", "Programación").map(subjects::getValue) + "no-existe",
            AttemptInput(p, PASSED),
        )

        assertEquals(
            AcademicRecordResult.Success(
                BulkAttemptResult(
                    registered = listOf(subjects.getValue("Matemática")),
                    skippedInProgress = listOf(subjects.getValue("Física")),
                    skippedApproved = listOf(subjects.getValue("Programación")),
                    skippedPeriodUsed = listOf(subjects.getValue("Química")),
                    skippedOther = listOf("no-existe"),
                ),
            ),
            result,
        )
        assertEquals(PASSED, status("Matemática"))
        assertEquals("La omitida en curso no cambia", IN_PROGRESS, status("Física"))
        assertEquals(FAILED, status("Química"))
    }

    @Test
    fun casoDeUso_sinPeriodo_registraVariasDeAnosAnteriores() = runTest {
        register("Química", FAILED)
        val result = env.registerAttemptsInBulk("prog", listOf("Matemática", "Química").map(subjects::getValue), AttemptInput(null, PASSED))

        assertEquals(2, (result as AcademicRecordResult.Success).value.registered.size)
        assertEquals(PASSED, status("Matemática"))
        // Química: el intento reprobado se conserva y el aprobado es el segundo.
        val history = env.records.getHistory("prog", subjects.getValue("Química"))!!
        assertEquals(listOf(FAILED, PASSED), history.attempts.map { it.status })
    }

    @Test
    fun casoDeUso_periodoDeOtroPrograma_noRegistraNinguna() = runTest {
        val foreign = period("2023 – I", program = "prog2")
        val result = env.registerAttemptsInBulk("prog", subjects.values.toList(), AttemptInput(foreign, PASSED))

        assertEquals(AcademicRecordResult.Invalid(setOf(AttemptValidationError.PERIOD_NOT_IN_PROGRAM)), result)
        assertTrue(subjects.keys.all { status(it) == null })
    }

    // ---- Modo de selección del plan ----

    private fun TestScope.planVm(): CurriculumPlanViewModel {
        val vm = mainDispatcherRule.track(CurriculumPlanViewModel(env.observePlan, env.createAndAdopt, env.observeProgramPeriods, env.registerAttemptsInBulk, env.catalogAvailability))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun seleccion_porPeriodo_omiteAprobadas_yRegistraConResumen() = runTest {
        register("Química", PASSED)
        register("Física", IN_PROGRESS)
        val vm = planVm()
        vm.uiState.await { it is CurriculumPlanUiState.Content && it.plan.sections.flatMap { s -> s.subjects }.any { r -> r.status == IN_PROGRESS } }

        vm.startSelection()
        vm.toggleSection(0) // Semestre 1: Matemática y Física; Química ya está aprobada.
        assertEquals(setOf("Matemática", "Física").map(placements::getValue).toSet(), vm.selection.value.selected)

        vm.toggleSubject(placements.getValue("Química"))
        assertFalse("Una aprobada no se puede seleccionar", placements.getValue("Química") in vm.selection.value.selected)

        vm.openResultForm()
        val form = vm.selection.await { it.form != null }.form!!
        assertEquals(PASSED, form.status)
        assertNull(form.periodId)

        vm.applyBulkResult()
        val summary = vm.selection.await { it.summary != null }
        assertFalse(summary.isActive)
        assertEquals(1, summary.summary!!.registered)
        assertEquals(listOf("Física"), summary.summary!!.skippedInProgress)
        assertEquals(PASSED, status("Matemática"))

        vm.dismissSummary()
        assertNull(vm.selection.value.summary)
    }

    @Test
    fun seleccion_conPeriodoYResultadoElegidos_yQuitarPeriodo() = runTest {
        val p = period("2024 – II")
        val vm = planVm()
        vm.uiState.await { it is CurriculumPlanUiState.Content }

        vm.startSelection()
        vm.toggleSection(0)
        vm.toggleSection(0)
        assertTrue("Pulsar dos veces quita el período", vm.selection.value.selected.isEmpty())

        vm.toggleSubject(placements.getValue("Programación"))
        vm.openResultForm()
        assertEquals(listOf(p), vm.selection.await { it.form != null }.form!!.periodOptions.map { it.id })
        vm.onBulkStatusChange(FAILED)
        vm.onBulkPeriodChange(p)
        vm.applyBulkResult()
        vm.selection.await { it.summary != null }

        val attempt = env.records.getHistory("prog", subjects.getValue("Programación"))!!.attempts.single()
        assertEquals(FAILED, attempt.status)
        assertEquals(p, attempt.academicPeriodId)
    }

    @Test
    fun seleccion_cancelarLimpia() = runTest {
        val vm = planVm()
        vm.uiState.await { it is CurriculumPlanUiState.Content }
        vm.startSelection()
        vm.toggleSubject(placements.getValue("Matemática"))
        vm.cancelSelection()
        assertFalse(vm.selection.value.isActive)
        assertTrue(vm.selection.value.selected.isEmpty())
    }
}
