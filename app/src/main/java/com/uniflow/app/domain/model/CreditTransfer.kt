package com.uniflow.app.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * Convalidación: la asignatura [subjectId] se da por aprobada en el programa por estudios en otra
 * institución (PRODUCT_SPEC §6.5). No es un intento: el historial de intentos no cambia.
 */
data class CreditTransfer(
    val id: String,
    val studentProgramId: String,
    val subjectId: String,
    val sourceInstitution: String,
    val sourceSubjectName: String?,
    val resolutionDate: LocalDate?,
    val notes: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)
