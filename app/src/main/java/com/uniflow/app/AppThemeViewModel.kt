package com.uniflow.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ThemeMode
import com.uniflow.app.domain.usecase.preferences.ObserveThemeModeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Tema de la actividad (#4). Arranca siguiendo al sistema hasta leer la preferencia. */
@HiltViewModel
class AppThemeViewModel @Inject constructor(observeThemeMode: ObserveThemeModeUseCase) : ViewModel() {
    val themeMode: StateFlow<ThemeMode> = observeThemeMode()
        .catch { emit(ThemeMode.SYSTEM) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)
}
