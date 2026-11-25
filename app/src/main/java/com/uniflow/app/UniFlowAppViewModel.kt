package com.uniflow.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.usecase.profile.ObserveStudentProfileUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Destino inicial de la app, independiente de las clases de ruta. */
enum class StartDestination { ONBOARDING, HOME }

sealed interface AppStartState {
    data object Loading : AppStartState
    data class Ready(val startDestination: StartDestination) : AppStartState
    data object Error : AppStartState
}

/**
 * Decide una sola vez el destino inicial: inicio si existe el perfil local (Room es la fuente
 * de verdad), onboarding si no. Los cambios posteriores los gestiona la navegación.
 */
@HiltViewModel
class UniFlowAppViewModel @Inject constructor(
    private val observeStudentProfile: ObserveStudentProfileUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow<AppStartState>(AppStartState.Loading)
    val state: StateFlow<AppStartState> = _state.asStateFlow()

    init {
        resolve()
    }

    fun retry() {
        if (_state.value is AppStartState.Error) resolve()
    }

    private fun resolve() {
        _state.value = AppStartState.Loading
        viewModelScope.launch {
            _state.value = try {
                val profile = observeStudentProfile().first()
                AppStartState.Ready(if (profile == null) StartDestination.ONBOARDING else StartDestination.HOME)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No se pudo leer la base local: no se asume que no hay perfil, porque
                // eso llevaría al onboarding y podría crear un segundo perfil.
                AppStartState.Error
            }
        }
    }
}
