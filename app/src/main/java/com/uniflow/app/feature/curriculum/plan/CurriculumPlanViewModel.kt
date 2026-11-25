package com.uniflow.app.feature.curriculum.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.curriculum.CreateAndAdoptEmptyCustomCurriculumUseCase
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.curriculum.CurriculumResult
import com.uniflow.app.domain.usecase.curriculum.ObserveCurriculumPlanUseCase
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

sealed interface CurriculumPlanUiState {
    data object Loading : CurriculumPlanUiState
    data object Error : CurriculumPlanUiState
    data object NoActiveProgram : CurriculumPlanUiState
    data class NoCurriculum(val programId: String, val programName: String?) : CurriculumPlanUiState
    data class Content(val plan: CurriculumPlanUi) : CurriculumPlanUiState
}

data class PlanActionState(val isCreating: Boolean = false, val createFailed: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CurriculumPlanViewModel @Inject constructor(
    observePlan: ObserveCurriculumPlanUseCase,
    private val createAndAdoptEmptyCurriculum: CreateAndAdoptEmptyCustomCurriculumUseCase,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<CurriculumPlanUiState> = reloads.flatMapLatest {
        observePlan()
            .map { state ->
                when (state) {
                    CurriculumPlanState.NoActiveProgram -> CurriculumPlanUiState.NoActiveProgram
                    is CurriculumPlanState.NoCurriculum ->
                        CurriculumPlanUiState.NoCurriculum(state.program.id, state.program.customProgramName)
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
}
