package com.uniflow.app.domain.model

import java.time.Instant

/**
 * Asignatura que el estudiante piensa cursar en un período académico futuro (DATABASE_SCHEMA §3.7).
 * No es una inscripción oficial ni un intento: planificar nunca modifica el historial.
 */
data class PlannedCourse(
    val id: String,
    val studentProgramId: String,
    val academicPeriodId: String,
    val subjectId: String,
    val createdAt: Instant,
)
