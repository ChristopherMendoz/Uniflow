package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.PlannedCourse
import kotlinx.coroutines.flow.Flow

/** Planificación del estudiante. Las reglas pertenecen a los casos de uso. */
interface PlannedCourseRepository {
    fun observePlanned(programId: String): Flow<List<PlannedCourse>>
    suspend fun getPlanned(programId: String): List<PlannedCourse>
    suspend fun getPlannedCourse(id: String): PlannedCourse?

    /** Cuántas asignaturas hay planificadas en un período (para avisar antes de borrarlo). */
    suspend fun countInPeriod(periodId: String): Int

    /** Falla si alguna asignatura ya está planificada en el programa. */
    suspend fun addAll(courses: List<PlannedCourse>)
    suspend fun remove(id: String): Boolean
}
