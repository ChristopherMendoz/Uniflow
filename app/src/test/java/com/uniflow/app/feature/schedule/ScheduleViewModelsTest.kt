package com.uniflow.app.feature.schedule

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.ScheduleStatus
import com.uniflow.app.domain.usecase.period.AcademicPeriodInput
import com.uniflow.app.domain.usecase.period.AcademicPeriodResult
import com.uniflow.app.domain.usecase.schedule.ScheduleBlockInput
import com.uniflow.app.domain.usecase.schedule.ScheduleResult
import com.uniflow.app.feature.schedule.form.BlockFormLoad
import com.uniflow.app.feature.schedule.form.BlockKind
import com.uniflow.app.feature.schedule.form.ScheduleBlockFormViewModel
import com.uniflow.app.feature.schedule.navigation.ScheduleBlockFormRoute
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
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
class ScheduleViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var calculo: String
    private lateinit var current: String
    private lateinit var next: String

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram("prog")
        env.selectProgram("prog")
        val version = env.adoptEmptyCurriculum("prog")
        val s1 = env.period(version, "Semestre 1")
        calculo = env.curricula.getPlacedSubject(env.subject(version, s1, "Cálculo"))!!.subject.id
        current = period("2026 – I", AcademicPeriodStatus.IN_PROGRESS)
        next = period("2026 – II", AcademicPeriodStatus.PLANNED)
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    private suspend fun period(name: String, status: AcademicPeriodStatus) =
        (env.createAcademicPeriod("prog", AcademicPeriodInput(name, PeriodType.SEMESTER, status = status)) as AcademicPeriodResult.Success).value.id

    /** Room emite desde sus hilos: se espera con límite al primer valor que cumpla [predicate]. */
    private suspend fun <T> StateFlow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private suspend fun block(start: Int, end: Int, title: String? = null, periodId: String = current, day: DayOfWeek = DayOfWeek.MONDAY): String {
        val input = ScheduleBlockInput(subjectId = if (title == null) calculo else null, title = title.orEmpty(), dayOfWeek = day, startMinute = start, endMinute = end)
        return (env.saveScheduleBlock("prog", periodId, null, input) as ScheduleResult.Success).value
    }

    // ---- Horario ----

    private fun TestScope.schedule(handle: SavedStateHandle = SavedStateHandle()): ScheduleViewModel {
        val vm = mainDispatcherRule.track(ScheduleViewModel(env.observeSchedule, env.setScheduleStatus, handle, env.clock))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun horario_muestraElPeriodoEnCurso_yCambiaDePeriodo() = runTest {
        block(480, 600)
        val vm = schedule()
        val content = vm.uiState.await { it is ScheduleUiState.Content && it.overview.entries.isNotEmpty() } as ScheduleUiState.Content
        assertEquals(current, content.overview.period.id)

        vm.selectPeriod(next)
        val other = vm.uiState.await { it is ScheduleUiState.Content && it.overview.period.id == next } as ScheduleUiState.Content
        assertTrue("El período siguiente aún no tiene bloques", other.overview.entries.isEmpty())
        assertNull(other.overview.schedule)
    }

    @Test
    fun horario_marcaConfirmado_yRecuerdaLaVistaYElDia() = runTest {
        val handle = SavedStateHandle()
        val vm = schedule(handle)
        vm.uiState.await { it is ScheduleUiState.Content }
        vm.setStatus(ScheduleStatus.CONFIRMED)
        vm.uiState.await { (it as? ScheduleUiState.Content)?.overview?.status == ScheduleStatus.CONFIRMED }
        assertFalse(vm.viewState.value.statusFailed)

        vm.selectView(ScheduleView.DAY)
        vm.selectDay(DayOfWeek.THURSDAY)
        val restored = mainDispatcherRule.track(ScheduleViewModel(env.observeSchedule, env.setScheduleStatus, handle, env.clock))
        assertEquals(ScheduleView.DAY, restored.viewState.value.view)
        assertEquals(DayOfWeek.THURSDAY, restored.viewState.value.day)
    }

    @Test
    fun horario_sinPeriodos_loIndica() = runTest {
        env.createProfileAndProgram("vacio", "Sin períodos")
        env.selectProgram("vacio")
        assertEquals(ScheduleUiState.NoPeriods, schedule().uiState.await { it == ScheduleUiState.NoPeriods })
    }

    @Test
    fun horario_sinProgramaActual_loIndica() = runTest {
        env.preferences.setActiveProgramId(null)
        assertEquals(ScheduleUiState.NoActiveProgram, schedule().uiState.await { it == ScheduleUiState.NoActiveProgram })
    }

    // ---- Formulario ----

    private fun form(blockId: String? = null, day: Int? = null, periodId: String = current) = mainDispatcherRule.track(
        ScheduleBlockFormViewModel(
            env.getScheduleBlockForm,
            env.saveScheduleBlock,
            env.deleteScheduleBlock,
            SavedStateHandle(
                mapOf(
                    ScheduleBlockFormRoute.ARG_PROGRAM_ID to "prog",
                    ScheduleBlockFormRoute.ARG_PERIOD_ID to periodId,
                    ScheduleBlockFormRoute.ARG_BLOCK_ID to blockId,
                    ScheduleBlockFormRoute.ARG_DAY to day,
                ),
            ),
        ),
    )

    private suspend fun ScheduleBlockFormViewModel.ready() = uiState.await { it.load != BlockFormLoad.LOADING }

    @Test
    fun formulario_avisaDelChoque_yGuardaIgual() = runTest {
        block(480, 600, title = "Trabajo")
        val vm = form(day = DayOfWeek.MONDAY.value)
        val ready = vm.ready()
        assertEquals(BlockFormLoad.READY, ready.load)
        assertEquals(DayOfWeek.MONDAY, ready.fields.day)
        assertEquals("08:00–10:00 por defecto: ya choca", 1, ready.conflicts.size)

        vm.onDayChange(DayOfWeek.TUESDAY)
        assertTrue(vm.uiState.value.conflicts.isEmpty())
        vm.onDayChange(DayOfWeek.MONDAY)
        vm.onStartChange(540)
        assertEquals("Conserva la duración", 660, vm.uiState.value.fields.endMinute)
        assertEquals("Trabajo", vm.uiState.value.conflicts.single().name)

        vm.onSave()
        assertTrue("Sin asignatura elegida", vm.uiState.value.subjectRequired)
        vm.onSubjectChange(calculo)
        vm.onSave()
        vm.uiState.await { it.finished }
        assertEquals(2, env.countScheduleBlocks(current))
    }

    @Test
    fun formulario_actividadSinNombre_yHorasInvalidas() = runTest {
        val vm = form()
        vm.ready()
        vm.onKindChange(BlockKind.ACTIVITY)
        vm.onEndChange(480)
        vm.onSave()
        val state = vm.uiState.await { !it.isSaving && (it.nameRequired || it.invalidTime) }
        assertTrue(state.nameRequired)
        assertTrue(state.invalidTime)
        assertFalse(state.finished)
        assertEquals(0, env.countScheduleBlocks(current))
    }

    @Test
    fun formulario_editaYElimina() = runTest {
        val id = block(480, 600)
        val vm = form(blockId = id)
        val ready = vm.ready()
        assertTrue(ready.isEdit)
        assertEquals(calculo, ready.fields.subjectId)
        assertFalse(ready.hasUnsavedChanges)

        vm.onLocationChange("Aula 5")
        assertTrue(vm.uiState.value.hasUnsavedChanges)
        vm.onSave()
        vm.uiState.await { it.finished }
        assertEquals("Aula 5", env.schedules.getBlock(id)?.location)

        val again = form(blockId = id)
        again.ready()
        again.onDelete()
        again.uiState.await { it.finished }
        assertNull(env.schedules.getBlock(id))
    }

    @Test
    fun formulario_bloqueDeOtroPeriodo_esError() = runTest {
        val id = block(480, 600, periodId = next)
        assertEquals(BlockFormLoad.ERROR, form(blockId = id, periodId = current).ready().load)
    }
}
