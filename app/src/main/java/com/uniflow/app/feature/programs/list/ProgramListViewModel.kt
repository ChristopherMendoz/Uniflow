package com.uniflow.app.feature.programs.list

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import com.uniflow.app.domain.usecase.program.ObserveStudentProgramsUseCase
import com.uniflow.app.domain.usecase.program.ProgramResult
import com.uniflow.app.domain.usecase.program.SetStudentProgramStatusUseCase
import com.uniflow.app.domain.usecase.progress.ObserveProgramsProgressUseCase
import com.uniflow.app.domain.usecase.progress.ProgramProgress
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
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ProgramListContent {
    data object Loading : ProgramListContent
    data object Error : ProgramListContent

    /** Una lista vacía es el estado vacío de la pestaña. */
    data class Loaded(val programs: List<StudentProgram>) : ProgramListContent
}

data class ProgramListUiState(
    val filter: ProgramStatus = ProgramStatus.ACTIVE,
    val content: ProgramListContent = ProgramListContent.Loading,
    /** Programa actual, para marcarlo en la lista (#4); `null` si no hay uno válido. */
    val currentProgramId: String? = null,
    /** Avance de cada programa con plan, por ID (#133); los que no tienen plan no aparecen. */
    val progress: Map<String, ProgramProgress> = emptyMap(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProgramListViewModel @Inject constructor(
    private val observePrograms: ObserveStudentProgramsUseCase,
    private val setProgramStatus: SetStudentProgramStatusUseCase,
    observeActiveProgram: ObserveActiveProgramUseCase,
    private val savedStateHandle: SavedStateHandle,
    private val observeProgress: ObserveProgramsProgressUseCase,
) : ViewModel() {

    // La pestaña elegida se conserva al rotar y tras la muerte del proceso.
    private val filter = savedStateHandle.getStateFlow(KEY_FILTER, ProgramStatus.ACTIVE.name)
    private val reloads = MutableStateFlow(0)

    // Si no se puede leer el programa actual, la lista se muestra igual, sin marca.
    private val currentProgramId = observeActiveProgram()
        .map { (it as? ActiveProgramState.Selected)?.program?.id }
        .catch { emit(null) }

    val uiState: StateFlow<ProgramListUiState> = combine(filter, reloads) { name, _ -> ProgramStatus.valueOf(name) }
        .flatMapLatest { status ->
            observePrograms(status)
                .flatMapLatest { programs ->
                    // Si el avance no se puede leer, la lista se muestra igual, sin él.
                    observeProgress(programs)
                        .onStart { emit(emptyMap()) }
                        .catch { emit(emptyMap()) }
                        .map { progress -> ProgramListUiState(filter = status, content = ProgramListContent.Loaded(programs), progress = progress) }
                }
                .onStart { emit(ProgramListUiState(filter = status, content = ProgramListContent.Loading)) }
                // Error de lectura de la base local: se muestra con opción de reintentar.
                .catch { emit(ProgramListUiState(filter = status, content = ProgramListContent.Error)) }
        }
        .combine(currentProgramId.onStart { emit(null) }) { state, current -> state.copy(currentProgramId = current) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            ProgramListUiState(filter = ProgramStatus.valueOf(filter.value)),
        )

    private val _restoreFailed = MutableStateFlow(false)

    /** Fallo puntual al restaurar; la pantalla lo muestra una vez y llama a [onRestoreFailureShown]. */
    val restoreFailed: StateFlow<Boolean> = _restoreFailed.asStateFlow()

    fun onFilterChange(status: ProgramStatus) {
        savedStateHandle[KEY_FILTER] = status.name
    }

    fun retry() {
        reloads.value++
    }

    fun restore(programId: String) {
        viewModelScope.launch {
            val ok = try {
                setProgramStatus.restore(programId) is ProgramResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (!ok) _restoreFailed.value = true
        }
    }

    fun onRestoreFailureShown() {
        _restoreFailed.value = false
    }

    private companion object {
        const val KEY_FILTER = "program_list_filter"
    }
}
