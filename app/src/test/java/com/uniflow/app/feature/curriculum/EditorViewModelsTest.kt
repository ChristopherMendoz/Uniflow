package com.uniflow.app.feature.curriculum

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.curriculum.BlockReason
import com.uniflow.app.domain.usecase.curriculum.CurriculumValidationError
import com.uniflow.app.feature.curriculum.editor.CurriculumEditorViewModel
import com.uniflow.app.feature.curriculum.editor.DeleteTarget
import com.uniflow.app.feature.curriculum.editor.EditorMessage
import com.uniflow.app.feature.curriculum.editor.EditorUiState
import com.uniflow.app.feature.curriculum.navigation.SubjectFormRoute
import com.uniflow.app.feature.curriculum.subjectform.SubjectFormLoad
import com.uniflow.app.feature.curriculum.subjectform.SubjectFormUiState
import com.uniflow.app.feature.curriculum.subjectform.SubjectFormViewModel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorViewModelsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var env: CurriculumTestEnvironment
    private lateinit var version: String

    @Before
    fun setUp() = runTest {
        env = CurriculumTestEnvironment()
        env.createProfileAndProgram()
        env.selectProgram("prog")
        version = env.adoptEmptyCurriculum()
    }

    @After
    fun tearDown() {
        mainDispatcherRule.cancelViewModels()
        env.close()
    }

    /** Room emite desde sus hilos: se espera con límite al primer valor que cumpla [predicate]. */
    private suspend fun <T> StateFlow<T>.await(predicate: (T) -> Boolean): T =
        withContext(Dispatchers.Default) { withTimeout(5_000) { first(predicate) } }

    private fun TestScope.editor(): CurriculumEditorViewModel {
        val vm = mainDispatcherRule.track(CurriculumEditorViewModel(env.observePlan, env.addPeriod, env.updatePeriod, env.reorderPeriods, env.deletePeriod, env.reorderSubjects, env.deleteSubject))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private suspend fun CurriculumEditorViewModel.plan(predicate: (com.uniflow.app.feature.curriculum.plan.CurriculumPlanUi) -> Boolean = { true }) =
        (uiState.await { it is EditorUiState.Content && predicate(it.plan) } as EditorUiState.Content).plan

    private suspend fun CurriculumEditorViewModel.idle() = dialogs.await { !it.isBusy }

    @Test
    fun editor_formularioDePeriodo_validaYAnade() = runTest {
        val vm = editor()
        vm.plan()

        vm.openNewPeriod()
        vm.savePeriod()
        vm.idle()
        assertTrue(vm.dialogs.value.periodForm!!.nameRequired)

        vm.onPeriodNameChange("Año 1")
        vm.onPeriodTypeChange(PeriodType.YEAR)
        vm.savePeriod()
        vm.idle()
        assertNull(vm.dialogs.value.periodForm)
        val plan = vm.plan { it.sections.isNotEmpty() }
        assertEquals("Año 1", plan.sections.single().periodName)
        assertEquals(PeriodType.YEAR, plan.sections.single().periodType)
    }

    @Test
    fun editor_moverPeriodosYAsignaturas() = runTest {
        val a = env.period(version, "A")
        env.period(version, "B")
        val x = env.subject(version, a, "X")
        val y = env.subject(version, a, "Y")
        val vm = editor()
        vm.plan { it.sections.size == 2 }

        vm.movePeriod(a, 1)
        vm.idle()
        assertEquals(listOf("B", "A"), vm.plan { it.sections.first().periodName == "B" }.sections.map { it.periodName })

        vm.moveSubject(y, -1)
        vm.idle()
        val subjects = vm.plan { p -> p.sections.last().subjects.first().curriculumSubjectId == y }.sections.last().subjects
        assertEquals(listOf(y, x), subjects.map { it.curriculumSubjectId })
    }

    @Test
    fun editor_eliminarPideConfirmacionYExplicaElBloqueo() = runTest {
        val s1 = env.period(version, "S1")
        val intro = env.subject(version, s1, "Introducción")
        val p1 = env.subject(version, s1, "Programación I")
        env.requirement(p1, intro to RequirementKind.PASSED)
        val vm = editor()
        vm.plan()

        vm.requestDelete(DeleteTarget.Subject(intro, "Introducción"))
        assertEquals(DeleteTarget.Subject(intro, "Introducción"), vm.dialogs.value.pendingDelete)
        vm.confirmDelete()
        vm.idle()
        assertEquals(EditorMessage.Blocked(BlockReason.SUBJECT_IS_REQUIRED, listOf("Programación I")), vm.dialogs.value.message)
        assertTrue(env.curricula.getPlacedSubject(intro) != null)

        vm.dismissMessage()
        vm.requestDelete(DeleteTarget.Subject(p1, "Programación I"))
        vm.confirmDelete()
        vm.idle()
        assertNull(vm.dialogs.value.message)
        assertNull(env.curricula.getPlacedSubject(p1))
    }

    @Test
    fun editor_pensumDelCatalogoOSinPensum_noEsEditable() = runTest {
        env.createProfileAndProgram("prog2", "Derecho")
        env.selectProgram("prog2")
        assertEquals(EditorUiState.NotEditable, editor().uiState.await { it != EditorUiState.Loading })
    }

    // ---- Formulario de asignatura ----

    private fun TestScope.form(periodId: String? = null, subjectId: String? = null, handle: SavedStateHandle? = null): SubjectFormViewModel =
        mainDispatcherRule.track(SubjectFormViewModel(
            env.observePlan, env.subjectDetail, env.addSubject, env.saveSubjectEdit,
            handle ?: SavedStateHandle(
                buildMap {
                    put(SubjectFormRoute.ARG_VERSION_ID, version)
                    periodId?.let { put(SubjectFormRoute.ARG_PERIOD_ID, it) }
                    subjectId?.let { put(SubjectFormRoute.ARG_SUBJECT_ID, it) }
                },
            ),
        ))

    private suspend fun SubjectFormViewModel.ready(): SubjectFormUiState = uiState.await { it.load != SubjectFormLoad.LOADING }
    private suspend fun SubjectFormViewModel.settled(): SubjectFormUiState = uiState.await { !it.isSaving }

    @Test
    fun formulario_nombreVacio_seRechazaYConservaLoEscrito() = runTest {
        val s1 = env.period(version, "S1")
        val vm = form(periodId = s1)
        assertEquals(SubjectFormLoad.READY, vm.ready().load)
        assertEquals(s1, vm.uiState.value.fields.periodId)

        vm.onNameChange("  ")
        vm.onCodeChange("MAT-1")
        vm.onSave()
        val state = vm.settled()
        assertEquals(setOf(CurriculumValidationError.SUBJECT_NAME_REQUIRED), state.errors)
        assertEquals("MAT-1", state.fields.code)
        assertTrue(env.curricula.observePlacedSubjects(version).first().isEmpty())
    }

    @Test
    fun formulario_crearConDatosOpcionalesVacios_losGuardaComoDesconocidos() = runTest {
        val s1 = env.period(version, "S1")
        val vm = form(periodId = s1)
        vm.ready()
        vm.onNameChange("Seminario")
        vm.onSave()
        assertTrue(vm.settled().saved)

        val stored = env.curricula.observePlacedSubjects(version).first().single()
        assertNull(stored.subject.code)
        assertEquals(s1, stored.placement.curriculumPeriodId)
    }

    @Test
    fun formulario_editar_cargaLosDatosYCambiaDePeriodo() = runTest {
        val s1 = env.period(version, "S1")
        val s2 = env.period(version, "S2")
        val id = env.subject(version, s1, "Química", "QUI-1")
        val vm = form(subjectId = id)
        val loaded = vm.ready()
        assertEquals("QUI-1", loaded.fields.code)
        assertEquals(listOf("S1", "S2", null), loaded.periods.map { it.name })
        assertTrue(!loaded.hasUnsavedChanges)

        vm.onPeriodChange(s2)
        assertTrue(vm.uiState.value.hasUnsavedChanges)
        vm.onSave()
        assertTrue(vm.settled().saved)
        assertEquals(s2, env.curricula.getPlacedSubject(id)?.placement?.curriculumPeriodId)
    }

    @Test
    fun formulario_loEscritoSobreviveALaMuerteDelProceso() = runTest {
        val handle = SavedStateHandle(mapOf(SubjectFormRoute.ARG_VERSION_ID to version))
        form(handle = handle).apply {
            ready()
            onNameChange("Física")
            onCodeChange("FIS-1")
        }
        val restored = form(handle = handle).ready()
        assertEquals("Física", restored.fields.name)
        assertEquals("FIS-1", restored.fields.code)
        assertTrue(restored.hasUnsavedChanges)
    }
}
