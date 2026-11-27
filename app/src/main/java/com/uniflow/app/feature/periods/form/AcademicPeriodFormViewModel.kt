package com.uniflow.app.feature.periods.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import com.uniflow.app.domain.model.OfferingRule
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.usecase.period.AcademicPeriodInput
import com.uniflow.app.domain.usecase.period.AcademicPeriodResult
import com.uniflow.app.domain.usecase.period.AcademicPeriodValidationError
import com.uniflow.app.domain.usecase.period.CreateAcademicPeriodUseCase
import com.uniflow.app.domain.usecase.period.DeleteAcademicPeriodUseCase
import com.uniflow.app.domain.usecase.period.GetAcademicPeriodUseCase
import com.uniflow.app.domain.usecase.period.UpdateAcademicPeriodUseCase
import com.uniflow.app.domain.usecase.planning.CountPlannedInPeriodUseCase
import com.uniflow.app.domain.usecase.schedule.CountScheduleBlocksInPeriodUseCase
import com.uniflow.app.feature.periods.navigation.AcademicPeriodFormRoute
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
data class PeriodFormFields(
    val name: String = "",
    val periodType: PeriodType = PeriodType.SEMESTER,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val status: AcademicPeriodStatus = AcademicPeriodStatus.PLANNED,
    /** Parte del año; `null` = no aplica (#92). */
    val termOfYear: Int? = null,
)

enum class PeriodFormLoad { LOADING, READY, NOT_FOUND, ERROR }

enum class PeriodFormFailure {
    SAVE,
    DELETE,

    /** El período tiene intentos académicos: no se puede eliminar. */
    DELETE_BLOCKED,
}

data class PeriodFormUiState(
    val isEdit: Boolean,
    val load: PeriodFormLoad,
    val fields: PeriodFormFields = PeriodFormFields(),
    val nameRequired: Boolean = false,
    val nameDuplicate: Boolean = false,
    val endDateBeforeStart: Boolean = false,
    val isSaving: Boolean = false,
    val failure: PeriodFormFailure? = null,
    val hasUnsavedChanges: Boolean = false,
    /** Asignaturas planificadas en el período: se quitan si se elimina (#33). */
    val plannedCount: Int = 0,
    /** Bloques del horario del período: se quitan si se elimina (#37). */
    val scheduleBlockCount: Int = 0,
    /** Guardado o eliminado: la pantalla debe cerrarse. */
    val finished: Boolean = false,
)

/**
 * Crea, edita o elimina un período académico real. Lo escrito se guarda en [SavedStateHandle]
 * para no perderlo si el sistema destruye el proceso; las reglas las aplican los casos de uso.
 */
