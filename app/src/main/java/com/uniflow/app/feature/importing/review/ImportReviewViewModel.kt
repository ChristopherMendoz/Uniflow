package com.uniflow.app.feature.importing.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.ImportReviewStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.usecase.importing.ConfirmImportResult
import com.uniflow.app.domain.usecase.importing.ConfirmImportUseCase
import com.uniflow.app.domain.usecase.importing.DiscardImportReviewUseCase
import com.uniflow.app.domain.usecase.importing.DraftProblem
import com.uniflow.app.domain.usecase.importing.GetImportReviewUseCase
import com.uniflow.app.domain.usecase.importing.ImportDraftCheck
import com.uniflow.app.domain.usecase.importing.ImportDraftEditor
import com.uniflow.app.domain.usecase.importing.ImportResult
import com.uniflow.app.domain.usecase.importing.SaveImportDraftUseCase
import com.uniflow.app.feature.importing.navigation.ImportReviewRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ImportReviewUiState {
    data object Loading : ImportReviewUiState

    /** La revisión ya no existe o ya se cerró (confirmada o descartada). */
    data object NotFound : ImportReviewUiState

    /** El borrador guardado no se puede leer, o falló la lectura: se puede reintentar o descartar. */
    data object Error : ImportReviewUiState

    data class Ready(
        val draft: ExtractionResult,
        /** Lo que impide guardar; vacío si se puede confirmar. */
        val problems: List<DraftProblem>,
        val isConfirming: Boolean = false,
        val confirmFailed: Boolean = false,
        /** La última corrección no se pudo guardar en el dispositivo (se reintenta con la siguiente). */
        val saveFailed: Boolean = false,
    ) : ImportReviewUiState
}

enum class ImportReviewOutcome { CONFIRMED, DISCARDED }

/**
 * Revisión del pensum importado (#50). Cada corrección se aplica al borrador en memoria y se
 * guarda en el dispositivo, así que cerrar la app no la pierde. Nada llega al pensum hasta
 * confirmar; descartar borra el borrador sin tocar el pensum.
 */
