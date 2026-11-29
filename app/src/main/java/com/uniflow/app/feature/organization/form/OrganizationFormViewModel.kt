package com.uniflow.app.feature.organization.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ReminderOffset
import com.uniflow.app.domain.model.ReminderRule
import com.uniflow.app.domain.model.TaskPriority
import com.uniflow.app.domain.usecase.organization.DeleteExamUseCase
import com.uniflow.app.domain.usecase.organization.DeleteTaskUseCase
import com.uniflow.app.domain.usecase.organization.ExamInput
import com.uniflow.app.domain.usecase.organization.GetExamUseCase
import com.uniflow.app.domain.usecase.organization.GetOrganizationSubjectsUseCase
import com.uniflow.app.domain.usecase.organization.GetTaskUseCase
import com.uniflow.app.domain.usecase.organization.ObserveRemindersEnabledUseCase
import com.uniflow.app.domain.usecase.organization.OrganizationError
import com.uniflow.app.domain.usecase.organization.OrganizationResult
import com.uniflow.app.domain.usecase.organization.OrganizationSubject
import com.uniflow.app.domain.usecase.organization.SaveExamUseCase
import com.uniflow.app.domain.usecase.organization.SaveTaskUseCase
import com.uniflow.app.domain.usecase.organization.TaskInput
import com.uniflow.app.feature.organization.navigation.OrganizationFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

/** Qué se edita: una tarea o entrega, o un examen. */
enum class OrganizationKind { TASK, EXAM }

/** Campos del formulario. [details]: descripción de la tarea o notas del examen. */
data class OrganizationFormFields(
    val title: String = "",
    val details: String = "",
    val subjectId: String? = null,
    val date: LocalDate? = null,
    /** Hora opcional (minutos desde las 00:00); solo con [date]. */
    val minute: Int? = null,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val location: String = "",
    /** Recordatorio (#41); solo con [date]. */
    val reminder: ReminderOffset? = null,
) {
    /** Cuándo se avisará, en hora local; `null` sin recordatorio. */
    val reminderAt: LocalDateTime? get() = date?.let { d -> reminder?.let { ReminderRule.triggerAt(d, minute, it) } }
}

enum class OrganizationFormLoad { LOADING, READY, ERROR }

enum class OrganizationFormFailure { SAVE, DELETE }

data class OrganizationFormUiState(
    val kind: OrganizationKind = OrganizationKind.TASK,
    val load: OrganizationFormLoad = OrganizationFormLoad.LOADING,
    val isEdit: Boolean = false,
    val subjects: List<OrganizationSubject> = emptyList(),
    val fields: OrganizationFormFields = OrganizationFormFields(),
    val titleRequired: Boolean = false,
    val subjectNotInPlan: Boolean = false,
    val isSaving: Boolean = false,
    val failure: OrganizationFormFailure? = null,
    val hasUnsavedChanges: Boolean = false,
    val finished: Boolean = false,
    /** Ajuste global de recordatorios (#41). */
    val remindersEnabled: Boolean = true,
    /** El aviso elegido ya pasó: no se enviará. */
    val reminderInPast: Boolean = false,
) {
    val selectedSubject: OrganizationSubject? get() = subjects.firstOrNull { it.subjectId == fields.subjectId }
}

