package com.uniflow.app.feature.organization

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.organization.ObserveOrganizationUseCase
import com.uniflow.app.domain.usecase.organization.OrganizationOverview
import com.uniflow.app.domain.usecase.organization.OrganizationResult
import com.uniflow.app.domain.usecase.organization.OrganizationState
import com.uniflow.app.domain.usecase.organization.SetTaskDoneUseCase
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

sealed interface OrganizationUiState {
    data object Loading : OrganizationUiState
    data object Error : OrganizationUiState
    data object NoActiveProgram : OrganizationUiState
    data class Content(val overview: OrganizationOverview) : OrganizationUiState
}

enum class OrganizationTab { TASKS, EXAMS }

data class OrganizationViewState(
    val tab: OrganizationTab = OrganizationTab.TASKS,
    /** Tareas que se están marcando o desmarcando. */
    val updating: Set<String> = emptySet(),
    val toggleFailed: Boolean = false,
)

/** Tareas, entregas y exámenes del programa actual (#39, #40). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OrganizationViewModel @Inject constructor(
    observeOrganization: ObserveOrganizationUseCase,
    private val setTaskDone: SetTaskDoneUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<OrganizationUiState> = reloads.flatMapLatest {
        observeOrganization()
            .map { state ->
                when (state) {
                    OrganizationState.NoActiveProgram -> OrganizationUiState.NoActiveProgram
                    is OrganizationState.Ready -> OrganizationUiState.Content(state.overview)
                }
            }
            .onStart { emit(OrganizationUiState.Loading) }
            .catch { emit(OrganizationUiState.Error) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OrganizationUiState.Loading)

    private val _view = MutableStateFlow(
        OrganizationViewState(tab = savedStateHandle.get<String>(KEY_TAB)?.let { runCatching { OrganizationTab.valueOf(it) }.getOrNull() } ?: OrganizationTab.TASKS),
    )
    val viewState: StateFlow<OrganizationViewState> = _view.asStateFlow()

    fun retry() = reloads.update { it + 1 }

    fun selectTab(tab: OrganizationTab) {
        savedStateHandle[KEY_TAB] = tab.name
        _view.update { it.copy(tab = tab) }
    }

    fun setDone(taskId: String, done: Boolean) {
        val programId = (uiState.value as? OrganizationUiState.Content)?.overview?.programId ?: return
        if (taskId in _view.value.updating) return
        _view.update { it.copy(updating = it.updating + taskId, toggleFailed = false) }
        viewModelScope.launch {
            val ok = try {
                setTaskDone(programId, taskId, done) is OrganizationResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            _view.update { it.copy(updating = it.updating - taskId, toggleFailed = !ok) }
        }
    }

    fun dismissToggleFailure() = _view.update { it.copy(toggleFailed = false) }

    private companion object {
        const val KEY_TAB = "organizationTab"
    }
}