@HiltViewModel
class ImportReviewViewModel @Inject constructor(
    private val getReview: GetImportReviewUseCase,
    private val saveDraft: SaveImportDraftUseCase,
    private val confirmImport: ConfirmImportUseCase,
    private val discardReview: DiscardImportReviewUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val programId: String = checkNotNull(savedStateHandle[ImportReviewRoute.ARG_PROGRAM_ID])
    private val reviewId: String = checkNotNull(savedStateHandle[ImportReviewRoute.ARG_REVIEW_ID])

    private val _uiState = MutableStateFlow<ImportReviewUiState>(ImportReviewUiState.Loading)
    val uiState: StateFlow<ImportReviewUiState> = _uiState.asStateFlow()

    private val _outcome = MutableStateFlow<ImportReviewOutcome?>(null)
    val outcome: StateFlow<ImportReviewOutcome?> = _outcome.asStateFlow()

    private var saveJob: Job? = null

    init {
        load()
    }

    fun retry() {
        if (_uiState.value == ImportReviewUiState.Error) load()
    }

    private fun load() {
        _uiState.value = ImportReviewUiState.Loading
        viewModelScope.launch {
            _uiState.value = try {
                when (val result = getReview(programId, reviewId)) {
                    is ImportResult.Success -> if (result.value.status == ImportReviewStatus.IN_REVIEW) ready(result.value.draft) else ImportReviewUiState.NotFound
                    is ImportResult.Invalid -> ImportReviewUiState.Error
                    ImportResult.NotFound -> ImportReviewUiState.NotFound
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ImportReviewUiState.Error
            }
        }
    }

    private fun ready(draft: ExtractionResult) = ImportReviewUiState.Ready(draft, ImportDraftCheck.problems(draft))

    // ---- Correcciones ----

    fun onRenameCurriculum(name: String) = edit { ImportDraftEditor.renameCurriculum(it, name) }

    fun onEditPeriod(periodKey: String, name: String, type: PeriodType) = edit { ImportDraftEditor.editPeriod(it, periodKey, name, type) }

    fun onSetMissingPeriodTypes(type: PeriodType) = edit { ImportDraftEditor.setMissingPeriodTypes(it, type) }

    /** Guarda lo editado en el diálogo de la asignatura de una vez (nombre, código y período). */
    fun onEditSubject(subjectKey: String, name: String, code: String?, periodKey: String?) = edit { draft ->
        val edited = ImportDraftEditor.editSubject(draft, subjectKey, name, code)
        val currentPeriod = edited.curriculum.periods.firstOrNull { p -> p.subjects.any { it.key == subjectKey } }?.key
        if (currentPeriod == periodKey) edited else ImportDraftEditor.moveSubject(edited, subjectKey, periodKey)
    }

    fun onMarkReviewed(subjectKey: String) = edit { ImportDraftEditor.markReviewed(it, subjectKey) }

    fun onSetSkipped(subjectKey: String, skipped: Boolean) = edit { ImportDraftEditor.setSkipped(it, subjectKey, skipped) }

    fun onRemoveRequirement(subjectKey: String, index: Int) = edit { ImportDraftEditor.removeRequirement(it, subjectKey, index) }

    fun onResolveRequirement(subjectKey: String, index: Int, requiredKey: String) =
        edit { ImportDraftEditor.resolveRequirement(it, subjectKey, index, requiredKey) }

    fun onSetRequirementKind(subjectKey: String, index: Int, kind: RequirementKind) =
        edit { ImportDraftEditor.setRequirementKind(it, subjectKey, index, kind) }

    fun onAddRequirement(subjectKey: String, requiredKey: String, kind: RequirementKind) =
        edit { ImportDraftEditor.addRequirement(it, subjectKey, requiredKey, kind) }

    private fun edit(transform: (ExtractionResult) -> ExtractionResult) {
        val current = _uiState.value as? ImportReviewUiState.Ready ?: return
        if (current.isConfirming || _outcome.value != null) return
        val draft = transform(current.draft)
        _uiState.value = current.copy(draft = draft, problems = ImportDraftCheck.problems(draft), confirmFailed = false)
        // Solo importa la última versión: una escritura anterior en curso se cancela.
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            val saved = try {
                saveDraft(programId, reviewId, draft) is ImportResult.Success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            _uiState.update { (it as? ImportReviewUiState.Ready)?.copy(saveFailed = !saved) ?: it }
        }
    }

    // ---- Confirmar o descartar ----

    /** [versionLabel]: etiqueta de la versión del pensum creado, ya traducida por la pantalla. */
    fun onConfirm(versionLabel: String) {
        val current = _uiState.value as? ImportReviewUiState.Ready ?: return
        if (current.isConfirming || current.problems.isNotEmpty() || _outcome.value != null) return
        _uiState.value = current.copy(isConfirming = true, confirmFailed = false)
        viewModelScope.launch {
            saveJob?.join()
            val result = try {
                confirmImport(programId, reviewId, current.draft, versionLabel)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ConfirmImportResult.Failed
            }
            when (result) {
                is ConfirmImportResult.Success -> _outcome.value = ImportReviewOutcome.CONFIRMED
                is ConfirmImportResult.Blocked -> _uiState.value = current.copy(problems = result.problems)
                ConfirmImportResult.NotFound -> _uiState.value = ImportReviewUiState.NotFound
                ConfirmImportResult.Failed -> _uiState.value = current.copy(confirmFailed = true)
            }
        }
    }

    /** Borra el borrador. El pensum del programa no cambia. */
    fun onDiscard() {
        if (_outcome.value != null) return
        val current = _uiState.value
        if (current is ImportReviewUiState.Ready && current.isConfirming) return
        saveJob?.cancel()
        viewModelScope.launch {
            try {
                discardReview(programId, reviewId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Si no se pudo borrar, el borrador queda guardado sin efecto en el pensum: se sale igual.
            }
            _outcome.value = ImportReviewOutcome.DISCARDED
        }
    }
}
