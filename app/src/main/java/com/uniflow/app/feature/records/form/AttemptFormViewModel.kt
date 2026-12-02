package com.uniflow.app.feature.records.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.usecase.record.AcademicRecordResult
import com.uniflow.app.domain.usecase.record.AttemptContext
import com.uniflow.app.domain.usecase.record.AttemptInput
import com.uniflow.app.domain.usecase.record.AttemptValidationError
import com.uniflow.app.domain.usecase.record.ElectiveOptionCheck
import com.uniflow.app.domain.usecase.record.DeleteLastAttemptUseCase
import com.uniflow.app.domain.usecase.record.GetAttemptContextUseCase
import com.uniflow.app.domain.usecase.record.RegisterAttemptUseCase
import com.uniflow.app.domain.usecase.record.UpdateAttemptUseCase
import com.uniflow.app.feature.records.navigation.AttemptFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Valores editables, tal como los introduce el estudiante. */
data class AttemptFormFields(
    val status: AttemptStatus = AttemptStatus.IN_PROGRESS,
    /** `null` = sin período. */
    val periodId: String? = null,
    val notes: String = "",
    /** Opción elegida de una asignatura de elegir (#155); `null` = sin indicar. */
    val electiveChoice: String? = null,
)

/** Período elegible en el formulario. */
data class PeriodOptionUi(
    val id: String,
    val name: String,
    /** Según el plan, la asignatura no se ofrece en la parte del año de este período (#92). */
    val notOffered: Boolean = false,
)

enum class AttemptFormLoad {
    LOADING,
    READY,
    NOT_FOUND,
    ERROR,

    /** No se puede registrar otro intento: hay uno en curso o la asignatura ya está aprobada. */
    BLOCKED,
}

enum class AttemptFormFailure { SAVE, DELETE, BLOCKED }

data class AttemptFormUiState(
    val isEdit: Boolean,
    val load: AttemptFormLoad = AttemptFormLoad.LOADING,
    val subjectName: String = "",
    /** Número del intento que se registra o corrige. */
    val attemptNumber: Int = 1,
    /** Resultados que se pueden elegir: un intento anterior solo puede ser reprobado o retirado. */
    val statusOptions: List<AttemptStatus> = AttemptStatus.entries,
    /** Períodos del programa que no usa otro intento de la asignatura. */
    val periodOptions: List<PeriodOptionUi> = emptyList(),
    /** Opciones entre las que se elige (optativas); vacío si la asignatura no es de elegir. */
    val electiveOptions: List<String> = emptyList(),
    /** Requisitos propios de cada opción y si se cumplen (#156); solo un aviso. */
    val electiveChecks: Map<String, ElectiveOptionCheck> = emptyMap(),
    val fields: AttemptFormFields = AttemptFormFields(),
    /** Solo se elimina el último intento. */
    val canDelete: Boolean = false,
    val periodError: Boolean = false,
    val statusError: Boolean = false,
    val isSaving: Boolean = false,
    val failure: AttemptFormFailure? = null,
    val hasUnsavedChanges: Boolean = false,
    /** Guardado o eliminado: la pantalla debe cerrarse. */
    val finished: Boolean = false,
)

/**
 * Registra o corrige un intento de una asignatura. Las reglas (qué se puede añadir, editar o
 * borrar) las aplican los casos de uso; el formulario solo ofrece las opciones válidas.
 */
