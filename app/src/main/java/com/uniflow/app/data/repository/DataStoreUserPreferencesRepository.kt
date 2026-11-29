package com.uniflow.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.uniflow.app.domain.model.ThemeMode
import com.uniflow.app.domain.model.UserPreferences
import com.uniflow.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject

internal class DataStoreUserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = dataStore.data
        // Un fallo de E/S al leer no debe bloquear la app: se usan los valores por defecto
        // documentados. Cualquier otro error es un defecto y se propaga.
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toUserPreferences() }
        .distinctUntilChanged()

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun setActiveProgramId(programId: String?) {
        require(programId == null || programId.isNotBlank()) { "El ID del programa no puede estar vacío" }
        dataStore.edit { prefs ->
            if (programId == null) prefs.remove(Keys.ACTIVE_PROGRAM_ID) else prefs[Keys.ACTIVE_PROGRAM_ID] = programId
        }
    }

    override suspend fun setRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.REMINDERS_ENABLED] = enabled }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name.lowercase() }
    }

    private fun Preferences.toUserPreferences() = UserPreferences(
        onboardingCompleted = this[Keys.ONBOARDING_COMPLETED] ?: UserPreferences.DEFAULT.onboardingCompleted,
        activeProgramId = this[Keys.ACTIVE_PROGRAM_ID] ?: UserPreferences.DEFAULT.activeProgramId,
        remindersEnabled = this[Keys.REMINDERS_ENABLED] ?: UserPreferences.DEFAULT.remindersEnabled,
        // Un valor desconocido (p. ej. de una versión futura) vuelve a seguir al sistema.
        themeMode = this[Keys.THEME_MODE]?.let { key -> ThemeMode.entries.firstOrNull { it.name.lowercase() == key } } ?: UserPreferences.DEFAULT.themeMode,
    )

    /** Claves persistidas: no renombrar, porque se perdería el valor guardado. */
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ACTIVE_PROGRAM_ID = stringPreferencesKey("active_program_id")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }
}
