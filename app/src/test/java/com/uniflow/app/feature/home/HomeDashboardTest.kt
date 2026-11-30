package com.uniflow.app.feature.home

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.dashboard.Dashboard
import com.uniflow.app.domain.usecase.dashboard.DashboardState
import com.uniflow.app.domain.usecase.dashboard.ObserveDashboardUseCase
import com.uniflow.app.domain.usecase.organization.ExamInput
import com.uniflow.app.domain.usecase.organization.OrganizationResult
import com.uniflow.app.domain.usecase.organization.OrganizationState
import com.uniflow.app.domain.usecase.organization.TaskInput
import com.uniflow.app.domain.usecase.period.AcademicPeriodInput
import com.uniflow.app.domain.usecase.period.AcademicPeriodResult
import com.uniflow.app.domain.usecase.profile.ObserveStudentProfileUseCase
import com.uniflow.app.domain.usecase.schedule.ScheduleBlockInput
import com.uniflow.app.domain.usecase.schedule.ScheduleState
import com.uniflow.app.testing.CurriculumTestEnvironment
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate

/** Panel del inicio (#42) con datos reales. Hoy en el entorno: martes 2026-11-24, 12:00. */
@RunWith(AndroidJUnit4::class)
class HomeDashboardTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var calculo: String
    private val today = LocalDate.of(2026, 11, 24)

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.createProfileAndProgram("otro", "Otro programa")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        calculo = env.curricula.getPlacedSubject(env.subject(version, env.period(version, "S1"), "Cálculo"))!!.subject.id
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    private suspend fun <T> Flow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private suspend fun dashboard(predicate: (Dashboard) -> Boolean = { true }): Dashboard =
        (env.observeDashboard().await { it is DashboardState.Ready && predicate(it.dashboard) } as DashboardState.Ready).dashboard

    private suspend fun period(name: String, status: AcademicPeriodStatus, program: String = "prog") =
        (env.createAcademicPeriod(program, AcademicPeriodInput(name, PeriodType.SEMESTER, status = status)) as AcademicPeriodResult.Success).value.id

    private suspend fun block(periodId: String, day: DayOfWeek, start: Int, title: String) =
        env.saveScheduleBlock("prog", periodId, null, ScheduleBlockInput(subjectId = null, title = title, dayOfWeek = day, startMinute = start, endMinute = start + 90))

    private suspend fun task(title: String, date: LocalDate?, program: String = "prog") =
        (env.saveTask(program, null, TaskInput(title, dueDate = date)) as OrganizationResult.Success).value

    @Test
    fun programaNuevo_estaVacio() = runTest {
        val d = dashboard()
        assertNull("Sin período en curso", d.currentPeriodName)
        assertTrue(d.todayClasses.isEmpty())
        assertTrue(d.overdueTasks.isEmpty() && d.upcomingTasks.isEmpty() && d.upcomingExams.isEmpty())
        assertEquals(0, d.otherPendingTasks)
        assertEquals(today, d.today)
    }

    @Test
    fun clasesDeHoy_soloDelPeriodoEnCursoYDelDia() = runTest {
        val futuro = period("2027 – I", AcademicPeriodStatus.PLANNED)
        block(futuro, DayOfWeek.TUESDAY, 600, "Del período futuro")
        assertNull("El período futuro no da clases de hoy", dashboard().currentPeriodName)

        val actual = period("2026 – II", AcademicPeriodStatus.IN_PROGRESS)
        block(actual, DayOfWeek.TUESDAY, 840, "Tarde")
        block(actual, DayOfWeek.TUESDAY, 480, "Mañana")
        block(actual, DayOfWeek.MONDAY, 480, "Lunes")
        val d = dashboard { it.todayClasses.size == 2 }
        assertEquals("2026 – II", d.currentPeriodName)
        assertEquals("Por hora", listOf("Mañana", "Tarde"), d.todayClasses.map { it.name })
    }

    @Test
    fun tareasYExamenes_limitados_yDelProgramaActual() = runTest {
        task("Vencida", today.minusDays(2))
        (1..5).forEach { task("Próxima $it", today.plusDays(it.toLong())) }
        task("Sin fecha", null)
        task("De otro programa", today, program = "otro")
        (1..4).forEach { env.saveExam("prog", null, ExamInput("Examen $it", date = today.plusDays(it.toLong()))) }
        env.saveExam("prog", null, ExamInput("Pasado", date = today.minusDays(1)))

        val d = dashboard { it.upcomingExams.size == 3 && it.upcomingTasks.size == 3 }
        assertEquals(listOf("Vencida"), d.overdueTasks.map { it.task.title })
        assertEquals(listOf("Próxima 1", "Próxima 2", "Próxima 3"), d.upcomingTasks.map { it.task.title })
        assertEquals("2 próximas más y 1 sin fecha", 3, d.otherPendingTasks)
        assertEquals(listOf("Examen 1", "Examen 2", "Examen 3"), d.upcomingExams.map { it.exam.title })
    }

    @Test
    fun construccion_sinProgramaActual_oHorarioDeOtroPrograma() {
        assertEquals(DashboardState.NoActiveProgram, ObserveDashboardUseCase.build(OrganizationState.NoActiveProgram, ScheduleState.NoActiveProgram))
    }

    // ---- ViewModel ----

    private fun TestScope.home(): HomeViewModel {
        val vm = mainDispatcherRule.track(
            HomeViewModel(ObserveStudentProfileUseCase(env.profiles), env.observeActiveProgram, com.uniflow.app.domain.usecase.progress.ObserveProgramProgressUseCase(env.observePlan), env.observeDashboard, env.setTaskDone),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private suspend fun <T> StateFlow<T>.awaitState(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    @Test
    fun inicio_muestraElPanel_yCompletaUnaTarea() = runTest {
        val id = task("Informe", today.plusDays(1))
        val vm = home()
        val state = vm.uiState.awaitState { (it.dashboard as? DashboardState.Ready)?.dashboard?.upcomingTasks?.isNotEmpty() == true }
        assertEquals("Informe", (state.dashboard as DashboardState.Ready).dashboard.upcomingTasks.single().task.title)

        vm.setTaskDone(id, true)
        vm.uiState.awaitState { (it.dashboard as? DashboardState.Ready)?.dashboard?.upcomingTasks?.isEmpty() == true && it.updatingTasks.isEmpty() }
        assertTrue(env.organization.getTask(id)!!.isDone)
        assertTrue(!vm.uiState.value.taskToggleFailed)
    }
}
