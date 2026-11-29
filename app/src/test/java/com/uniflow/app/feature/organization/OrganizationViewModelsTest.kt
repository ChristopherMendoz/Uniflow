package com.uniflow.app.feature.organization

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.TaskPriority
import com.uniflow.app.domain.model.TaskStatus
import com.uniflow.app.domain.usecase.organization.ExamInput
import com.uniflow.app.domain.usecase.organization.OrganizationResult
import com.uniflow.app.domain.usecase.organization.TaskInput
import com.uniflow.app.feature.organization.form.OrganizationFormLoad
import com.uniflow.app.feature.organization.form.OrganizationFormViewModel
import com.uniflow.app.feature.organization.form.OrganizationKind
import com.uniflow.app.feature.organization.navigation.OrganizationFormRoute
import com.uniflow.app.testing.CurriculumTestEnvironment
import com.uniflow.app.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class OrganizationViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var calculo: String
    private val today = LocalDate.of(2026, 11, 24)

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        calculo = env.curricula.getPlacedSubject(env.subject(version, env.period(version, "S1"), "Cálculo"))!!.subject.id
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    /** Room emite desde sus hilos: se espera con límite al primer valor que cumpla [predicate]. */
    private suspend fun <T> StateFlow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    // ---- Lista ----

    private fun TestScope.list(handle: SavedStateHandle = SavedStateHandle()): OrganizationViewModel {
        val vm = mainDispatcherRule.track(OrganizationViewModel(env.observeOrganization, env.setTaskDone, handle))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun lista_marcaComoCompletada_yRecuerdaLaPestana() = runTest {
        val id = (env.saveTask("prog", null, TaskInput("Informe", dueDate = today.minusDays(1))) as OrganizationResult.Success).value
        val handle = SavedStateHandle()
        val vm = list(handle)
        val content = vm.uiState.await { it is OrganizationUiState.Content && it.overview.overdueTasks.isNotEmpty() } as OrganizationUiState.Content
        assertTrue(content.overview.overdueTasks.single().overdue)

        vm.setDone(id, true)
        val done = vm.uiState.await { (it as? OrganizationUiState.Content)?.overview?.doneTasks?.isNotEmpty() == true } as OrganizationUiState.Content
        assertTrue(done.overview.overdueTasks.isEmpty())
        assertFalse(vm.viewState.value.toggleFailed)

        vm.selectTab(OrganizationTab.EXAMS)
        assertEquals(OrganizationTab.EXAMS, mainDispatcherRule.track(OrganizationViewModel(env.observeOrganization, env.setTaskDone, handle)).viewState.value.tab)
    }

    @Test
    fun lista_sinProgramaActual() = runTest {
        env.preferences.setActiveProgramId(null)
        assertEquals(OrganizationUiState.NoActiveProgram, list().uiState.await { it == OrganizationUiState.NoActiveProgram })
    }

    // ---- Formulario ----

    private fun form(kind: OrganizationKind, itemId: String? = null) = mainDispatcherRule.track(
        OrganizationFormViewModel(
            env.getOrganizationSubjects, env.getTask, env.getExam, env.saveTask, env.saveExam, env.deleteTask, env.deleteExam,
            env.observeRemindersEnabled, env.clock, java.time.ZoneOffset.UTC,
            SavedStateHandle(
                mapOf(
                    OrganizationFormRoute.ARG_PROGRAM_ID to "prog",
                    OrganizationFormRoute.ARG_KIND to kind.name,
                    OrganizationFormRoute.ARG_ITEM_ID to itemId,
                ),
            ),
        ),
    )

    private suspend fun OrganizationFormViewModel.ready() = uiState.await { it.load != OrganizationFormLoad.LOADING }

    @Test
    fun formularioTarea_creaConAsignaturaFechaYHora() = runTest {
        val vm = form(OrganizationKind.TASK)
        val ready = vm.ready()
        assertEquals(listOf("Cálculo"), ready.subjects.map { it.name })
        assertEquals(TaskPriority.MEDIUM, ready.fields.priority)

        vm.onSave()
        assertTrue(vm.uiState.await { !it.isSaving && it.titleRequired }.titleRequired)

        vm.onTitleChange("Informe")
        vm.onSubjectChange(calculo)
        vm.onTimeChange(600)
        assertNull("Sin fecha no hay hora", vm.uiState.value.fields.minute)
        vm.onDateChange(today)
        vm.onTimeChange(23 * 60 + 59)
        vm.onPriorityChange(TaskPriority.HIGH)
        vm.onSave()
        vm.uiState.await { it.finished }

        val task = (env.observeOrganization().first() as com.uniflow.app.domain.usecase.organization.OrganizationState.Ready).overview.upcomingTasks.single().task
        assertEquals(calculo, task.subjectId)
        assertEquals(23 * 60 + 59, task.dueMinute)
        assertEquals(TaskPriority.HIGH, task.priority)
        assertEquals(TaskStatus.PENDING, task.status)
    }

    @Test
    fun formularioTarea_quitarLaFechaQuitaLaHora() = runTest {
        val vm = form(OrganizationKind.TASK)
        vm.ready()
        vm.onDateChange(today)
        vm.onTimeChange(480)
        vm.onDateChange(null)
        assertNull(vm.uiState.value.fields.minute)
    }

    @Test
    fun formulario_recordatorio_seQuitaSinFecha_yAvisaSiYaPaso() = runTest {
        val vm = form(OrganizationKind.TASK)
        vm.ready()
        vm.onReminderChange(com.uniflow.app.domain.model.ReminderOffset.AT_TIME)
        assertNull("Sin fecha no hay recordatorio", vm.uiState.value.fields.reminder)

        vm.onDateChange(today)
        vm.onReminderChange(com.uniflow.app.domain.model.ReminderOffset.AT_TIME)
        assertTrue("Hoy a las 8:00 ya pasó", vm.uiState.value.reminderInPast)
        vm.onDateChange(today.plusDays(1))
        assertFalse(vm.uiState.value.reminderInPast)
        assertEquals(java.time.LocalDateTime.of(2026, 11, 25, 8, 0), vm.uiState.value.fields.reminderAt)

        vm.onDateChange(null)
        assertNull(vm.uiState.value.fields.reminder)
    }

    @Test
    fun formularioExamen_editaYElimina() = runTest {
        val id = (env.saveExam("prog", null, ExamInput("Parcial", date = today, location = "Aula 1")) as OrganizationResult.Success).value
        val vm = form(OrganizationKind.EXAM, id)
        val ready = vm.ready()
        assertTrue(ready.isEdit)
        assertEquals("Aula 1", ready.fields.location)
        assertFalse(ready.hasUnsavedChanges)

        vm.onLocationChange("Aula 5")
        vm.onDetailsChange("Temas 1 a 4")
        vm.onSave()
        vm.uiState.await { it.finished }
        val saved = env.getExam("prog", id)!!
        assertEquals("Aula 5", saved.location)
        assertEquals("Temas 1 a 4", saved.notes)

        val again = form(OrganizationKind.EXAM, id)
        again.ready()
        again.onDelete()
        again.uiState.await { it.finished }
        assertNull(env.getExam("prog", id))
    }

    @Test
    fun formulario_elementoInexistente_esError() = runTest {
        assertEquals(OrganizationFormLoad.ERROR, form(OrganizationKind.TASK, "no-existe").ready().load)
    }
}
