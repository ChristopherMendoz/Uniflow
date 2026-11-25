package com.uniflow.app.feature.curriculum.requirements

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.curriculum.AddRequirementGroupUseCase
import com.uniflow.app.domain.usecase.curriculum.AddSubjectEquivalenceUseCase
import com.uniflow.app.domain.usecase.curriculum.ConditionInput
import com.uniflow.app.domain.usecase.curriculum.DeleteRequirementGroupUseCase
import com.uniflow.app.domain.usecase.curriculum.ObserveSubjectRequirementsUseCase
import com.uniflow.app.domain.usecase.curriculum.RemoveSubjectEquivalenceUseCase
import com.uniflow.app.domain.usecase.curriculum.RequirementError
import com.uniflow.app.domain.usecase.curriculum.RequirementResult
import com.uniflow.app.domain.usecase.curriculum.RequirementWarning
import com.uniflow.app.domain.usecase.curriculum.SubjectRequirements
import com.uniflow.app.domain.usecase.curriculum.UpdateRequirementGroupUseCase
import com.uniflow.app.feature.curriculum.navigation.SubjectRequirementsRoute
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

sealed interface RequirementsUiState {
    data object Loading : RequirementsUiState
    data object Error : RequirementsUiState

    /** La asignatura no pertenece al plan del programa actual. */
    data object NotFound : RequirementsUiState
    data class Content(val data: SubjectRequirements) : RequirementsUiState
}

/** Alternativa en edición: asignatura requerida → tipo de condición. Nueva si [groupId] es nulo. */
data class AlternativeEditorState(
    val groupId: String? = null,
    val selections: Map<String, RequirementKind> = emptyMap(),
    val errors: List<RequirementError> = emptyList(),
)

sealed interface RequirementsMessage {
    /** Guardado con avisos (asignaturas requeridas en un período igual o posterior). */
    data class Warnings(val names: List<String>) : RequirementsMessage
    data object Failed : RequirementsMessage
}

data class RequirementsDialogs(
    val editor: AlternativeEditorState? = null,
    /** Índice (desde 1) y ID de la alternativa pendiente de confirmar su eliminación. */
    val pendingDelete: Pair<Int, String>? = null,
    val equivalencePickerOpen: Boolean = false,
    val message: RequirementsMessage? = null,
    val isBusy: Boolean = false,
)

/** Edita las alternativas de requisitos (OR de grupos AND) y las equivalencias de una asignatura. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SubjectRequirementsViewModel @Inject constructor(
    observeRequirements: ObserveSubjectRequirementsUseCase,
    private val addGroup: AddRequirementGroupUseCase,
    private val updateGroup: UpdateRequirementGroupUseCase,
    private val deleteGroup: DeleteRequirementGroupUseCase,
    private val addEquivalence: AddSubjectEquivalenceUseCase,
    private val removeEquivalence: RemoveSubjectEquivalenceUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val curriculumSubjectId: String = checkNotNull(savedStateHandle[SubjectRequirementsRoute.ARG_ID])
    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<RequirementsUiState> = reloads.flatMapLatest {
        observeRequirements(curriculumSubjectId)
            .map { data -> if (data == null) RequirementsUiState.NotFound else RequirementsUiState.Content(data) }
            .onStart { emit(RequirementsUiState.Loading) }
            .catch { emit(RequirementsUiState.Error) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RequirementsUiState.Loading)

    private val _dialogs = MutableStateFlow(RequirementsDialogs())
    val dialogs: StateFlow<RequirementsDialogs> = _dialogs.asStateFlow()

    private val data: SubjectRequirements? get() = (uiState.value as? RequirementsUiState.Content)?.data

    fun retry() {
        reloads.value++
    }

    // ---- Alternativas ----

    fun openNewAlternative() = _dialogs.update { it.copy(editor = AlternativeEditorState()) }

    fun openAlternative(groupId: String) {
        val group = data?.groups?.firstOrNull { it.id == groupId } ?: return
        _dialogs.update {
            it.copy(editor = AlternativeEditorState(groupId, group.conditions.associate { c -> c.requiredCurriculumSubjectId to c.kind }))
        }
    }

    /** Marca o desmarca una asignatura con un tipo; volver a pulsar el mismo tipo la desmarca. */
    fun toggle(curriculumSubjectId: String, kind: RequirementKind) = _dialogs.update { d ->
        val editor = d.editor ?: return@update d
        val selections = if (editor.selections[curriculumSubjectId] == kind) {
            editor.selections - curriculumSubjectId
        } else {
            editor.selections + (curriculumSubjectId to kind)
        }
        d.copy(editor = editor.copy(selections = selections, errors = emptyList()))
    }

    fun dismissEditor() = _dialogs.update { it.copy(editor = null) }

    fun saveAlternative() {
        val editor = _dialogs.value.editor ?: return
        val conditions = editor.selections.map { (id, kind) -> ConditionInput(id, kind) }
        perform {
            val result = if (editor.groupId == null) addGroup(curriculumSubjectId, conditions) else updateGroup(editor.groupId, conditions)
            when (result) {
                is RequirementResult.Success -> _dialogs.update {
                    val names = result.warnings.filterIsInstance<RequirementWarning.RequiredNotBefore>()
                        .mapNotNull { w -> data?.nameOf(w.curriculumSubjectId) }
                    it.copy(editor = null, message = RequirementsMessage.Warnings(names).takeIf { names.isNotEmpty() })
                }
                // Errores de validación (ciclo, vacío, referencias): se muestran en el editor y no se guarda nada.
                is RequirementResult.Invalid -> _dialogs.update { d -> d.copy(editor = d.editor?.copy(errors = result.errors)) }
                else -> _dialogs.update { it.copy(message = RequirementsMessage.Failed) }
            }
        }
    }

    fun requestDeleteAlternative(index: Int, groupId: String) = _dialogs.update { it.copy(pendingDelete = index to groupId) }

    fun dismissDelete() = _dialogs.update { it.copy(pendingDelete = null) }

    fun confirmDelete() {
        val (_, groupId) = _dialogs.value.pendingDelete ?: return
        _dialogs.update { it.copy(pendingDelete = null) }
        perform { if (deleteGroup(groupId) !is RequirementResult.Success) _dialogs.update { it.copy(message = RequirementsMessage.Failed) } }
    }

    // ---- Equivalencias ----

    fun openEquivalencePicker() = _dialogs.update { it.copy(equivalencePickerOpen = true) }

    fun dismissEquivalencePicker() = _dialogs.update { it.copy(equivalencePickerOpen = false) }

    fun addEquivalenceWith(equivalentCurriculumSubjectId: String) {
        _dialogs.update { it.copy(equivalencePickerOpen = false) }
        perform {
            if (addEquivalence(curriculumSubjectId, equivalentCurriculumSubjectId) !is RequirementResult.Success) {
                _dialogs.update { it.copy(message = RequirementsMessage.Failed) }
            }
        }
    }

    fun removeEquivalenceById(equivalenceId: String) = perform {
        if (removeEquivalence(equivalenceId) !is RequirementResult.Success) _dialogs.update { it.copy(message = RequirementsMessage.Failed) }
    }

    fun dismissMessage() = _dialogs.update { it.copy(message = null) }

    private fun perform(block: suspend () -> Unit) {
        if (_dialogs.value.isBusy) return
        _dialogs.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _dialogs.update { it.copy(message = RequirementsMessage.Failed) }
            } finally {
                _dialogs.update { it.copy(isBusy = false) }
            }
        }
    }
}
