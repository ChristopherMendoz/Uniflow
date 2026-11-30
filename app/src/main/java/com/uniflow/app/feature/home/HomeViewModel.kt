package com.uniflow.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.usecase.dashboard.DashboardState
import com.uniflow.app.domain.usecase.dashboard.ObserveDashboardUseCase
import com.uniflow.app.domain.usecase.organization.OrganizationResult
import com.uniflow.app.domain.usecase.organization.SetTaskDoneUseCase
import com.uniflow.app.domain.usecase.profile.ObserveStudentProfileUseCase
import com.uniflow.app.domain.usecase.progress.ObserveProgramProgressUseCase
import com.uniflow.app.domain.usecase.progress.ProgressState
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface HomeProgramContent {
    data object Loading : HomeProgramContent
    data object Error : HomeProgramContent
    data class Loaded(val state: ActiveProgramState) : HomeProgramContent
}

/**
 * @property displayName nombre del perfil local; `null` mientras se carga.
 * @property progress avance del programa actual; `null` mientras se carga o si no se pudo leer.
 * @property dashboard panel del programa actual (#42); `null` mientras se carga o si no se pudo leer.
 * @property updatingTasks tareas que se están marcando desde el panel.
 */
data class HomeUiState(
    val displayName: String? = null,
    val program: HomeProgramContent = HomeProgramContent.Loading,
    val progress: ProgressState? = null,
    val dashboard: DashboardState? = null,
    val updatingTasks: Set<String> = emptySet(),
    val taskToggleFailed: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    observeStudentProfile: ObserveStudentProfileUseCase,
    observeActiveProgram: ObserveActiveProgramUseCase,
    observeProgress: ObserveProgramProgressUseCase,
    observeDashboard: ObserveDashboardUseCase,
    private val setTaskDone: SetTaskDoneUseCase,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    private val programContent = reloads.flatMapLatest {
        observeActiveProgram()
            .map<ActiveProgramState, HomeProgramContent> { HomeProgramContent.Loaded(it) }
            .catch { emit(HomeProgramContent.Error) }
    }

    // Un fallo del avance no oculta el programa: el resumen simplemente no se muestra.
    private val progress = reloads.flatMapLatest {
        observeProgress().map<ProgressState, ProgressState?> { it }.onStart { emit(null) }.catch { emit(null) }
    }

    // Igual que el avance: si el panel falla, el resto del inicio se sigue mostrando.
    private val dashboard = reloads.flatMapLatest {
        observeDashboard().map<DashboardState, DashboardState?> { it }.onStart { emit(null) }.catch { emit(null) }
    }

    private val toggles = MutableStateFlow(Toggles())

    private data class Toggles(val updating: Set<String> = emptySet(), val failed: Boolean = false)

    val uiState: StateFlow<HomeUiState> = combine(
        observeStudentProfile().map { it?.displayName }.catch { emit(null) },
        programContent,
        progress,
        dashboard,
        toggles,
    ) { name, program, progress, dashboard, toggles ->
        HomeUiState(name, program, progress, dashboard, toggles.updating, toggles.failed)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Completa o reabre una tarea desde el panel. */
    fun setTaskDone(taskId: String, done: Boolean) {
        val programId = ((uiState.value.dashboard as? DashboardState.Ready) ?: return).dashboard.programId
        if (taskId in toggles.value.updating) return
        toggles.update { it.copy(updating = it.updating + taskId, failed = false) }
        viewModelScope.launch {
            val ok = try {
                setTaskDone(programId, taskId, done) is OrganizationResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            toggles.update { it.copy(updating = it.updating - taskId, failed = !ok) }
        }
    }

    fun retry() {
        reloads.value++
    }
}
