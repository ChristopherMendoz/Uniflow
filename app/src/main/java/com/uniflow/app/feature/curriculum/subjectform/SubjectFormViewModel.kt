package com.uniflow.app.feature.curriculum.subjectform

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.curriculum.AddSubjectToCurriculumUseCase
import com.uniflow.app.domain.usecase.curriculum.CurriculumPlanState
import com.uniflow.app.domain.usecase.curriculum.CurriculumResult
import com.uniflow.app.domain.usecase.curriculum.CurriculumValidationError
import com.uniflow.app.domain.usecase.curriculum.GetCurriculumSubjectDetailUseCase
import com.uniflow.app.domain.usecase.curriculum.ObserveCurriculumPlanUseCase
import com.uniflow.app.domain.usecase.curriculum.SaveCurriculumSubjectEditUseCase
import com.uniflow.app.domain.usecase.curriculum.SubjectInput
import com.uniflow.app.feature.curriculum.navigation.SubjectFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Período elegible en el formulario; `id == null` = sin período. */
data class PeriodOption(val id: String?, val name: String?)

data class SubjectFormFields(
    val name: String = "",
    val code: String = "",
    /** Texto tal como se escribe; vacío = créditos desconocidos. */
    val credits: String = "",
    val description: String = "",
    val notes: String = "",
    val periodId: String? = null,
)

enum class SubjectFormLoad { LOADING, READY, NOT_FOUND, ERROR }

data class SubjectFormUiState(
    val isEdit: Boolean,
    val load: SubjectFormLoad,
    val fields: SubjectFormFields = SubjectFormFields(),
    val periods: List<PeriodOption> = emptyList(),
    val errors: Set<CurriculumValidationError> = emptySet(),
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val saved: Boolean = false,
)

