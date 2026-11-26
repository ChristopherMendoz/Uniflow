package com.uniflow.app.feature.records.transfer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.transfer.CreditTransferError
import com.uniflow.app.domain.usecase.transfer.CreditTransferInput
import com.uniflow.app.domain.usecase.transfer.CreditTransferResult
import com.uniflow.app.domain.usecase.transfer.DeleteCreditTransferUseCase
import com.uniflow.app.domain.usecase.transfer.GetCreditTransferUseCase
import com.uniflow.app.domain.usecase.transfer.RegisterCreditTransferUseCase
import com.uniflow.app.domain.usecase.transfer.UpdateCreditTransferUseCase
import com.uniflow.app.feature.records.navigation.TransferFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class TransferFormFields(
    val institution: String = "",
    val sourceSubjectName: String = "",
    val resolutionDate: LocalDate? = null,
    val notes: String = "",
)

enum class TransferFormLoad { LOADING, READY, ERROR }

enum class TransferFormFailure { SAVE, DELETE, BLOCKED }

data class TransferFormUiState(
    val load: TransferFormLoad = TransferFormLoad.LOADING,
    /** Corrige una convalidación existente. */
    val isEdit: Boolean = false,
    val fields: TransferFormFields = TransferFormFields(),
    val institutionRequired: Boolean = false,
    val isSaving: Boolean = false,
    val failure: TransferFormFailure? = null,
    val hasUnsavedChanges: Boolean = false,
    val finished: Boolean = false,
)

/** Registra, corrige o elimina la convalidación de una asignatura (#27). */
@HiltViewModel
class TransferFormViewModel @Inject constructor(
    private val getTransfer: GetCreditTransferUseCase,
    private val registerTransfer: RegisterCreditTransferUseCase,
    private val updateTransfer: UpdateCreditTransferUseCase,
    private val deleteTransfer: DeleteCreditTransferUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val programId: String = checkNotNull(savedStateHandle[TransferFormRoute.ARG_PROGRAM_ID])
    private val subjectId: String = checkNotNull(savedStateHandle[TransferFormRoute.ARG_SUBJECT_ID])

    private var transferId: String? = null
    private var initialFields = TransferFormFields()

    private val _uiState = MutableStateFlow(TransferFormUiState())
    val uiState: StateFlow<TransferFormUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retryLoad() {
        if (_uiState.value.load == TransferFormLoad.ERROR) load()
    }

    fun onInstitutionChange(value: String) = edit { it.copy(institution = value) }.also { _uiState.update { it.copy(institutionRequired = false) } }
    fun onSourceSubjectChange(value: String) = edit { it.copy(sourceSubjectName = value) }
    fun onResolutionDateChange(value: LocalDate?) = edit { it.copy(resolutionDate = value) }
    fun onNotesChange(value: String) = edit { it.copy(notes = value) }

    fun onSave() {
        val fields = _uiState.value.fields
        val input = CreditTransferInput(fields.institution, fields.sourceSubjectName, fields.resolutionDate, fields.notes)
        run(TransferFormFailure.SAVE) {
            val id = transferId
            when (val result = if (id == null) registerTransfer(programId, subjectId, input) else updateTransfer(id, input)) {
                is CreditTransferResult.Success -> finish()
                is CreditTransferResult.Invalid -> _uiState.update {
                    it.copy(
                        institutionRequired = CreditTransferError.INSTITUTION_REQUIRED in result.errors,
                        failure = TransferFormFailure.BLOCKED.takeIf { (result.errors - CreditTransferError.INSTITUTION_REQUIRED).isNotEmpty() },
                    )
                }
                CreditTransferResult.NotFound -> _uiState.update { it.copy(failure = TransferFormFailure.SAVE) }
            }
        }
    }

    fun onDelete() {
        val id = transferId ?: return
        run(TransferFormFailure.DELETE) {
            when (deleteTransfer(id)) {
                is CreditTransferResult.Success, CreditTransferResult.NotFound -> finish()
                is CreditTransferResult.Invalid -> _uiState.update { it.copy(failure = TransferFormFailure.DELETE) }
            }
        }
    }

    private fun run(failure: TransferFormFailure, block: suspend () -> Unit) {
        val state = _uiState.value
        if (state.load != TransferFormLoad.READY || state.isSaving || state.finished) return
        _uiState.update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(failure = failure) }
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    private fun finish() = _uiState.update { it.copy(finished = true, hasUnsavedChanges = false) }

    private fun load() {
        _uiState.update { it.copy(load = TransferFormLoad.LOADING) }
        viewModelScope.launch {
            val existing = try {
                getTransfer(programId, subjectId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(load = TransferFormLoad.ERROR) }
                return@launch
            }
            transferId = existing?.id
            initialFields = existing?.let {
                TransferFormFields(it.sourceInstitution, it.sourceSubjectName.orEmpty(), it.resolutionDate, it.notes.orEmpty())
            } ?: TransferFormFields()
            _uiState.update { it.copy(load = TransferFormLoad.READY, isEdit = existing != null, fields = initialFields) }
        }
    }

    private fun edit(transform: (TransferFormFields) -> TransferFormFields) {
        if (_uiState.value.load != TransferFormLoad.READY) return
        val fields = transform(_uiState.value.fields)
        _uiState.update { it.copy(fields = fields, hasUnsavedChanges = fields != initialFields, failure = null) }
    }
}
