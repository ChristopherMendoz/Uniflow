package com.uniflow.app.feature.schedule.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ScheduleConflicts
import com.uniflow.app.domain.usecase.schedule.DeleteScheduleBlockUseCase
import com.uniflow.app.domain.usecase.schedule.GetScheduleBlockFormUseCase
import com.uniflow.app.domain.usecase.schedule.SaveScheduleBlockUseCase
import com.uniflow.app.domain.usecase.schedule.ScheduleBlockError
import com.uniflow.app.domain.usecase.schedule.ScheduleBlockInput
import com.uniflow.app.domain.usecase.schedule.ScheduleEntry
import com.uniflow.app.domain.usecase.schedule.ScheduleResult
import com.uniflow.app.domain.usecase.schedule.SubjectOption
import com.uniflow.app.feature.schedule.navigation.ScheduleBlockFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import javax.inject.Inject

enum class BlockKind { SUBJECT, ACTIVITY }

data class BlockFormFields(
    val kind: BlockKind = BlockKind.SUBJECT,
    val subjectId: String? = null,
    val title: String = "",
    val day: DayOfWeek = DayOfWeek.MONDAY,
    val startMinute: Int = DEFAULT_START,
    val endMinute: Int = DEFAULT_END,
    val location: String = "",
    val instructor: String = "",
    val groupLabel: String = "",
) {
    companion object {
        const val DEFAULT_START = 8 * 60
        const val DEFAULT_END = 10 * 60
    }
}

enum class BlockFormLoad { LOADING, READY, ERROR }

enum class BlockFormFailure { SAVE, DELETE }

data class BlockFormUiState(
    val load: BlockFormLoad = BlockFormLoad.LOADING,
    val isEdit: Boolean = false,
    val periodName: String = "",
    val subjects: List<SubjectOption> = emptyList(),
    val fields: BlockFormFields = BlockFormFields(),
    /** Bloques del período que chocan con el que se edita (aviso, no bloquea). */
    val conflicts: List<ScheduleEntry> = emptyList(),
    val subjectRequired: Boolean = false,
    val nameRequired: Boolean = false,
    val invalidTime: Boolean = false,
    val subjectNotInPlan: Boolean = false,
    val isSaving: Boolean = false,
    val failure: BlockFormFailure? = null,
    val hasUnsavedChanges: Boolean = false,
    val finished: Boolean = false,
) {
    val selectedSubject: SubjectOption? get() = subjects.firstOrNull { it.subjectId == fields.subjectId }
}

