package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.ThemeMode
import com.uniflow.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {

    /**
     * Preferencias actuales; emite de nuevo con cada cambio. Si no pueden leerse por un error
     * de E/S, emite [UserPreferences.DEFAULT] en lugar de fallar.
     */
    val preferences: Flow<UserPreferences>

    /** @throws java.io.IOException si no se puede escribir; el cambio no se aplica. */
    suspend fun setOnboardingCompleted(completed: Boolean)

    /**
     * Guarda el programa activo, o lo olvida con `null`. No valida que el programa exista.
     * @throws IllegalArgumentException si [programId] está en blanco.
     * @throws java.io.IOException si no se puede escribir; el cambio no se aplica.
     */
    suspend fun setActiveProgramId(programId: String?)

    /** @throws java.io.IOException si no se puede escribir; el cambio no se aplica. */
    suspend fun setRemindersEnabled(enabled: Boolean)

    /** @throws java.io.IOException si no se puede escribir; el cambio no se aplica. */
    suspend fun setThemeMode(mode: ThemeMode)
}
