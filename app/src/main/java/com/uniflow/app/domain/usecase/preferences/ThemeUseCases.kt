package com.uniflow.app.domain.usecase.preferences

import com.uniflow.app.domain.model.ThemeMode
import com.uniflow.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Tema elegido en Ajustes (#4). Si no se puede leer, el repositorio emite el valor por defecto (sistema). */
class ObserveThemeModeUseCase @Inject constructor(private val preferences: UserPreferencesRepository) {
    operator fun invoke(): Flow<ThemeMode> = preferences.preferences.map { it.themeMode }.distinctUntilChanged()
}

class SetThemeModeUseCase @Inject constructor(private val preferences: UserPreferencesRepository) {
    suspend operator fun invoke(mode: ThemeMode) = preferences.setThemeMode(mode)
}