/** Crea o edita una asignatura del pensum personal del programa actual. */
@HiltViewModel
class SubjectFormViewModel @Inject constructor(
    private val observePlan: ObserveCurriculumPlanUseCase,
    private val getDetail: GetCurriculumSubjectDetailUseCase,
    private val addSubject: AddSubjectToCurriculumUseCase,
    private val saveEdit: SaveCurriculumSubjectEditUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val versionId: String = checkNotNull(savedStateHandle[SubjectFormRoute.ARG_VERSION_ID])
    /** ID de la asignatura en edición; nulo al crear una nueva. */
    val curriculumSubjectId: String? = savedStateHandle[SubjectFormRoute.ARG_SUBJECT_ID]
    private var initialFields = SubjectFormFields(periodId = savedStateHandle[SubjectFormRoute.ARG_PERIOD_ID])

    private val _uiState = MutableStateFlow(SubjectFormUiState(isEdit = curriculumSubjectId != null, load = SubjectFormLoad.LOADING))
    val uiState: StateFlow<SubjectFormUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _uiState.update { it.copy(load = SubjectFormLoad.LOADING) }
        viewModelScope.launch {
            try {
                val plan = (observePlan().first() as? CurriculumPlanState.Ready)?.plan
                if (plan == null || plan.version.id != versionId) {
                    _uiState.update { it.copy(load = SubjectFormLoad.NOT_FOUND) }
                    return@launch
                }
                val periods = plan.sections.mapNotNull { it.period }.map { PeriodOption(it.id, it.name) } + PeriodOption(null, null)
                if (curriculumSubjectId != null) {
                    val detail = getDetail(curriculumSubjectId)
                    if (detail == null) {
                        _uiState.update { it.copy(load = SubjectFormLoad.NOT_FOUND) }
                        return@launch
                    }
                    val subject = detail.subject.subject
                    initialFields = SubjectFormFields(
                        name = subject.name,
                        code = subject.code.orEmpty(),
                        credits = subject.defaultCredits?.toString().orEmpty(),
                        description = subject.description.orEmpty(),
                        notes = detail.subject.placement.notes.orEmpty(),
                        periodId = detail.subject.placement.curriculumPeriodId,
                    )
                }
                // Estado, períodos y campos en una sola actualización: nunca se ve un formulario listo pero vacío.
                val fields = restoreEdited() ?: initialFields
                _uiState.update {
                    it.copy(load = SubjectFormLoad.READY, periods = periods, fields = fields, hasUnsavedChanges = fields != initialFields)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(load = SubjectFormLoad.ERROR) }
            }
        }
    }

    fun onNameChange(value: String) = edit(CurriculumValidationError.SUBJECT_NAME_REQUIRED, CurriculumValidationError.SUBJECT_DUPLICATE_IN_PERIOD) { it.copy(name = value) }
    fun onCodeChange(value: String) = edit(CurriculumValidationError.SUBJECT_CODE_DUPLICATE) { it.copy(code = value) }
    fun onCreditsChange(value: String) = edit(CurriculumValidationError.CREDITS_INVALID) { it.copy(credits = value) }
    fun onDescriptionChange(value: String) = edit { it.copy(description = value) }
    fun onNotesChange(value: String) = edit { it.copy(notes = value) }
    fun onPeriodChange(periodId: String?) = edit(CurriculumValidationError.SUBJECT_DUPLICATE_IN_PERIOD) { it.copy(periodId = periodId) }

    fun onSave() {
        val state = _uiState.value
        if (state.load != SubjectFormLoad.READY || state.isSaving || state.saved) return
        val fields = state.fields
        val credits = fields.credits.trim().takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: -1 }
        val input = SubjectInput(
            name = fields.name,
            code = fields.code,
            credits = credits,
            description = fields.description,
            notes = fields.notes,
        )
        _uiState.update { it.copy(isSaving = true, saveFailed = false) }
        viewModelScope.launch {
            val result = try {
                if (curriculumSubjectId == null) addSubject(versionId, fields.periodId, input) else saveEdit(curriculumSubjectId, input, fields.periodId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _uiState.update { s ->
                when (result) {
                    is CurriculumResult.Success -> s.copy(isSaving = false, saved = true, hasUnsavedChanges = false)
                    is CurriculumResult.Invalid -> s.copy(isSaving = false, errors = result.errors)
                    CurriculumResult.NotFound, CurriculumResult.NotEditable -> s.copy(isSaving = false, load = SubjectFormLoad.NOT_FOUND)
                    is CurriculumResult.Blocked, null -> s.copy(isSaving = false, saveFailed = true)
                }
            }
        }
    }

    private fun edit(vararg clears: CurriculumValidationError, transform: (SubjectFormFields) -> SubjectFormFields) {
        if (_uiState.value.load != SubjectFormLoad.READY) return
        setFields(transform(_uiState.value.fields))
        _uiState.update { it.copy(errors = it.errors - clears.toSet(), saveFailed = false) }
        saveEdited(_uiState.value.fields)
    }

    private fun setFields(fields: SubjectFormFields) =
        _uiState.update { it.copy(fields = fields, hasUnsavedChanges = fields != initialFields) }

    // Lo escrito sobrevive a la muerte del proceso.
    private fun saveEdited(fields: SubjectFormFields) {
        savedStateHandle[KEY_EDITED] = true
        savedStateHandle[KEY_NAME] = fields.name
        savedStateHandle[KEY_CODE] = fields.code
        savedStateHandle[KEY_CREDITS] = fields.credits
        savedStateHandle[KEY_DESCRIPTION] = fields.description
        savedStateHandle[KEY_NOTES] = fields.notes
        savedStateHandle[KEY_PERIOD] = fields.periodId
    }

    private fun restoreEdited(): SubjectFormFields? {
        if (savedStateHandle.get<Boolean>(KEY_EDITED) != true) return null
        return SubjectFormFields(
            name = savedStateHandle[KEY_NAME] ?: "",
            code = savedStateHandle[KEY_CODE] ?: "",
            credits = savedStateHandle[KEY_CREDITS] ?: "",
            description = savedStateHandle[KEY_DESCRIPTION] ?: "",
            notes = savedStateHandle[KEY_NOTES] ?: "",
            periodId = savedStateHandle[KEY_PERIOD],
        )
    }

    private companion object {
        const val KEY_EDITED = "subject_form_edited"
        const val KEY_NAME = "subject_form_name"
        const val KEY_CODE = "subject_form_code"
        const val KEY_CREDITS = "subject_form_credits"
        const val KEY_DESCRIPTION = "subject_form_description"
        const val KEY_NOTES = "subject_form_notes"
        const val KEY_PERIOD = "subject_form_period"
    }
}
