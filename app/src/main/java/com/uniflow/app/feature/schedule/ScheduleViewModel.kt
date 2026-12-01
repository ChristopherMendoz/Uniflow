package com.uniflow.app.feature.schedule

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ScheduleStatus
import com.uniflow.app.domain.usecase.schedule.ObserveScheduleUseCase
import com.uniflow.app.domain.usecase.schedule.ScheduleOverview
import com.uniflow.app.domain.usecase.schedule.ScheduleResult
import com.uniflow.app.domain.usecase.schedule.ScheduleState
import com.uniflow.app.domain.usecase.schedule.SetScheduleStatusUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

sealed interface ScheduleUiState {
    data object Loading : ScheduleUiState
    data object Error : ScheduleUiState
    data object NoActiveProgram : ScheduleUiState
    data object NoPeriods : ScheduleUiState
    data class Content(val overview: ScheduleOverview) : ScheduleUiState
}

enum class ScheduleView { WEEK, DAY }

data class ScheduleViewState(
    val view: ScheduleView = ScheduleView.DAY,
    /** Día de la vista diaria. */
    val day: DayOfWeek = DayOfWeek.MONDAY,
    val isBusy: Boolean = false,
    /** No se pudo cambiar el estado del horario. */
    val statusFailed: Boolean = false,
)

/** Horario del programa actual: vista semanal y diaria del período elegido (#38). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ScheduleViewModel @Inject constructor(
    observeSchedule: ObserveScheduleUseCase,
    private val setScheduleStatus: SetScheduleStatusUseCase,
    private val savedStateHandle: SavedStateHandle,
    private val clock: Clock,
) : ViewModel() {

    private val selectedPeriod = savedStateHandle.getStateFlow<String?>(KEY_PERIOD, null)
    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<ScheduleUiState> = combine(selectedPeriod, reloads) { period, _ -> period }
        .flatMapLatest { period ->
            observeSchedule(period)
                .map { state ->
                    when (state) {
                        ScheduleState.NoActiveProgram -> ScheduleUiState.NoActiveProgram
                        is ScheduleState.NoPeriods -> ScheduleUiState.NoPeriods
                        is ScheduleState.Ready -> ScheduleUiState.Content(state.overview)
                    }
                }
                .onStart { emit(ScheduleUiState.Loading) }
                .catch { emit(ScheduleUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScheduleUiState.Loading)

    private val _view = MutableStateFlow(
        ScheduleViewState(
            // Se abre en el día de hoy (#133); la vista y el día elegidos se recuerdan.
            view = savedStateHandle.get<String>(KEY_VIEW)?.let { runCatching { ScheduleView.valueOf(it) }.getOrNull() } ?: ScheduleView.DAY,
            day = savedStateHandle.get<Int>(KEY_DAY)?.let(DayOfWeek::of) ?: LocalDate.now(clock).dayOfWeek,
        ),
    )
    val viewState: StateFlow<ScheduleViewState> = _view.asStateFlow()

    fun retry() = reloads.update { it + 1 }

    fun selectPeriod(periodId: String) {
        savedStateHandle[KEY_PERIOD] = periodId
    }

    fun selectView(view: ScheduleView) {
        savedStateHandle[KEY_VIEW] = view.name
        _view.update { it.copy(view = view) }
    }

    fun selectDay(day: DayOfWeek) {
        savedStateHandle[KEY_DAY] = day.value
        _view.update { it.copy(day = day) }
    }

    fun setStatus(status: ScheduleStatus) {
        val overview = (uiState.value as? ScheduleUiState.Content)?.overview ?: return
        if (_view.value.isBusy || overview.status == status) return
        _view.update { it.copy(isBusy = true, statusFailed = false) }
        viewModelScope.launch {
            val ok = try {
                setScheduleStatus(overview.programId, overview.period.id, status) is ScheduleResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            _view.update { it.copy(isBusy = false, statusFailed = !ok) }
        }
    }

    fun dismissStatusFailure() = _view.update { it.copy(statusFailed = false) }

    private companion object {
        const val KEY_PERIOD = "schedulePeriodId"
        const val KEY_VIEW = "scheduleView"
        const val KEY_DAY = "scheduleDay"
    }
}
