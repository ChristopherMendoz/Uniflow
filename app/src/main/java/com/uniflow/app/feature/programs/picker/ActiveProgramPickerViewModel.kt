package com.uniflow.app.feature.programs.picker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import com.uniflow.app.domain.usecase.program.ObserveStudentProgramsUseCase
import com.uniflow.app.domain.usecase.program.ProgramResult
import com.uniflow.app.domain.usecase.program.SelectActiveProgramUseCase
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
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface PickerContent {
    data object Loading : PickerContent
    data object Error : PickerContent

    /** Programas que pueden elegirse (solo activos) y el elegido actualmente, si es válido. */
    data class Loaded(val programs: List<StudentProgram>, val currentId: String?) : PickerContent
}

data class PickerActionState(
    val isSelecting: Boolean = false,
    val selectFailed: Boolean = false,
    /** Elección guardada: la pantalla debe cerrarse. */
    val done: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ActiveProgramPickerViewModel @Inject constructor(
    observePrograms: ObserveStudentProgramsUseCase,
    observeActiveProgram: ObserveActiveProgramUseCase,
    private val selectActiveProgram: SelectActiveProgramUseCase,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val content: StateFlow<PickerContent> = reloads.flatMapLatest {
        combine(observePrograms(ProgramStatus.ACTIVE), observeActiveProgram()) { programs, active ->
            PickerContent.Loaded(programs, (active as? ActiveProgramState.Selected)?.program?.id) as PickerContent
        }
            .onStart { emit(PickerContent.Loading) }
            .catch { emit(PickerContent.Error) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PickerContent.Loading)

    private val _actionState = MutableStateFlow(PickerActionState())
    val actionState: StateFlow<PickerActionState> = _actionState.asStateFlow()

    fun retry() {
        reloads.value++
    }

    fun select(programId: String) {
        if (_actionState.value.isSelecting || _actionState.value.done) return
        _actionState.value = PickerActionState(isSelecting = true)
        viewModelScope.launch {
            val ok = try {
                selectActiveProgram(programId) is ProgramResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            // Si falla (p. ej. el programa se archivó mientras tanto), la lista ya refleja el cambio.
            _actionState.update { PickerActionState(selectFailed = !ok, done = ok) }
        }
    }
}
