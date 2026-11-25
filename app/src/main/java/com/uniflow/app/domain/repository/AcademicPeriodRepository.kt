package com.uniflow.app.domain.repository

import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.model.AcademicPeriod
import kotlinx.coroutines.flow.Flow

/** Períodos académicos reales. Las reglas de validación pertenecen a los casos de uso. */
interface AcademicPeriodRepository {

    /** Períodos del programa por fecha de inicio (sin fecha, al final) y orden de creación. */
    fun observePeriods(programId: String): Flow<List<AcademicPeriod>>

    suspend fun getPeriods(programId: String): List<AcademicPeriod>

    suspend fun getPeriod(id: String): AcademicPeriod?

    /** Falla si el `id` ya existe, el nombre se repite en el programa o el programa no existe. */
    suspend fun createPeriod(period: AcademicPeriod)

    /** Devuelve `false` si no existía. */
    suspend fun updatePeriod(period: AcademicPeriod): Boolean

    /** [DeleteOutcome.BLOCKED] si hay datos que dependen del período (intentos). */
    suspend fun deletePeriod(id: String): DeleteOutcome
}
