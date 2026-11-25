package com.uniflow.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import java.io.File
import javax.inject.Singleton

/** Nombre del archivo de preferencias en el almacenamiento privado de la app. */
internal const val USER_PREFERENCES_NAME = "uniflow_preferences"

/**
 * Crea el DataStore de preferencias. Si el archivo está corrupto se sustituye por uno vacío:
 * solo contiene preferencias simples con valores por defecto documentados, nunca datos
 * académicos, y la alternativa sería que la app no pudiera arrancar.
 */
internal fun createUserPreferencesDataStore(
    scope: CoroutineScope,
    produceFile: () -> File,
): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    scope = scope,
    produceFile = produceFile,
)

@Module
@InstallIn(SingletonComponent::class)
internal object DataStoreModule {

    // Una única instancia por proceso: DataStore no admite dos instancias activas sobre el mismo archivo.
    @Provides
    @Singleton
    fun provideUserPreferencesDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): DataStore<Preferences> = createUserPreferencesDataStore(
        scope = CoroutineScope(ioDispatcher + SupervisorJob()),
        produceFile = { context.preferencesDataStoreFile(USER_PREFERENCES_NAME) },
    )
}
