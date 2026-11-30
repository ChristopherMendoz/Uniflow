package com.uniflow.app.feature.programs.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.DayShift
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import com.uniflow.app.domain.usecase.program.CreateStudentProgramUseCase
import com.uniflow.app.domain.usecase.program.DeleteStudentProgramUseCase
import com.uniflow.app.domain.usecase.program.GetStudentProgramUseCase
import com.uniflow.app.domain.usecase.program.ProgramDeleteResult
import com.uniflow.app.domain.usecase.program.ProgramInput
import com.uniflow.app.domain.usecase.program.ProgramResult
import com.uniflow.app.domain.usecase.program.ProgramValidationError
import com.uniflow.app.domain.usecase.program.ProgramValidator
import com.uniflow.app.domain.usecase.program.SetStudentProgramStatusUseCase
import com.uniflow.app.domain.usecase.program.UpdateStudentProgramUseCase
import com.uniflow.app.feature.programs.navigation.ProgramFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Valores editables del formulario, tal como los introduce el estudiante. */
data class ProgramFormFields(
    val name: String = "",
    val studyMode: StudyMode? = null,
    val dayShift: DayShift? = null,
    val startDate: LocalDate? = null,
    val expectedEndDate: LocalDate? = null,
)

enum class ProgramFormLoad { LOADING, READY, NOT_FOUND, ERROR }

enum class ProgramFormFailure {
    SAVE,
    ARCHIVE,
    DELETE,

    /** No se borra: tiene otros datos (períodos, tareas…); se puede archivar. */
    DELETE_HAS_DATA,
}

enum class ProgramFormOutcome { SAVED, ARCHIVED, DELETED }

data class ProgramFormUiState(
    val isEdit: Boolean,
    val load: ProgramFormLoad,
    val fields: ProgramFormFields = ProgramFormFields(),
    val nameRequired: Boolean = false,
    val studyModeRequired: Boolean = false,
    val endDateBeforeStart: Boolean = false,
    val isArchived: Boolean = false,
    /** Sin pensum: se ofrece eliminarlo (p. ej. creado por error). */
    val canDelete: Boolean = false,
    val isSaving: Boolean = false,
    val failure: ProgramFormFailure? = null,
    val hasUnsavedChanges: Boolean = false,
    /** Operación terminada: la pantalla debe cerrarse. */
    val outcome: ProgramFormOutcome? = null,
)

/**
 * Crea o edita un programa. Los campos se guardan en [SavedStateHandle] para no perder lo
 * escrito si el sistema destruye el proceso; las reglas las aplican los casos de uso.
 */
