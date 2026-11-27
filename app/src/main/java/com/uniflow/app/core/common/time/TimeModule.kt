package com.uniflow.app.core.common.time

import com.uniflow.app.domain.common.IdGenerator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.ZoneId
import java.util.UUID

/** Reloj e identificadores inyectables para que los casos de uso sean deterministas en pruebas. */
@Module
@InstallIn(SingletonComponent::class)
internal object TimeModule {

    @Provides
    fun provideClock(): Clock = Clock.systemUTC()

    /** Zona del dispositivo: decide qué es «hoy» para fechas locales (tareas y exámenes). Se lee en cada uso. */
    @Provides
    fun provideZoneId(): ZoneId = ZoneId.systemDefault()

    @Provides
    fun provideIdGenerator(): IdGenerator = IdGenerator { UUID.randomUUID().toString() }
}