@HiltViewModel
class AcademicPeriodFormViewModel @Inject constructor(
    private val getPeriod: GetAcademicPeriodUseCase,
    private val createPeriod: CreateAcademicPeriodUseCase,
    private val updatePeriod: UpdateAcademicPeriodUseCase,
    private val deletePeriod: DeleteAcademicPeriodUseCase,
    private val countPlanned: CountPlannedInPeriodUseCase,
    private val countScheduleBlocks: CountScheduleBlocksInPeriodUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val programId: String = checkNotNull(savedStateHandle[AcademicPeriodFormRoute.ARG_PROGRAM_ID])
    private val periodId: String? = savedStateHandle[AcademicPeriodFormRoute.ARG_PERIOD_ID]

    /** Valores guardados en la base (o los predeterminados al crear): referencia para detectar cambios. */
    private var initialFields = PeriodFormFields()

    private val _uiState = MutableStateFlow(
        PeriodFormUiState(
            isEdit = periodId != null,
            load = if (periodId == null) PeriodFormLoad.READY else PeriodFormLoad.LOADING,
        ),
    )
    val uiState: StateFlow<PeriodFormUiState> = _uiState.asStateFlow()

    init {
        if (periodId == null) restoreEditedFields()?.let(::setFields) else load(periodId)
    }

    fun retryLoad() {
        val id = periodId ?: return
        if (_uiState.value.load == PeriodFormLoad.ERROR) load(id)
    }

    fun onNameChange(name: String) = editFields { it.copy(name = name) }.also {
        _uiState.update { it.copy(nameRequired = false, nameDuplicate = false) }
    }

    /** Al cambiar de tipo, una parte del año que ya no existe (p. ej. 3.º con semestres) se quita. */
    fun onPeriodTypeChange(type: PeriodType) = editFields { fields ->
        val terms = OfferingRule.termsPerYear(type)
        fields.copy(periodType = type, termOfYear = fields.termOfYear?.takeIf { terms != null && it <= terms })
    }

    fun onTermOfYearChange(term: Int?) = editFields { it.copy(termOfYear = term) }

    fun onStatusChange(status: AcademicPeriodStatus) = editFields { it.copy(status = status) }

    fun onStartDateChange(date: LocalDate?) = editFields { it.copy(startDate = date) }.also {
        _uiState.update { it.copy(endDateBeforeStart = false) }
    }

    fun onEndDateChange(date: LocalDate?) = editFields { it.copy(endDate = date) }.also {
        _uiState.update { it.copy(endDateBeforeStart = false) }
    }

    fun onSave() {
        val fields = _uiState.value.fields
        val input = AcademicPeriodInput(fields.name, fields.periodType, fields.startDate, fields.endDate, fields.status, fields.termOfYear)
        runOperation(PeriodFormFailure.SAVE) {
            when (val result = if (periodId == null) createPeriod(programId, input) else updatePeriod(periodId, input)) {
                is AcademicPeriodResult.Success -> finish()
                is AcademicPeriodResult.Invalid -> showErrors(result.errors)
                AcademicPeriodResult.NotFound -> _uiState.update { it.copy(load = PeriodFormLoad.NOT_FOUND) }
                AcademicPeriodResult.Blocked -> _uiState.update { it.copy(failure = PeriodFormFailure.SAVE) }
            }
        }
    }

    fun onDelete() {
        val id = periodId ?: return
        runOperation(PeriodFormFailure.DELETE) {
            when (deletePeriod(id)) {
                is AcademicPeriodResult.Success, AcademicPeriodResult.NotFound -> finish()
                AcademicPeriodResult.Blocked -> _uiState.update { it.copy(failure = PeriodFormFailure.DELETE_BLOCKED) }
                is AcademicPeriodResult.Invalid -> _uiState.update { it.copy(failure = PeriodFormFailure.DELETE) }
            }
        }
    }

    fun dismissFailure() = _uiState.update { it.copy(failure = null) }

    /** Ejecuta una operación sin solaparla con otra; un fallo de almacenamiento conserva lo escrito. */
    private fun runOperation(failure: PeriodFormFailure, operation: suspend () -> Unit) {
        val state = _uiState.value
        if (state.load != PeriodFormLoad.READY || state.isSaving || state.finished) return
        _uiState.update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            try {
                operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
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

    private fun showErrors(errors: Set<AcademicPeriodValidationError>) = _uiState.update {
        it.copy(
            nameRequired = AcademicPeriodValidationError.NAME_REQUIRED in errors,
            nameDuplicate = AcademicPeriodValidationError.NAME_DUPLICATE in errors,
            endDateBeforeStart = AcademicPeriodValidationError.DATE_RANGE_INVALID in errors,
        )
    }

    private fun load(id: String) {
        _uiState.update { it.copy(load = PeriodFormLoad.LOADING) }
        viewModelScope.launch {
            val period = try {
                getPeriod(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(load = PeriodFormLoad.ERROR) }
                return@launch
            }
            // Un período de otro programa se trata como inexistente: nunca se mezclan programas.
            if (period == null || period.studentProgramId != programId) {
                _uiState.update { it.copy(load = PeriodFormLoad.NOT_FOUND) }
                return@launch
            }
            initialFields = period.toFields()
            val fields = restoreEditedFields() ?: initialFields
            // Si no se puede contar, el aviso simplemente no se muestra: no impide editar.
            val planned = countOrZero { countPlanned(id) }
            val blocks = countOrZero { countScheduleBlocks(id) }
            _uiState.update {
                it.copy(load = PeriodFormLoad.READY, fields = fields, hasUnsavedChanges = fields != initialFields, plannedCount = planned, scheduleBlockCount = blocks)
            }
        }
    }

    private fun editFields(transform: (PeriodFormFields) -> PeriodFormFields) {
        if (_uiState.value.load != PeriodFormLoad.READY) return
        setFields(transform(_uiState.value.fields))
        _uiState.update { it.copy(failure = null) }
        saveEditedFields(_uiState.value.fields)
    }

    private fun setFields(fields: PeriodFormFields) {
        _uiState.update { it.copy(fields = fields, hasUnsavedChanges = fields != initialFields) }
    }

    private fun saveEditedFields(fields: PeriodFormFields) {
        savedStateHandle[KEY_EDITED] = true
        savedStateHandle[KEY_NAME] = fields.name
        savedStateHandle[KEY_TYPE] = fields.periodType.name
        savedStateHandle[KEY_START] = fields.startDate?.toEpochDay()
        savedStateHandle[KEY_END] = fields.endDate?.toEpochDay()
        savedStateHandle[KEY_STATUS] = fields.status.name
        savedStateHandle[KEY_TERM] = fields.termOfYear
    }

    private fun restoreEditedFields(): PeriodFormFields? {
        if (savedStateHandle.get<Boolean>(KEY_EDITED) != true) return null
        return PeriodFormFields(
            name = savedStateHandle[KEY_NAME] ?: "",
            periodType = savedStateHandle.get<String>(KEY_TYPE)?.let(PeriodType::valueOf) ?: PeriodType.SEMESTER,
            startDate = savedStateHandle.get<Long>(KEY_START)?.let(LocalDate::ofEpochDay),
            endDate = savedStateHandle.get<Long>(KEY_END)?.let(LocalDate::ofEpochDay),
            status = savedStateHandle.get<String>(KEY_STATUS)?.let(AcademicPeriodStatus::valueOf) ?: AcademicPeriodStatus.PLANNED,
            termOfYear = savedStateHandle[KEY_TERM],
        )
    }

    private fun AcademicPeriod.toFields() = PeriodFormFields(name, periodType, startDate, endDate, status, termOfYear)

    private companion object {
        const val KEY_EDITED = "period_form_edited"
        const val KEY_NAME = "period_form_name"
        const val KEY_TYPE = "period_form_type"
        const val KEY_START = "period_form_start"
        const val KEY_END = "period_form_end"
        const val KEY_STATUS = "period_form_status"
        const val KEY_TERM = "period_form_term"
    }

    private suspend fun countOrZero(count: suspend () -> Int): Int = try {
        count()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        0
    }
}