/** Crea, corrige o elimina una tarea o un examen del programa (#39, #40). */
@HiltViewModel
class OrganizationFormViewModel @Inject constructor(
    private val getSubjects: GetOrganizationSubjectsUseCase,
    private val getTask: GetTaskUseCase,
    private val getExam: GetExamUseCase,
    private val saveTask: SaveTaskUseCase,
    private val saveExam: SaveExamUseCase,
    private val deleteTask: DeleteTaskUseCase,
    private val deleteExam: DeleteExamUseCase,
    observeRemindersEnabled: ObserveRemindersEnabledUseCase,
    private val clock: Clock,
    private val zone: ZoneId,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val programId: String = checkNotNull(savedStateHandle[OrganizationFormRoute.ARG_PROGRAM_ID])
    private val kind: OrganizationKind = OrganizationKind.valueOf(checkNotNull(savedStateHandle[OrganizationFormRoute.ARG_KIND]))
    private val itemId: String? = savedStateHandle[OrganizationFormRoute.ARG_ITEM_ID]

    private var initialFields = OrganizationFormFields()

    private val _uiState = MutableStateFlow(OrganizationFormUiState(kind = kind))
    val uiState: StateFlow<OrganizationFormUiState> = _uiState.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            // Si no se puede leer el ajuste, se supone activado: solo afecta a un aviso informativo.
            observeRemindersEnabled().catch { }.collect { enabled -> _uiState.update { it.copy(remindersEnabled = enabled) } }
        }
    }

    fun retryLoad() {
        if (_uiState.value.load == OrganizationFormLoad.ERROR) load()
    }

    fun onTitleChange(value: String) = edit { it.copy(title = value) }
    fun onDetailsChange(value: String) = edit { it.copy(details = value) }
    fun onSubjectChange(subjectId: String?) = edit { it.copy(subjectId = subjectId) }

    /** Sin fecha no hay hora. */
    fun onDateChange(date: LocalDate?) = edit { it.copy(date = date, minute = it.minute.takeIf { date != null }, reminder = it.reminder.takeIf { date != null }) }
    fun onReminderChange(reminder: ReminderOffset?) = edit { it.copy(reminder = reminder.takeIf { _ -> it.date != null }) }
    fun onTimeChange(minute: Int?) = edit { it.copy(minute = minute.takeIf { _ -> it.date != null }) }
    fun onPriorityChange(priority: TaskPriority) = edit { it.copy(priority = priority) }
    fun onLocationChange(value: String) = edit { it.copy(location = value) }

    fun onSave() {
        val f = _uiState.value.fields
        run(OrganizationFormFailure.SAVE) {
            val result = when (kind) {
                OrganizationKind.TASK -> saveTask(programId, itemId, TaskInput(f.title, f.details, f.subjectId, f.date, f.minute, f.priority, f.reminder))
                OrganizationKind.EXAM -> saveExam(programId, itemId, ExamInput(f.title, f.subjectId, f.date, f.minute, f.location, f.details, f.reminder))
            }
            when (result) {
                is OrganizationResult.Success -> finish()
                is OrganizationResult.Invalid -> _uiState.update {
                    it.copy(
                        titleRequired = OrganizationError.TITLE_REQUIRED in result.errors,
                        subjectNotInPlan = OrganizationError.SUBJECT_NOT_IN_PLAN in result.errors,
                        // La hora sin fecha o fuera de rango no se puede elegir en la pantalla.
                        failure = OrganizationFormFailure.SAVE.takeIf {
                            (result.errors - OrganizationError.TITLE_REQUIRED - OrganizationError.SUBJECT_NOT_IN_PLAN).isNotEmpty()
                        },
                    )
                }
                OrganizationResult.NotFound -> _uiState.update { it.copy(failure = OrganizationFormFailure.SAVE) }
            }
        }
    }

    fun onDelete() {
        val id = itemId ?: return
        run(OrganizationFormFailure.DELETE) {
            val result = when (kind) {
                OrganizationKind.TASK -> deleteTask(programId, id)
                OrganizationKind.EXAM -> deleteExam(programId, id)
            }
            when (result) {
                is OrganizationResult.Success, OrganizationResult.NotFound -> finish()
                is OrganizationResult.Invalid -> _uiState.update { it.copy(failure = OrganizationFormFailure.DELETE) }
            }
        }
    }

    private fun run(failure: OrganizationFormFailure, block: suspend () -> Unit) {
        val state = _uiState.value
        if (state.load != OrganizationFormLoad.READY || state.isSaving || state.finished) return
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
        _uiState.update { it.copy(load = OrganizationFormLoad.LOADING) }
        viewModelScope.launch {
            val loaded = try {
                val subjects = getSubjects(programId)
                val fields = when {
                    itemId == null -> OrganizationFormFields()
                    kind == OrganizationKind.TASK -> getTask(programId, itemId)?.let {
                        OrganizationFormFields(it.title, it.description.orEmpty(), it.subjectId, it.dueDate, it.dueMinute, it.priority, reminder = it.reminder)
                    }
                    else -> getExam(programId, itemId)?.let {
                        OrganizationFormFields(it.title, it.notes.orEmpty(), it.subjectId, it.date, it.startMinute, location = it.location.orEmpty(), reminder = it.reminder)
                    }
                }
                fields?.let { subjects to it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (loaded == null) {
                _uiState.update { it.copy(load = OrganizationFormLoad.ERROR) }
                return@launch
            }
            initialFields = loaded.second
            _uiState.update {
                it.copy(load = OrganizationFormLoad.READY, isEdit = itemId != null, subjects = loaded.first, fields = initialFields, reminderInPast = inPast(initialFields))
            }
        }
    }

    private fun edit(transform: (OrganizationFormFields) -> OrganizationFormFields) {
        if (_uiState.value.load != OrganizationFormLoad.READY) return
        val fields = transform(_uiState.value.fields)
        _uiState.update {
            it.copy(
                fields = fields,
                hasUnsavedChanges = fields != initialFields,
                titleRequired = false,
                subjectNotInPlan = false,
                failure = null,
                reminderInPast = inPast(fields),
            )
        }
    }

    private fun inPast(fields: OrganizationFormFields): Boolean =
        fields.reminderAt?.let { !it.isAfter(LocalDateTime.ofInstant(clock.instant(), zone)) } ?: false
}
