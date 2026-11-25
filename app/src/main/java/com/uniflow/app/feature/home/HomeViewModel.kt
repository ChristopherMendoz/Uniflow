package com.uniflow.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.usecase.profile.ObserveStudentProfileUseCase
import com.uniflow.app.domain.usecase.progress.ObserveProgramProgressUseCase
import com.uniflow.app.domain.usecase.progress.ProgressState
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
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
import javax.inject.Inject

sealed interface HomeProgramContent {
    data object Loading : HomeProgramContent
    data object Error : HomeProgramContent
    data class Loaded(val state: ActiveProgramState) : HomeProgramContent
}

/**
 * @property displayName nombre del perfil local; `null` mientras se carga.
 * @property progress avance del programa actual; `null` mientras se carga o si no se pudo leer.
 */
data class HomeUiState(
    val displayName: String? = null,
    val program: HomeProgramContent = HomeProgramContent.Loading,
    val progress: ProgressState? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    observeStudentProfile: ObserveStudentProfileUseCase,
    observeActiveProgram: ObserveActiveProgramUseCase,
    observeProgress: ObserveProgramProgressUseCase,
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

    val uiState: StateFlow<HomeUiState> = combine(
        observeStudentProfile().map { it?.displayName }.catch { emit(null) },
        programContent,
        progress,
    ) { name, program, progress -> HomeUiState(displayName = name, program = program, progress = progress) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun retry() {
        reloads.value++
    }
}
