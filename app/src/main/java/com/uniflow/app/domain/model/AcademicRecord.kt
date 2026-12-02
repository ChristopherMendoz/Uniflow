package com.uniflow.app.domain.model

import java.time.Instant

/**
 * Registro académico de una asignatura dentro de un programa (docs/DATABASE_SCHEMA.md §3.6).
 *
 * Se vincula a la **asignatura**, no a su ubicación en una versión del pensum, para que el
 * historial se conserve al cambiar de versión. [currentStatus] es el estado consolidado:
 * siempre el del último intento (ver [CourseAttempt]). Una asignatura sin registro está pendiente.
 */
data class AcademicRecord(
    val id: String,
    val studentProgramId: String,
    val subjectId: String,
    val currentStatus: AttemptStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/**
 * Un intento real de cursar la asignatura. Los intentos no se reescriben al registrar otro.
 *
 * Invariante: solo el **último** intento puede estar en curso, aprobado o exonerado; los
 * anteriores son reprobados o retirados. Por eso no se añade un intento mientras haya uno en
 * curso ni después de aprobar.
 */
data class CourseAttempt(
    val id: String,
    val academicRecordId: String,
    /** Período académico real en que se cursó; opcional para historial antiguo sin períodos. */
    val academicPeriodId: String?,
    /** 1, 2, 3...: orden de los intentos dentro del registro. */
    val attemptNumber: Int,
    val status: AttemptStatus,
    /** Observaciones del estudiante (p. ej. el motivo de un retiro). Sin calificaciones. */
    val notes: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Opción elegida si la asignatura es de elegir (#155); `null` si no lo es o aún no se indicó. */
    val electiveChoice: String? = null,
)

/** Resultado de un intento, que marca el estudiante. UniFlow no registra calificaciones. */
enum class AttemptStatus {
    /** Inscrita, todavía sin resultado. */
    IN_PROGRESS,
    PASSED,

    /** Aprobada sin examen final, si la institución lo usa. Cuenta como aprobada. */
    EXEMPTED,
    FAILED,
    WITHDRAWN,
    ;

    /** Cumple un prerrequisito (`passed`) y cuenta para el progreso. */
    val isApproved: Boolean get() = this == PASSED || this == EXEMPTED

    /**
     * Intento terminado que cuenta como "cursada" para un correquisito (`taken`), si fue en un
     * período anterior. Un retiro no cuenta, ni un intento todavía en curso.
     */
    val countsAsTaken: Boolean get() = isApproved || this == FAILED

    /** Solo el último intento puede tener este estado. */
    val isOnlyAllowedLast: Boolean get() = this == IN_PROGRESS || isApproved
}

/** Registro con todos sus intentos, del primero al último: explica cómo se llegó al estado actual. */
data class AcademicHistory(
    val record: AcademicRecord,
    val attempts: List<CourseAttempt>,
)
