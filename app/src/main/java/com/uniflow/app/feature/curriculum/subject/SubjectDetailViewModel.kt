package com.uniflow.app.feature.curriculum.subject

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.curriculum.CurriculumSubjectDetail
import com.uniflow.app.domain.usecase.curriculum.GetCurriculumSubjectDetailUseCase
import com.uniflow.app.feature.curriculum.navigation.CurriculumSubjectRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SubjectDetailUiState {
    data object Loading : SubjectDetailUiState
    data object Error : SubjectDetailUiState

    /** No existe o no pertenece al plan del programa actual. */
    data object NotFound : SubjectDetailUiState
    data class Content(val detail: CurriculumSubjectDetail) : SubjectDetailUiState
}

@HiltViewModel
class SubjectDetailViewModel @Inject constructor(
    private val getDetail: GetCurriculumSubjectDetailUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val curriculumSubjectId: String = checkNotNull(savedStateHandle[CurriculumSubjectRoute.ARG_ID])

    private val _uiState = MutableStateFlow<SubjectDetailUiState>(SubjectDetailUiState.Loading)
    val uiState: StateFlow<SubjectDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        _uiState.value = SubjectDetailUiState.Loading
        viewModelScope.launch {
            _uiState.value = try {
                getDetail(curriculumSubjectId)?.let { SubjectDetailUiState.Content(it) } ?: SubjectDetailUiState.NotFound
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SubjectDetailUiState.Error
            }
        }
    }
}