@HiltViewModel
class AttemptFormViewModel @Inject constructor(
    private val getContext: GetAttemptContextUseCase,
    private val registerAttempt: RegisterAttemptUseCase,
    private val updateAttempt: UpdateAttemptUseCase,
    private val deleteLastAttempt: DeleteLastAttemptUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val programId: String = checkNotNull(savedStateHandle[AttemptFormRoute.ARG_PROGRAM_ID])
    private val subjectId: String = checkNotNull(savedStateHandle[AttemptFormRoute.ARG_SUBJECT_ID])
    private val attemptId: String? = savedStateHandle[AttemptFormRoute.ARG_ATTEMPT_ID]

    private var initialFields = AttemptFormFields()

    private val _uiState = MutableStateFlow(AttemptFormUiState(isEdit = attemptId != null))
    val uiState: StateFlow<AttemptFormUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retryLoad() {
        if (_uiState.value.load == AttemptFormLoad.ERROR) load()
    }

    fun onStatusChange(status: AttemptStatus) = editFields { it.copy(status = status) }.also {
        _uiState.update { it.copy(statusError = false) }
    }

    fun onPeriodChange(periodId: String?) = editFields { it.copy(periodId = periodId) }.also {
        _uiState.update { it.copy(periodError = false) }
    }

    fun onNotesChange(notes: String) = editFields { it.copy(notes = notes) }

    fun onElectiveChoiceChange(choice: String?) = editFields { it.copy(electiveChoice = choice) }

    fun onSave() {
        val fields = _uiState.value.fields
        val input = AttemptInput(fields.periodId, fields.status, fields.notes, fields.electiveChoice)
        runOperation(AttemptFormFailure.SAVE) {
            val result = if (attemptId == null) registerAttempt(programId, subjectId, input) else updateAttempt(attemptId, input)
            when (result) {
                is AcademicRecordResult.Success -> finish()
                is AcademicRecordResult.Invalid -> showErrors(result.errors)
                AcademicRecordResult.NotFound -> _uiState.update { it.copy(load = AttemptFormLoad.NOT_FOUND) }
            }
        }
    }

    fun onDelete() {
        val id = attemptId ?: return
        if (!_uiState.value.canDelete) return
        runOperation(AttemptFormFailure.DELETE) {
            when (deleteLastAttempt(id)) {
                is AcademicRecordResult.Success, AcademicRecordResult.NotFound -> finish()
                is AcademicRecordResult.Invalid -> _uiState.update { it.copy(failure = AttemptFormFailure.DELETE) }
            }
        }
    }

    fun dismissFailure() = _uiState.update { it.copy(failure = null) }

    private fun showErrors(errors: Set<AttemptValidationError>) {
        val blocked = errors.any {
            it == AttemptValidationError.ATTEMPT_IN_PROGRESS ||
                it == AttemptValidationError.ALREADY_APPROVED ||
                it == AttemptValidationError.SUBJECT_NOT_IN_PROGRAM ||
                it == AttemptValidationError.NOT_LAST_ATTEMPT
        }
        _uiState.update {
            it.copy(
                periodError = AttemptValidationError.PERIOD_ALREADY_USED in errors || AttemptValidationError.PERIOD_NOT_IN_PROGRAM in errors,
                statusError = AttemptValidationError.STATUS_ONLY_FOR_LAST in errors,
                failure = if (blocked) AttemptFormFailure.BLOCKED else null,
            )
        }
    }

    private fun runOperation(failure: AttemptFormFailure, operation: suspend () -> Unit) {
        val state = _uiState.value
        if (state.load != AttemptFormLoad.READY || state.isSaving || state.finished) return
        _uiState.update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            try {
                operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Fallo de almacenamiento: lo elegido se conserva y se puede reintentar.
                _uiState.update { it.copy(failure = failure) }
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    private fun finish() {
        initialFields = _uiState.value.fields
        _uiState.update { it.copy(finished = true, hasUnsavedChanges = false) }
    }

    private fun load() {
        _uiState.update { it.copy(load = AttemptFormLoad.LOADING) }
        viewModelScope.launch {
            val context = try {
                getContext(programId, subjectId, attemptId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(load = AttemptFormLoad.ERROR) }
                return@launch
            }
            if (context == null) {
                _uiState.update { it.copy(load = AttemptFormLoad.NOT_FOUND) }
                return@launch
            }
            applyContext(context)
        }
    }

    private fun applyContext(context: AttemptContext) {
        val attempts = context.history?.attempts.orEmpty()
        val last = attempts.lastOrNull()
        val editing = context.attempt
        val blocked = editing == null && (last?.status == AttemptStatus.IN_PROGRESS || last?.status?.isApproved == true)

        // Un período ya usado por otro intento de la asignatura no se ofrece.
        val usedByOthers = attempts.filter { it.id != editing?.id }.mapNotNull { it.academicPeriodId }.toSet()
        val periodOptions = context.periods.filter { it.id !in usedByOthers }.map {
            PeriodOptionUi(it.id, it.name, notOffered = OfferingRule.isOffered(context.curricularPeriod, it) == false)
        }

        initialFields = if (editing != null) {
            AttemptFormFields(editing.status, editing.academicPeriodId, editing.notes.orEmpty(), editing.electiveChoice)
        } else {
            // Propuesta para un intento nuevo: en curso, en el período en curso más reciente.
            val current = context.periods.lastOrNull { it.status == AcademicPeriodStatus.IN_PROGRESS && it.id !in usedByOthers }
            AttemptFormFields(AttemptStatus.IN_PROGRESS, current?.id)
        }
        val fields = restoreEditedFields() ?: initialFields
        _uiState.update {
            it.copy(
                load = if (blocked) AttemptFormLoad.BLOCKED else AttemptFormLoad.READY,
                subjectName = context.subjectName,
                attemptNumber = editing?.attemptNumber ?: ((last?.attemptNumber ?: 0) + 1),
                statusOptions = if (context.isLastAttempt) AttemptStatus.entries else listOf(AttemptStatus.FAILED, AttemptStatus.WITHDRAWN),
                periodOptions = periodOptions,
                electiveOptions = context.electiveOptions,
                electiveChecks = context.electiveRequirementChecks,
                canDelete = editing != null && context.isLastAttempt,
                fields = fields,
                hasUnsavedChanges = fields != initialFields,
            )
        }
    }

    private fun editFields(transform: (AttemptFormFields) -> AttemptFormFields) {
        if (_uiState.value.load != AttemptFormLoad.READY) return
        val fields = transform(_uiState.value.fields)
        _uiState.update { it.copy(fields = fields, hasUnsavedChanges = fields != initialFields, failure = null) }
        savedStateHandle[KEY_EDITED] = true
        savedStateHandle[KEY_STATUS] = fields.status.name
        savedStateHandle[KEY_PERIOD] = fields.periodId
        savedStateHandle[KEY_NOTES] = fields.notes
        savedStateHandle[KEY_ELECTIVE] = fields.electiveChoice
    }

    private fun restoreEditedFields(): AttemptFormFields? {
        if (savedStateHandle.get<Boolean>(KEY_EDITED) != true) return null
        return AttemptFormFields(
            status = savedStateHandle.get<String>(KEY_STATUS)?.let(AttemptStatus::valueOf) ?: AttemptStatus.IN_PROGRESS,
            periodId = savedStateHandle[KEY_PERIOD],
            notes = savedStateHandle[KEY_NOTES] ?: "",
            electiveChoice = savedStateHandle[KEY_ELECTIVE],
        )
    }

    private companion object {
        const val KEY_EDITED = "attempt_form_edited"
        const val KEY_STATUS = "attempt_form_status"
        const val KEY_PERIOD = "attempt_form_period"
        const val KEY_NOTES = "attempt_form_notes"
        const val KEY_ELECTIVE = "attempt_form_elective"
    }
}
