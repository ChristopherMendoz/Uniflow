package com.uniflow.app.feature.curriculum.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.usecase.catalog.ObserveCatalogAvailabilityUseCase
import com.uniflow.app.domain.usecase.curriculum.CreateAndAdoptEmptyCustomCurriculumUseCase
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.curriculum.CurriculumResult
import com.uniflow.app.domain.usecase.curriculum.ObserveCurriculumPlanUseCase
import com.uniflow.app.domain.usecase.period.ObserveProgramAcademicPeriodsUseCase
import com.uniflow.app.domain.usecase.record.AcademicRecordResult
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.domain.usecase.record.RegisterAttemptsInBulkUseCase
import com.uniflow.app.feature.records.form.PeriodOptionUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface CurriculumPlanUiState {
    data object Loading : CurriculumPlanUiState
    data object Error : CurriculumPlanUiState
    data object NoActiveProgram : CurriculumPlanUiState
    /** [catalogAvailable]: el catálogo tiene pensums para elegir (#22). */
    data class NoCurriculum(val programId: String, val programName: String?, val catalogAvailable: Boolean = false) : CurriculumPlanUiState
    data class Content(val plan: CurriculumPlanUi) : CurriculumPlanUiState
}

data class PlanActionState(val isCreating: Boolean = false, val createFailed: Boolean = false)

/** Opciones comunes para las asignaturas seleccionadas. */
data class BulkResultForm(
    val status: AttemptStatus = AttemptStatus.PASSED,
    /** `null` = sin período indicado (p. ej. asignaturas de años anteriores). */
    val periodId: String? = null,
    val periodOptions: List<PeriodOptionUi> = emptyList(),
)

/** Resumen tras registrar varias asignaturas, con los nombres de las omitidas. */
data class BulkSummaryUi(
    val registered: Int,
    val skippedInProgress: List<String> = emptyList(),
    val skippedPeriodUsed: List<String> = emptyList(),
    val skippedOther: List<String> = emptyList(),
    /** Registradas en un período que, según el plan, no les corresponde (#92): aviso, no error. */
    val notOffered: List<String> = emptyList(),
)

/**
 * Modo de selección para registrar el mismo resultado en varias asignaturas.
 * [selected] contiene IDs de ubicación (`curriculumSubjectId`).
 */
