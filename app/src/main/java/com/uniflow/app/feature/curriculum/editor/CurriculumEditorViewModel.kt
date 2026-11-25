package com.uniflow.app.feature.curriculum.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.curriculum.AddCurriculumPeriodUseCase
import com.uniflow.app.domain.usecase.curriculum.BlockReason
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.curriculum.CurriculumResult
import com.uniflow.app.domain.usecase.curriculum.CurriculumValidationError
import com.uniflow.app.domain.usecase.curriculum.DeleteCurriculumPeriodUseCase
import com.uniflow.app.domain.usecase.curriculum.DeleteCurriculumSubjectUseCase
import com.uniflow.app.domain.usecase.curriculum.ObserveCurriculumPlanUseCase
import com.uniflow.app.domain.usecase.curriculum.ReorderCurriculumPeriodsUseCase
import com.uniflow.app.domain.usecase.curriculum.ReorderCurriculumSubjectsUseCase
import com.uniflow.app.domain.usecase.curriculum.UpdateCurriculumPeriodUseCase
import com.uniflow.app.feature.curriculum.plan.CurriculumPlanUi
import com.uniflow.app.feature.curriculum.plan.toUi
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

sealed interface EditorUiState {
    data object Loading : EditorUiState
    data object Error : EditorUiState

    /** Sin programa actual, sin pensum o con un pensum del catálogo: no hay nada que editar. */
    data object NotEditable : EditorUiState
    data class Content(val plan: CurriculumPlanUi) : EditorUiState
}

/** Formulario de período (nuevo si [periodId] es nulo). */
data class PeriodFormState(
    val periodId: String? = null,
    val name: String = "",
    val type: PeriodType = PeriodType.SEMESTER,
    val nameRequired: Boolean = false,
)

/** Elemento pendiente de confirmar su eliminación. */
sealed interface DeleteTarget {
    val name: String
    data class Period(val periodId: String, override val name: String) : DeleteTarget
    data class Subject(val curriculumSubjectId: String, override val name: String) : DeleteTarget
}

sealed interface EditorMessage {
    data class Blocked(val reason: BlockReason, val relatedNames: List<String>) : EditorMessage
    data object Failed : EditorMessage
}

data class EditorDialogs(
    val periodForm: PeriodFormState? = null,
    val pendingDelete: DeleteTarget? = null,
    val message: EditorMessage? = null,
    val isBusy: Boolean = false,
)

