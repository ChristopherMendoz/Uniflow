package com.uniflow.app.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * Período académico **real** de un programa: el semestre, trimestre, etc. en que el estudiante
 * cursa asignaturas (docs/DATABASE_SCHEMA.md §3.5). No confundir con [CurriculumPeriod], que es
 * la ubicación prevista de una asignatura en el pensum.
 *
 * Pertenece a un único programa; los períodos de un programa nunca aparecen en otro.
 */
data class AcademicPeriod(
    val id: String,
    val studentProgramId: String,
    val name: String,
    val periodType: PeriodType,
    /** Fechas de calendario sin hora; opcionales porque no siempre se conocen. */
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val status: AcademicPeriodStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
    /**
     * Parte del año que ocupa (1 = 1.er semestre, 2 = 2.º...), según [periodType]. `null` = no
     * aplica (verano, intensivos) o sin indicar: sin restricción de oferta (#92, [OfferingRule]).
     */
    val termOfYear: Int? = null,
)

/** Puede haber varios períodos en curso a la vez (p. ej. semestre regular y curso de verano). */
enum class AcademicPeriodStatus {
    /** Futuro: todavía no empieza. */
    PLANNED,
    IN_PROGRESS,

    /** Terminado. Se puede reabrir. */
    CLOSED,
}