data class PlanSelectionState(
    val isActive: Boolean = false,
    val selected: Set<String> = emptySet(),
    /** Hoja con el resultado y el período; `null` si está cerrada. */
    val form: BulkResultForm? = null,
    val isSaving: Boolean = false,
    val summary: BulkSummaryUi? = null,
    val failed: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CurriculumPlanViewModel @Inject constructor(
    observePlan: ObserveCurriculumPlanUseCase,
    private val createAndAdoptEmptyCurriculum: CreateAndAdoptEmptyCustomCurriculumUseCase,
    private val observeProgramPeriods: ObserveProgramAcademicPeriodsUseCase,
    private val registerAttemptsInBulk: RegisterAttemptsInBulkUseCase,
    private val observeCatalogAvailability: ObserveCatalogAvailabilityUseCase,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<CurriculumPlanUiState> = reloads.flatMapLatest {
        // Si no se puede saber si hay catálogo, simplemente no se ofrece.
        val catalog = observeCatalogAvailability().onStart { emit(false) }.catch { emit(false) }
        observePlan()
            .combine(catalog) { state, catalogAvailable ->
                when (state) {
                    CurriculumPlanState.NoActiveProgram -> CurriculumPlanUiState.NoActiveProgram
                    is CurriculumPlanState.NoCurriculum ->
                        CurriculumPlanUiState.NoCurriculum(state.program.id, state.program.customProgramName, catalogAvailable)
                    is CurriculumPlanState.Ready -> CurriculumPlanUiState.Content(state.plan.toUi())
                }
            }
            .onStart { emit(CurriculumPlanUiState.Loading) }
            .catch { emit(CurriculumPlanUiState.Error) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CurriculumPlanUiState.Loading)

    private val _actionState = MutableStateFlow(PlanActionState())
    val actionState: StateFlow<PlanActionState> = _actionState.asStateFlow()

    fun retry() {
        reloads.value++
    }

    /**
     * Crea y adopta un pensum personal vacío para el programa actual. Los textos (nombre y
     * etiqueta de versión) los aporta la pantalla, ya traducidos.
     */
    fun createPersonalCurriculum(fallbackName: String, versionLabel: String) {
        val state = uiState.value as? CurriculumPlanUiState.NoCurriculum ?: return
        if (_actionState.value.isCreating) return
        _actionState.value = PlanActionState(isCreating = true)
        viewModelScope.launch {
            val ok = try {
                createAndAdoptEmptyCurriculum(
                    programId = state.programId,
                    curriculumName = state.programName?.takeIf { it.isNotBlank() } ?: fallbackName,
                    versionLabel = versionLabel,
                ) is CurriculumResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            _actionState.update { PlanActionState(createFailed = !ok) }
        }
    }

    // ---- Selección múltiple ----

    private val _selection = MutableStateFlow(PlanSelectionState())
    val selection: StateFlow<PlanSelectionState> = _selection.asStateFlow()

    private val plan: CurriculumPlanUi? get() = (uiState.value as? CurriculumPlanUiState.Content)?.plan

    private fun selectableRows(): Map<String, SubjectRowUi> =
        plan?.sections.orEmpty().flatMap { it.subjects }.filter { it.isSelectable }.associateBy { it.curriculumSubjectId }

    fun startSelection() = _selection.update { PlanSelectionState(isActive = true) }

    fun cancelSelection() = _selection.update { PlanSelectionState() }

    fun toggleSubject(curriculumSubjectId: String) {
        if (curriculumSubjectId !in selectableRows()) return
        _selection.update { s ->
            s.copy(selected = if (curriculumSubjectId in s.selected) s.selected - curriculumSubjectId else s.selected + curriculumSubjectId)
        }
    }

    /** Marca todas las seleccionables de un período del plan, o las desmarca si ya lo estaban. */
    fun toggleSection(sectionIndex: Int) {
        val ids = plan?.sections?.getOrNull(sectionIndex)?.subjects.orEmpty().filter { it.isSelectable }.map { it.curriculumSubjectId }
        if (ids.isEmpty()) return
        _selection.update { s -> s.copy(selected = if (s.selected.containsAll(ids)) s.selected - ids.toSet() else s.selected + ids) }
    }

    fun openResultForm() {
        val programId = plan?.programId ?: return
        if (_selection.value.selected.isEmpty()) return
        viewModelScope.launch {
            val periods = try {
                observeProgramPeriods(programId).first().also { list -> bulkPeriods = list.associateBy { it.id } }
                    .map { PeriodOptionUi(it.id, it.name) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _selection.update { it.copy(failed = true) }
                return@launch
            }
            _selection.update { it.copy(form = BulkResultForm(periodOptions = periods)) }
        }
    }

    /** Períodos reales cargados al abrir la hoja, para avisar de la regla de oferta. */
    private var bulkPeriods: Map<String, AcademicPeriod> = emptyMap()

    fun onBulkStatusChange(status: AttemptStatus) = _selection.update { it.copy(form = it.form?.copy(status = status)) }

    fun onBulkPeriodChange(periodId: String?) = _selection.update { it.copy(form = it.form?.copy(periodId = periodId)) }

    fun dismissResultForm() = _selection.update { it.copy(form = null) }

    fun applyBulkResult() {
        val current = _selection.value
        val form = current.form ?: return
        val programId = plan?.programId ?: return
        if (current.isSaving) return
        val rows = selectableRows()
        val chosen = current.selected.mapNotNull { rows[it] }
        if (chosen.isEmpty()) return
        val names = chosen.associate { it.subjectId to it.name }
        val realPeriod = form.periodId?.let(bulkPeriods::get)
        val sectionOf = plan?.sections.orEmpty().flatMap { s -> s.subjects.map { it.subjectId to s } }.toMap()
        _selection.update { it.copy(isSaving = true, failed = false) }
        viewModelScope.launch {
            val result = try {
                registerAttemptsInBulk(programId, chosen.map { it.subjectId }, AttemptInput(form.periodId, form.status))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val bulk = (result as? AcademicRecordResult.Success)?.value
            _selection.update {
                if (bulk == null) {
                    // Nada se registró: la selección se conserva para reintentar.
                    it.copy(isSaving = false, failed = true)
                } else {
                    PlanSelectionState(
                        summary = BulkSummaryUi(
                            registered = bulk.registered.size,
                            skippedInProgress = bulk.skippedInProgress.mapNotNull(names::get),
                            skippedPeriodUsed = bulk.skippedPeriodUsed.mapNotNull(names::get),
                            skippedOther = (bulk.skippedApproved + bulk.skippedOther).mapNotNull(names::get),
                            notOffered = if (realPeriod == null) {
                                emptyList()
                            } else {
                                bulk.registered.filter { id ->
                                    val section = sectionOf[id]
                                    OfferingRule.isOffered(section?.periodType, section?.curricularTerm, realPeriod) == false
                                }.mapNotNull(names::get)
                            },
                        ),
                    )
                }
            }
        }
    }

    fun dismissSummary() = _selection.update { it.copy(summary = null) }

    fun dismissFailure() = _selection.update { it.copy(failed = false) }
}
