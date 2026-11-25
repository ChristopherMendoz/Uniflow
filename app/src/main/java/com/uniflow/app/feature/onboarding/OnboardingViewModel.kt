package com.uniflow.app.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.profile.CreateProfileResult
import com.uniflow.app.domain.usecase.profile.CreateStudentProfileUseCase
import com.uniflow.app.domain.usecase.profile.ProfileValidationError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val name: String = "",
    /** Error de validación mostrado junto al campo; se limpia al editar. */
    val nameError: ProfileValidationError? = null,
    val isSaving: Boolean = false,
    /** No se pudo guardar (error de almacenamiento). Lo escrito se conserva para reintentar. */
    val saveFailed: Boolean = false,
    /** El perfil se creó: la pantalla debe salir del onboarding. */
    val completed: Boolean = false,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val createStudentProfile: CreateStudentProfileUseCase,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    // El nombre se guarda en SavedStateHandle para sobrevivir a la muerte del proceso.
    private val _uiState = MutableStateFlow(OnboardingUiState(name = savedStateHandle[KEY_NAME] ?: ""))
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun onNameChange(name: String) {
        savedStateHandle[KEY_NAME] = name
        _uiState.update { it.copy(name = name, nameError = null, saveFailed = false) }
    }

    fun onSubmit() {
        val current = _uiState.value
        if (current.isSaving || current.completed) return
        _uiState.update { it.copy(isSaving = true, saveFailed = false) }
        viewModelScope.launch {
            val next = try {
                when (val result = createStudentProfile(current.name)) {
                    is CreateProfileResult.Success -> _uiState.value.copy(completed = true)
                    is CreateProfileResult.Invalid -> _uiState.value.copy(nameError = result.error)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Fallo de almacenamiento (Room o DataStore): se informa y se permite reintentar;
                // el caso de uso es seguro ante reintentos. No se registra el nombre en logs.
                _uiState.value.copy(saveFailed = true)
            }
            _uiState.value = next.copy(isSaving = false)
        }
    }

    private companion object {
        const val KEY_NAME = "onboarding_name"
    }
}