/** Crea, corrige o elimina un bloque del horario de un período (#38). */
@HiltViewModel
class ScheduleBlockFormViewModel @Inject constructor(
    private val getForm: GetScheduleBlockFormUseCase,
    private val saveBlock: SaveScheduleBlockUseCase,
    private val deleteBlock: DeleteScheduleBlockUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val programId: String = checkNotNull(savedStateHandle[ScheduleBlockFormRoute.ARG_PROGRAM_ID])
    private val periodId: String = checkNotNull(savedStateHandle[ScheduleBlockFormRoute.ARG_PERIOD_ID])
    private val blockId: String? = savedStateHandle[ScheduleBlockFormRoute.ARG_BLOCK_ID]
    private val initialDay: Int? = savedStateHandle[ScheduleBlockFormRoute.ARG_DAY]

    private var initialFields = BlockFormFields()
    private var others: List<ScheduleEntry> = emptyList()

    private val _uiState = MutableStateFlow(BlockFormUiState())
    val uiState: StateFlow<BlockFormUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retryLoad() {
        if (_uiState.value.load == BlockFormLoad.ERROR) load()
    }

    fun onKindChange(kind: BlockKind) = edit { it.copy(kind = kind) }
    fun onSubjectChange(subjectId: String) = edit { it.copy(subjectId = subjectId) }
    fun onTitleChange(value: String) = edit { it.copy(title = value) }
    fun onDayChange(day: DayOfWeek) = edit { it.copy(day = day) }

    /** Al mover el inicio se conserva la duración si cabe en el día. */
    fun onStartChange(minute: Int) = edit { fields ->
        val duration = fields.endMinute - fields.startMinute
        val end = if (duration > 0 && minute + duration <= ScheduleConflicts.MINUTES_PER_DAY) minute + duration else fields.endMinute
        fields.copy(startMinute = minute, endMinute = end)
    }

    fun onEndChange(minute: Int) = edit { it.copy(endMinute = minute) }
    fun onLocationChange(value: String) = edit { it.copy(location = value) }
    fun onInstructorChange(value: String) = edit { it.copy(instructor = value) }
    fun onGroupChange(value: String) = edit { it.copy(groupLabel = value) }

    fun onSave() {
        val fields = _uiState.value.fields
        if (fields.kind == BlockKind.SUBJECT && fields.subjectId == null) {
            _uiState.update { it.copy(subjectRequired = true) }
            return
        }
        val input = ScheduleBlockInput(
            subjectId = fields.subjectId.takeIf { fields.kind == BlockKind.SUBJECT },
            title = fields.title,
            dayOfWeek = fields.day,
            startMinute = fields.startMinute,
            endMinute = fields.endMinute,
            location = fields.location,
            instructor = fields.instructor,
            groupLabel = fields.groupLabel,
        )
        run(BlockFormFailure.SAVE) {
            when (val result = saveBlock(programId, periodId, blockId, input)) {
                is ScheduleResult.Success -> finish()
                is ScheduleResult.Invalid -> _uiState.update {
                    it.copy(
                        nameRequired = ScheduleBlockError.NAME_REQUIRED in result.errors,
                        invalidTime = ScheduleBlockError.INVALID_TIME in result.errors,
                        subjectNotInPlan = ScheduleBlockError.SUBJECT_NOT_IN_PLAN in result.errors,
                    )
                }
                ScheduleResult.NotFound -> _uiState.update { it.copy(failure = BlockFormFailure.SAVE) }
            }
        }
    }

    fun onDelete() {
        val id = blockId ?: return
        run(BlockFormFailure.DELETE) {
            when (deleteBlock(id)) {
                is ScheduleResult.Success, ScheduleResult.NotFound -> finish()
                is ScheduleResult.Invalid -> _uiState.update { it.copy(failure = BlockFormFailure.DELETE) }
            }
        }
    }

    private fun run(failure: BlockFormFailure, block: suspend () -> Unit) {
        val state = _uiState.value
        if (state.load != BlockFormLoad.READY || state.isSaving || state.finished) return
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
        _uiState.update { it.copy(load = BlockFormLoad.LOADING) }
        viewModelScope.launch {
            val result = try {
                getForm(programId, periodId, blockId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val context = (result as? ScheduleResult.Success)?.value
            if (context == null) {
                _uiState.update { it.copy(load = BlockFormLoad.ERROR) }
                return@launch
            }
            others = context.others
            val block = context.block
            initialFields = if (block != null) {
                BlockFormFields(
                    kind = if (block.subjectId != null) BlockKind.SUBJECT else BlockKind.ACTIVITY,
                    subjectId = block.subjectId,
                    title = block.title.orEmpty(),
                    day = block.dayOfWeek,
                    startMinute = block.startMinute,
                    endMinute = block.endMinute,
                    location = block.location.orEmpty(),
                    instructor = block.instructor.orEmpty(),
                    groupLabel = block.groupLabel.orEmpty(),
                )
            } else {
                // Sin asignaturas en el plan solo cabe una actividad.
                BlockFormFields(
                    kind = if (context.subjects.isEmpty()) BlockKind.ACTIVITY else BlockKind.SUBJECT,
                    day = initialDay?.let(DayOfWeek::of) ?: DayOfWeek.MONDAY,
                )
            }
            _uiState.update {
                it.copy(
                    load = BlockFormLoad.READY,
                    isEdit = block != null,
                    periodName = context.period.name,
                    subjects = context.subjects,
                    fields = initialFields,
                    conflicts = conflictsFor(initialFields),
                )
            }
        }
    }

    private fun conflictsFor(fields: BlockFormFields): List<ScheduleEntry> =
        if (fields.startMinute >= fields.endMinute) {
            emptyList()
        } else {
            others.filter { ScheduleConflicts.overlaps(fields.day, fields.startMinute, fields.endMinute, it.block) }
        }

    private fun edit(transform: (BlockFormFields) -> BlockFormFields) {
        if (_uiState.value.load != BlockFormLoad.READY) return
        val fields = transform(_uiState.value.fields)
        _uiState.update {
            it.copy(
                fields = fields,
                conflicts = conflictsFor(fields),
                hasUnsavedChanges = fields != initialFields,
                subjectRequired = false,
                nameRequired = false,
                invalidTime = false,
                subjectNotInPlan = false,
                failure = null,
            )
        }
    }
}