@HiltViewModel
class ProgramFormViewModel @Inject constructor(
    private val getProgram: GetStudentProgramUseCase,
    private val createProgram: CreateStudentProgramUseCase,
    private val updateProgram: UpdateStudentProgramUseCase,
    private val setProgramStatus: SetStudentProgramStatusUseCase,
    private val deleteProgram: DeleteStudentProgramUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val programId: String? = savedStateHandle[ProgramFormRoute.ARG_PROGRAM_ID]

    /** Valores guardados en la base (o vacíos al crear): referencia para detectar cambios. */
    private var initialFields = ProgramFormFields()

    private val _uiState = MutableStateFlow(
        ProgramFormUiState(
            isEdit = programId != null,
            load = if (programId == null) ProgramFormLoad.READY else ProgramFormLoad.LOADING,
        ),
    )
    val uiState: StateFlow<ProgramFormUiState> = _uiState.asStateFlow()

    init {
        if (programId == null) {
            restoreEditedFields()?.let { setFields(it) }
        } else {
            load(programId)
        }
    }

    fun retryLoad() {
        val id = programId ?: return
        if (_uiState.value.load == ProgramFormLoad.ERROR) load(id)
    }

    fun onNameChange(name: String) = editFields { it.copy(name = name) }.also {
        _uiState.update { it.copy(nameRequired = false) }
    }

    fun onStudyModeChange(mode: StudyMode) = editFields {
        // El horario solo aplica a la modalidad diurna.
        it.copy(studyMode = mode, dayShift = it.dayShift.takeIf { mode == StudyMode.DAY })
    }.also { _uiState.update { it.copy(studyModeRequired = false) } }

    fun onDayShiftChange(shift: DayShift?) = editFields { it.copy(dayShift = shift) }

    fun onStartDateChange(date: LocalDate?) = editFields { it.copy(startDate = date) }.also {
        _uiState.update { it.copy(endDateBeforeStart = false) }
    }

    fun onExpectedEndDateChange(date: LocalDate?) = editFields { it.copy(expectedEndDate = date) }.also {
        _uiState.update { it.copy(endDateBeforeStart = false) }
    }

    fun onSave() {
        val state = _uiState.value
        if (state.load != ProgramFormLoad.READY || state.isSaving || state.outcome != null) return
        val fields = state.fields

        val errors = ProgramValidator.validateFields(fields.name, fields.startDate, fields.expectedEndDate)
        val mode = fields.studyMode
        if (errors.isNotEmpty() || mode == null) {
            showErrors(errors, studyModeMissing = mode == null)
            return
        }

        val input = ProgramInput(
            name = fields.name,
            studyMode = mode,
            startDate = fields.startDate,
            expectedEndDate = fields.expectedEndDate,
            dayShift = fields.dayShift,
        )
        runOperation(ProgramFormFailure.SAVE, ProgramFormOutcome.SAVED) {
            if (programId == null) createProgram(input) else updateProgram(programId, input)
        }
    }

    fun onArchive() {
        val state = _uiState.value
        val id = programId ?: return
        if (state.load != ProgramFormLoad.READY || state.isArchived || state.isSaving || state.outcome != null) return
        runOperation(ProgramFormFailure.ARCHIVE, ProgramFormOutcome.ARCHIVED) { setProgramStatus.archive(id) }
    }

    fun onDelete() {
        val state = _uiState.value
        val id = programId ?: return
        if (state.load != ProgramFormLoad.READY || !state.canDelete || state.isSaving || state.outcome != null) return
        _uiState.update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            val result = try {
                deleteProgram(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _uiState.update { it.copy(isSaving = false) }
            when (result) {
                ProgramDeleteResult.DELETED -> _uiState.update { it.copy(outcome = ProgramFormOutcome.DELETED, hasUnsavedChanges = false) }
                ProgramDeleteResult.NOT_FOUND -> _uiState.update { it.copy(load = ProgramFormLoad.NOT_FOUND) }
                // Se le adoptó un pensum mientras tanto: ya no se ofrece.
                ProgramDeleteResult.HAS_CURRICULUM -> _uiState.update { it.copy(canDelete = false, failure = ProgramFormFailure.DELETE_HAS_DATA) }
                ProgramDeleteResult.HAS_DATA -> _uiState.update { it.copy(failure = ProgramFormFailure.DELETE_HAS_DATA) }
                null -> _uiState.update { it.copy(failure = ProgramFormFailure.DELETE) }
            }
        }
    }

    private fun runOperation(
        failure: ProgramFormFailure,
        outcome: ProgramFormOutcome,
        operation: suspend () -> ProgramResult,
    ) {
        _uiState.update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            val result = try {
                operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Fallo de almacenamiento: lo escrito se conserva y se puede reintentar.
                null
            }
            _uiState.update { it.copy(isSaving = false) }
            when (result) {
                is ProgramResult.Success -> {
                    initialFields = _uiState.value.fields
                    _uiState.update { it.copy(outcome = outcome, hasUnsavedChanges = false) }
                }
                is ProgramResult.Invalid -> showErrors(result.errors, studyModeMissing = false)
                ProgramResult.NotFound -> _uiState.update { it.copy(load = ProgramFormLoad.NOT_FOUND) }
                // Sin perfil no debería llegarse aquí (el onboarding lo crea): se trata como fallo.
                ProgramResult.ProfileMissing, null -> _uiState.update { it.copy(failure = failure) }
            }
        }
    }

    private fun showErrors(errors: Set<ProgramValidationError>, studyModeMissing: Boolean) {
        _uiState.update {
            it.copy(
                nameRequired = ProgramValidationError.NAME_REQUIRED in errors,
                endDateBeforeStart = ProgramValidationError.END_DATE_BEFORE_START_DATE in errors,
                studyModeRequired = studyModeMissing,
            )
        }
    }

    private fun load(id: String) {
        _uiState.update { it.copy(load = ProgramFormLoad.LOADING) }
        viewModelScope.launch {
            val program = try {
                getProgram(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(load = ProgramFormLoad.ERROR) }
                return@launch
            }
            if (program == null) {
                _uiState.update { it.copy(load = ProgramFormLoad.NOT_FOUND) }
                return@launch
            }
            // Si no se puede comprobar, no se ofrece: eliminar es la opción que no se deshace.
            val canDelete = try {
                deleteProgram.isOffered(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            initialFields = program.toFields()
            // Estado y campos en una sola actualización: nunca se ve un formulario listo pero vacío.
            val fields = restoreEditedFields() ?: initialFields
            _uiState.update {
                it.copy(
                    load = ProgramFormLoad.READY,
                    isArchived = program.status == ProgramStatus.ARCHIVED,
                    canDelete = canDelete,
                    fields = fields,
                    hasUnsavedChanges = fields != initialFields,
                )
            }
        }
    }

    private fun editFields(transform: (ProgramFormFields) -> ProgramFormFields) {
        if (_uiState.value.load != ProgramFormLoad.READY) return
        setFields(transform(_uiState.value.fields))
        _uiState.update { it.copy(failure = null) }
        saveEditedFields(_uiState.value.fields)
    }

    private fun setFields(fields: ProgramFormFields) {
        _uiState.update { it.copy(fields = fields, hasUnsavedChanges = fields != initialFields) }
    }

    private fun saveEditedFields(fields: ProgramFormFields) {
        savedStateHandle[KEY_EDITED] = true
        savedStateHandle[KEY_NAME] = fields.name
        savedStateHandle[KEY_MODE] = fields.studyMode?.name
        savedStateHandle[KEY_SHIFT] = fields.dayShift?.name
        savedStateHandle[KEY_START] = fields.startDate?.toEpochDay()
        savedStateHandle[KEY_END] = fields.expectedEndDate?.toEpochDay()
    }

    private fun restoreEditedFields(): ProgramFormFields? {
        if (savedStateHandle.get<Boolean>(KEY_EDITED) != true) return null
        return ProgramFormFields(
            name = savedStateHandle[KEY_NAME] ?: "",
            studyMode = savedStateHandle.get<String>(KEY_MODE)?.let(StudyMode::valueOf),
            dayShift = savedStateHandle.get<String>(KEY_SHIFT)?.let(DayShift::valueOf),
            startDate = savedStateHandle.get<Long>(KEY_START)?.let(LocalDate::ofEpochDay),
            expectedEndDate = savedStateHandle.get<Long>(KEY_END)?.let(LocalDate::ofEpochDay),
        )
    }

    private fun StudentProgram.toFields() = ProgramFormFields(
        name = customProgramName.orEmpty(),
        studyMode = studyMode,
        dayShift = dayShift,
        startDate = startDate,
        expectedEndDate = expectedEndDate,
    )

    private companion object {
        const val KEY_EDITED = "program_form_edited"
        const val KEY_NAME = "program_form_name"
        const val KEY_MODE = "program_form_mode"
        const val KEY_SHIFT = "program_form_shift"
        const val KEY_START = "program_form_start"
        const val KEY_END = "program_form_end"
    }
}
