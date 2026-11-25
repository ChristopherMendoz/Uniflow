package com.uniflow.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.profile.ObserveStudentProfileUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** @property displayName nombre del perfil local; `null` mientras se carga. */
data class HomeUiState(val displayName: String? = null)

@HiltViewModel
class HomeViewModel @Inject constructor(
    observeStudentProfile: ObserveStudentProfileUseCase,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = observeStudentProfile()
        .map { HomeUiState(displayName = it?.displayName) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())
}