/**
 * Editor del pensum personal del **programa actual**: períodos (crear, renombrar, reordenar,
 * eliminar) y asignaturas (reordenar, eliminar). Crear y editar asignaturas se hace en su formulario.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CurriculumEditorViewModel @Inject constructor(
    observePlan: ObserveCurriculumPlanUseCase,
    private val addPeriod: AddCurriculumPeriodUseCase,
    private val updatePeriod: UpdateCurriculumPeriodUseCase,
    private val reorderPeriods: ReorderCurriculumPeriodsUseCase,
    private val deletePeriod: DeleteCurriculumPeriodUseCase,
    private val reorderSubjects: ReorderCurriculumSubjectsUseCase,
    private val deleteSubject: DeleteCurriculumSubjectUseCase,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<EditorUiState> = reloads.flatMapLatest {
        observePlan()
            .map { state ->
                val plan = (state as? CurriculumPlanState.Ready)?.plan?.toUi()
                if (plan != null && plan.isEditable) EditorUiState.Content(plan) else EditorUiState.NotEditable
            }
            .onStart { emit(EditorUiState.Loading) }
            .catch { emit(EditorUiState.Error) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditorUiState.Loading)

    private val _dialogs = MutableStateFlow(EditorDialogs())
    val dialogs: StateFlow<EditorDialogs> = _dialogs.asStateFlow()

    private val plan: CurriculumPlanUi? get() = (uiState.value as? EditorUiState.Content)?.plan

    fun retry() {
        reloads.value++
    }

    // ---- Períodos ----

    fun openNewPeriod() = _dialogs.update { it.copy(periodForm = PeriodFormState()) }

    fun openEditPeriod(periodId: String) {
        val section = plan?.sections?.firstOrNull { it.periodId == periodId } ?: return
        _dialogs.update {
            it.copy(periodForm = PeriodFormState(periodId, section.periodName.orEmpty(), section.periodType ?: PeriodType.OTHER))
        }
    }

    fun onPeriodNameChange(name: String) = _dialogs.update { d ->
        d.copy(periodForm = d.periodForm?.copy(name = name, nameRequired = false))
    }

    fun onPeriodTypeChange(type: PeriodType) = _dialogs.update { d -> d.copy(periodForm = d.periodForm?.copy(type = type)) }

    fun dismissPeriodForm() = _dialogs.update { it.copy(periodForm = null) }

    fun savePeriod() {
        val form = _dialogs.value.periodForm ?: return
        val versionId = plan?.versionId ?: return
        perform {
            val result = if (form.periodId == null) {
                addPeriod(versionId, form.name, form.type)
            } else {
                updatePeriod(form.periodId, form.name, form.type)
            }
            when (result) {
                is CurriculumResult.Success -> _dialogs.update { it.copy(periodForm = null) }
                is CurriculumResult.Invalid -> _dialogs.update { d ->
                    d.copy(periodForm = d.periodForm?.copy(nameRequired = CurriculumValidationError.PERIOD_NAME_REQUIRED in result.errors))
                }
                else -> _dialogs.update { it.copy(message = EditorMessage.Failed) }
            }
        }
    }

    /** Sube ([delta] = -1) o baja (+1) un período una posición. */
    fun movePeriod(periodId: String, delta: Int) {
        val current = plan ?: return
        val ids = current.sections.mapNotNull { it.periodId }
        val reordered = ids.moved(periodId, delta) ?: return
        perform { reportIfFailed(reorderPeriods(current.versionId, reordered)) }
    }

    // ---- Asignaturas ----

    /** Sube o baja una asignatura dentro de su período. */
    fun moveSubject(curriculumSubjectId: String, delta: Int) {
        val current = plan ?: return
        val section = current.sections.firstOrNull { s -> s.subjects.any { it.curriculumSubjectId == curriculumSubjectId } } ?: return
        val reordered = section.subjects.map { it.curriculumSubjectId }.moved(curriculumSubjectId, delta) ?: return
        perform { reportIfFailed(reorderSubjects(current.versionId, section.periodId, reordered)) }
    }

    // ---- Eliminación con confirmación ----

    /** Pide confirmación; si se pide desde el formulario de período, este se cierra. */
    fun requestDelete(target: DeleteTarget) = _dialogs.update { it.copy(pendingDelete = target, periodForm = null) }

    fun dismissDelete() = _dialogs.update { it.copy(pendingDelete = null) }

    fun confirmDelete() {
        val target = _dialogs.value.pendingDelete ?: return
        _dialogs.update { it.copy(pendingDelete = null) }
        perform {
            reportIfFailed(
                when (target) {
                    is DeleteTarget.Period -> deletePeriod(target.periodId)
                    is DeleteTarget.Subject -> deleteSubject(target.curriculumSubjectId)
                },
            )
        }
    }

    fun dismissMessage() = _dialogs.update { it.copy(message = null) }

    private fun reportIfFailed(result: CurriculumResult<*>) {
        when (result) {
            is CurriculumResult.Success -> Unit
            is CurriculumResult.Blocked -> _dialogs.update { it.copy(message = EditorMessage.Blocked(result.reason, result.relatedNames)) }
            else -> _dialogs.update { it.copy(message = EditorMessage.Failed) }
        }
    }

    /** Ejecuta una operación sin solaparla con otra y convierte un fallo inesperado en mensaje. */
    private fun perform(block: suspend () -> Unit) {
        if (_dialogs.value.isBusy) return
        _dialogs.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _dialogs.update { it.copy(message = EditorMessage.Failed) }
            } finally {
                _dialogs.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun List<String>.moved(id: String, delta: Int): List<String>? {
        val from = indexOf(id)
        val to = from + delta
        if (from < 0 || to !in indices) return null
        return toMutableList().apply { add(to, removeAt(from)) }
    }
}
