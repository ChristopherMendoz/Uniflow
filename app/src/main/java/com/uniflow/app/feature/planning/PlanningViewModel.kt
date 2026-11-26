package com.uniflow.app.feature.planning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.planning.ObservePlanningUseCase
import com.uniflow.app.domain.usecase.planning.PlanSubjectsUseCase
import com.uniflow.app.domain.usecase.planning.PlanningResult
import com.uniflow.app.domain.usecase.planning.PlanningState
import com.uniflow.app.domain.usecase.planning.RemovePlannedCourseUseCase
import com.uniflow.app.domain.usecase.planning.SetMaxLoadUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface PlanningUiState {
    data object Loading : PlanningUiState
    data object Error : PlanningUiState
    data object NoActiveProgram : PlanningUiState
    data object NoCurriculum : PlanningUiState
    data class Content(val planning: PlanningState.Ready) : PlanningUiState
}

/** Hoja para añadir asignaturas a un período. [selected]: IDs de asignatura. */
data class AddSheetState(val periodId: String, val periodName: String, val selected: Set<String> = emptySet())

/** Mensaje tras una acción: cuántas se añadieron y cuántas se omitieron. */
sealed interface PlanningMessage {
    data class Added(val added: Int, val skipped: Int) : PlanningMessage
    data object Failed : PlanningMessage
}

data class PlanningActionsState(
    val sheet: AddSheetState? = null,
    val isBusy: Boolean = false,
    val message: PlanningMessage? = null,
    /** Diálogo de carga máxima abierto (#35). */
    val editingMaxLoad: Boolean = false,
)

/** Planificación del programa actual: períodos futuros y las asignaturas planificadas en cada uno. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlanningViewModel @Inject constructor(
    observePlanning: ObservePlanningUseCase,
    private val planSubjects: PlanSubjectsUseCase,
    private val removePlanned: RemovePlannedCourseUseCase,
    private val setMaxLoad: SetMaxLoadUseCase,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<PlanningUiState> = reloads.flatMapLatest {
        observePlanning()
            .map { state ->
                when (state) {
                    PlanningState.NoActiveProgram -> PlanningUiState.NoActiveProgram
                    PlanningState.NoCurriculum -> PlanningUiState.NoCurriculum
                    is PlanningState.Ready -> PlanningUiState.Content(state)
                }
            }
            .onStart { emit(PlanningUiState.Loading) }
            .catch { emit(PlanningUiState.Error) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanningUiState.Loading)

    private val _actions = MutableStateFlow(PlanningActionsState())
    val actions: StateFlow<PlanningActionsState> = _actions.asStateFlow()

    private val planning: PlanningState.Ready? get() = (uiState.value as? PlanningUiState.Content)?.planning

    fun retry() {
        reloads.value++
    }

    fun openAddSheet(periodId: String) {
        val period = planning?.periods?.firstOrNull { it.period.id == periodId && it.acceptsNew } ?: return
        _actions.update { it.copy(sheet = AddSheetState(periodId, period.period.name)) }
    }

    fun toggleCandidate(subjectId: String) = _actions.update { a ->
        val sheet = a.sheet ?: return@update a
        a.copy(sheet = sheet.copy(selected = if (subjectId in sheet.selected) sheet.selected - subjectId else sheet.selected + subjectId))
    }

    fun dismissSheet() = _actions.update { it.copy(sheet = null) }

    fun savePlan() {
        val sheet = _actions.value.sheet ?: return
        val programId = planning?.programId ?: return
        if (sheet.selected.isEmpty()) return
        perform {
            when (val result = planSubjects(programId, sheet.periodId, sheet.selected.toList())) {
                is PlanningResult.Success -> {
                    _actions.update { it.copy(sheet = null, message = PlanningMessage.Added(result.value.added.size, result.value.skippedCount)) }
                }
                else -> _actions.update { it.copy(message = PlanningMessage.Failed) }
            }
        }
    }

    fun remove(plannedCourseId: String) = perform {
        if (removePlanned(plannedCourseId) !is PlanningResult.Success) _actions.update { it.copy(message = PlanningMessage.Failed) }
    }

    fun dismissMessage() = _actions.update { it.copy(message = null) }

    fun openMaxLoad() = _actions.update { it.copy(editingMaxLoad = true) }

    fun dismissMaxLoad() = _actions.update { it.copy(editingMaxLoad = false) }

    /** [value] `null` = sin límite. */
    fun saveMaxLoad(value: Int?) {
        val programId = planning?.programId ?: return
        _actions.update { it.copy(editingMaxLoad = false) }
        perform {
            if (setMaxLoad(programId, value) !is PlanningResult.Success) _actions.update { it.copy(message = PlanningMessage.Failed) }
        }
    }

    private fun perform(block: suspend () -> Unit) {
        if (_actions.value.isBusy) return
        _actions.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actions.update { it.copy(message = PlanningMessage.Failed) }
            } finally {
                _actions.update { it.copy(isBusy = false) }
            }
        }
    }
}
