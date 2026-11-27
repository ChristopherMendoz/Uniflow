package com.uniflow.app.feature.records

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.AttemptStatus.FAILED
import com.uniflow.app.domain.model.AttemptStatus.IN_PROGRESS
import com.uniflow.app.domain.model.AttemptStatus.PASSED
import com.uniflow.app.domain.model.AttemptStatus.WITHDRAWN
import com.uniflow.app.domain.model.CourseAttempt
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.period.AcademicPeriodInput
import com.uniflow.app.domain.usecase.period.AcademicPeriodResult
import com.uniflow.app.domain.usecase.record.AcademicRecordResult
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.feature.curriculum.navigation.CurriculumSubjectRoute
import com.uniflow.app.feature.curriculum.plan.toUi
import com.uniflow.app.feature.curriculum.subject.RegisterBlock
import com.uniflow.app.feature.curriculum.subject.SubjectDetailUiState
import com.uniflow.app.feature.curriculum.subject.SubjectDetailViewModel
import com.uniflow.app.feature.records.form.AttemptFormLoad
import com.uniflow.app.feature.records.form.AttemptFormViewModel
import com.uniflow.app.feature.records.navigation.AttemptFormRoute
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

@RunWith(AndroidJUnit4::class)
class AttemptViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var placement: String
    private lateinit var subject: String

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("prog2", name = "Otra carrera")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        placement = env.subject(version, env.period(version, "Semestre 1"), "Programación")
        subject = env.curricula.getPlacedSubject(placement)!!.subject.id
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private suspend fun period(name: String, status: AcademicPeriodStatus = AcademicPeriodStatus.PLANNED, program: String = "prog"): String =
        (env.createAcademicPeriod(program, AcademicPeriodInput(name, PeriodType.SEMESTER, status = status)) as AcademicPeriodResult.Success).value.id

    private suspend fun register(status: AttemptStatus, periodId: String? = null): CourseAttempt =
        (env.registerAttempt("prog", subject, AttemptInput(periodId, status)) as AcademicRecordResult.Success).value

    // ---- Detalle con historial ----

    private fun TestScope.detail(): SubjectDetailViewModel {
        val vm = mainDispatcherRule.track(SubjectDetailViewModel(
            env.subjectDetail,
            env.observeAcademicHistory,
            env.observeProgramPeriods,
            env.observeTransfer,
            SavedStateHandle(mapOf(CurriculumSubjectRoute.ARG_ID to placement)),
        ))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private suspend fun SubjectDetailViewModel.content(predicate: (SubjectDetailUiState.Content) -> Boolean = { true }) =
        uiState.await { it is SubjectDetailUiState.Content && predicate(it) } as SubjectDetailUiState.Content

    @Test
    fun detalle_pendiente_yLuegoMuestraLosIntentosAlRegistrarlos() = runTest {
        val vm = detail()
        val pending = vm.content()
        assertNull(pending.history.currentStatus)
        assertTrue(pending.history.attempts.isEmpty())
        assertNull(pending.history.registerBlock)
        assertEquals("prog", pending.detail.programId)

        val p1 = period("2025 – II")
        register(FAILED, p1)
        register(IN_PROGRESS)

        val content = vm.content { it.history.attempts.size == 2 }
        assertEquals(IN_PROGRESS, content.history.currentStatus)
        assertEquals(listOf(1, 2), content.history.attempts.map { it.attemptNumber })
        assertEquals(listOf("2025 – II", null), content.history.attempts.map { it.periodName })
        assertEquals(RegisterBlock.IN_PROGRESS, content.history.registerBlock)
        assertEquals("El período curricular original se conserva", "Semestre 1", content.detail.period?.name)
    }

    @Test
    fun detalle_aprobada_bloqueaNuevosIntentos() = runTest {
        register(PASSED)
        assertEquals(RegisterBlock.APPROVED, detail().content { it.history.currentStatus == PASSED }.history.registerBlock)
    }

    @Test
    fun plan_muestraElEstadoSoloDeLasCursadas() = runTest {
        register(FAILED)
        val plan = env.observePlan().await { (it as? CurriculumPlanState.Ready)?.plan?.recordStatusBySubject?.isNotEmpty() == true }
        val row = (plan as CurriculumPlanState.Ready).plan.toUi().sections.single().subjects.single()
        assertEquals(FAILED, row.status)
    }

    // ---- Formulario ----

    private fun form(attemptId: String? = null, program: String = "prog", subjectId: String = subject) = mainDispatcherRule.track(AttemptFormViewModel(
        env.getAttemptContext,
        env.registerAttempt,
        env.updateAttempt,
        env.deleteLastAttempt,
        SavedStateHandle(
            mapOf(
                AttemptFormRoute.ARG_PROGRAM_ID to program,
                AttemptFormRoute.ARG_SUBJECT_ID to subjectId,
                AttemptFormRoute.ARG_ATTEMPT_ID to attemptId,
            ),
        ),
    ))

    private suspend fun AttemptFormViewModel.ready() = uiState.await { it.load != AttemptFormLoad.LOADING }

    @Test
    fun formularioNuevo_proponeEnCursoEnElPeriodoActual_yRegistra() = runTest {
        period("2025 – II", AcademicPeriodStatus.CLOSED)
        val current = period("2026 – I", AcademicPeriodStatus.IN_PROGRESS)
        val vm = form()

        val state = vm.ready()
        assertEquals(AttemptFormLoad.READY, state.load)
        assertEquals("Programación", state.subjectName)
        assertEquals(1, state.attemptNumber)
        assertEquals(IN_PROGRESS, state.fields.status)
        assertEquals(current, state.fields.periodId)
        assertEquals(AttemptStatus.entries, state.statusOptions)
        assertFalse(state.canDelete)

        vm.onStatusChange(PASSED)
        vm.onNotesChange("  Por suficiencia ")
        vm.onSave()
        vm.uiState.await { it.finished }

        val attempt = env.records.getHistory("prog", subject)!!.attempts.single()
        assertEquals(PASSED, attempt.status)
        assertEquals(current, attempt.academicPeriodId)
        assertEquals("Por suficiencia", attempt.notes)
    }

    @Test
    fun formularioNuevo_noOfrecePeriodosYaUsados_niSeAbreSiHayUnoEnCurso() = runTest {
        val used = period("2025 – II")
        val free = period("2026 – I")
        register(FAILED, used)
        assertEquals(listOf(free), form().ready().periodOptions.map { it.id })

        register(IN_PROGRESS, free)
        assertEquals(AttemptFormLoad.BLOCKED, form().ready().load)
    }

    @Test
    fun corregirIntentoAnterior_soloReprobadoORetirado_ySinEliminar() = runTest {
        val first = register(FAILED)
        register(IN_PROGRESS)

        val state = form(first.id).ready()
        assertEquals(listOf(FAILED, WITHDRAWN), state.statusOptions)
        assertFalse(state.canDelete)
        assertEquals(1, state.attemptNumber)
    }

    @Test
    fun corregirElUltimo_registraSuResultado_yEliminarloVuelveAlAnterior() = runTest {
        register(FAILED)
        val last = register(IN_PROGRESS)

        val vm = form(last.id)
        assertTrue(vm.ready().canDelete)
        vm.onStatusChange(PASSED)
        vm.onSave()
        vm.uiState.await { it.finished }
        assertEquals(PASSED, env.records.getHistory("prog", subject)!!.record.currentStatus)

        val deleting = form(last.id)
        deleting.ready()
        deleting.onDelete()
        deleting.uiState.await { it.finished }
        val history = env.records.getHistory("prog", subject)!!
        assertEquals(1, history.attempts.size)
        assertEquals(FAILED, history.record.currentStatus)
    }

    @Test
    fun formulario_intentoDeOtroProgramaOInexistente_noSeEncuentra() = runTest {
        val attempt = register(FAILED)
        assertEquals(AttemptFormLoad.NOT_FOUND, form(attempt.id, program = "prog2").ready().load)
        assertEquals(AttemptFormLoad.NOT_FOUND, form("no-existe").ready().load)
        assertEquals(AttemptFormLoad.NOT_FOUND, form(subjectId = "no-existe").ready().load)
    }

    @Test
    fun formulario_restauraLoElegidoTrasRecrearElProceso() = runTest {
        val handle = SavedStateHandle(mapOf(AttemptFormRoute.ARG_PROGRAM_ID to "prog", AttemptFormRoute.ARG_SUBJECT_ID to subject))
        val first = mainDispatcherRule.track(AttemptFormViewModel(env.getAttemptContext, env.registerAttempt, env.updateAttempt, env.deleteLastAttempt, handle))
        first.ready()
        first.onStatusChange(WITHDRAWN)
        first.onNotesChange("Viaje")

        val restored = mainDispatcherRule.track(AttemptFormViewModel(env.getAttemptContext, env.registerAttempt, env.updateAttempt, env.deleteLastAttempt, handle))
        val state = restored.ready()
        assertEquals(WITHDRAWN, state.fields.status)
        assertEquals("Viaje", state.fields.notes)
        assertTrue(state.hasUnsavedChanges)
    }
}
