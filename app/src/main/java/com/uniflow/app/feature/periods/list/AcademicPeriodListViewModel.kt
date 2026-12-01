package com.uniflow.app.feature.periods.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.usecase.period.AcademicPeriodResult
import com.uniflow.app.domain.usecase.period.AcademicPeriodsState
import com.uniflow.app.domain.usecase.period.ObserveAcademicPeriodsUseCase
import com.uniflow.app.domain.usecase.period.SetAcademicPeriodStatusUseCase
import com.uniflow.app.feature.periods.quickTransition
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

/** Períodos con un mismo estado, en el orden del repositorio (fecha de inicio y creación). */
data class PeriodSectionUi(val status: AcademicPeriodStatus, val periods: List<AcademicPeriod>)

sealed interface PeriodListUiState {
    data object Loading : PeriodListUiState
    data object Error : PeriodListUiState
    data object NoActiveProgram : PeriodListUiState

    /**
     * [sections] solo incluye estados con períodos; vacía si el programa no tiene ninguno.
     * [periods] son todos, en orden cronológico, para el historial (#133).
     */
    data class Content(
        val programId: String,
        val sections: List<PeriodSectionUi>,
        val periods: List<AcademicPeriod> = sections.flatMap { it.periods },
    ) : PeriodListUiState {
        /** El período destacado: el primero en curso. */
        val current: AcademicPeriod? get() = periods.firstOrNull { it.status == AcademicPeriodStatus.IN_PROGRESS }
    }
}

/** Estado de las acciones rápidas de la lista. */
data class PeriodListActionsState(val isBusy: Boolean = false, val failed: Boolean = false)

/** Orden de las secciones: lo actual primero, después lo futuro y al final lo terminado. */
private val SECTION_ORDER = listOf(AcademicPeriodStatus.IN_PROGRESS, AcademicPeriodStatus.PLANNED, AcademicPeriodStatus.CLOSED)

internal fun List<AcademicPeriod>.toSections(): List<PeriodSectionUi> =
    SECTION_ORDER.mapNotNull { status ->
        filter { it.status == status }.takeIf { it.isNotEmpty() }?.let { PeriodSectionUi(status, it) }
    }

/** Períodos académicos reales del **programa actual**, agrupados por estado. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AcademicPeriodListViewModel @Inject constructor(
    observePeriods: ObserveAcademicPeriodsUseCase,
    private val setStatus: SetAcademicPeriodStatusUseCase,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<PeriodListUiState> = reloads.flatMapLatest {
        observePeriods()
            .map { state ->
                when (state) {
                    AcademicPeriodsState.NoActiveProgram -> PeriodListUiState.NoActiveProgram
                    is AcademicPeriodsState.Ready -> PeriodListUiState.Content(state.program.id, state.periods.toSections(), state.periods)
                }
            }
            .onStart { emit(PeriodListUiState.Loading) }
            .catch { emit(PeriodListUiState.Error) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PeriodListUiState.Loading)

    private val _actions = MutableStateFlow(PeriodListActionsState())
    val actions: StateFlow<PeriodListActionsState> = _actions.asStateFlow()

    fun retry() {
        reloads.value++
    }

    /** Inicia, cierra o reabre el período según su estado actual. */
    fun applyQuickAction(period: AcademicPeriod) {
        if (_actions.value.isBusy) return
        _actions.update { it.copy(isBusy = true, failed = false) }
        viewModelScope.launch {
            val failed = try {
                setStatus(period.id, period.status.quickTransition) !is AcademicPeriodResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                true
            }
            _actions.update { it.copy(isBusy = false, failed = failed) }
        }
    }

    fun dismissFailure() = _actions.update { it.copy(failed = false) }
}
