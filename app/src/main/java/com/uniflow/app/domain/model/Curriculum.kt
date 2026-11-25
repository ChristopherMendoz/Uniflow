package com.uniflow.app.domain.model

import java.time.Instant
import java.time.LocalDate

/*
 * Pensum, versiones y períodos curriculares (docs/DATABASE_SCHEMA.md §7).
 * Los pensums del catálogo y los personales comparten modelo; [CurriculumOrigin] los distingue.
 */

enum class CurriculumOrigin {
    /** Del catálogo: el estudiante nunca lo modifica. */
    CATALOG,

    /** Personal: pertenece a un programa del estudiante y se edita directamente. */
    CUSTOM,
}

enum class CurriculumVersionStatus {
    ACTIVE,

    /** Retirada del catálogo: no se ofrece para nuevas adopciones, pero se conserva. */
    WITHDRAWN,
}

/** Estructura temporal del pensum. Independiente de la modalidad de estudio. */
enum class PeriodType {
    SEMESTER,
    TRIMESTER,

    /** Cuatrimestre. */
    QUADRIMESTER,
    YEAR,
    BLOCK,

    /** Cualquier otra estructura; el nombre del período la describe. */
    OTHER,
}

data class Curriculum(
    val id: String,
    val origin: CurriculumOrigin,
    /** Programa propietario; obligatorio si es personal y nulo si es del catálogo. */
    val ownerProgramId: String?,
    val academicProgramId: String?,
    val name: String,
    val description: String?,
    val sourceStatus: CatalogSourceStatus?,
    /** Versión de la que se copió un pensum personal, si procede de otro. */
    val derivedFromVersionId: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class CurriculumVersion(
    val id: String,
    val curriculumId: String,
    val versionLabel: String,
    val effectiveFrom: LocalDate?,
    val effectiveTo: LocalDate?,
    val status: CurriculumVersionStatus,
    val sourceRevision: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** Ubicación original dentro del pensum; no es el período real cursado. */
data class CurriculumPeriod(
    val id: String,
    val curriculumVersionId: String,
    val name: String,
    /** Orden dentro de la versión, desde 1 y único. */
    val sequence: Int,
    val periodType: PeriodType,
)

/**
 * Asignatura. Sus atributos generales viven aquí; los propios de un pensum (período, créditos en
 * ese plan, orden), en [CurriculumSubject]. Código y créditos son opcionales: `null` si se desconocen.
 */
data class Subject(
    val id: String,
    val origin: CurriculumOrigin,
    /** Programa propietario de una asignatura personal; nulo en las del catálogo. */
    val ownerProgramId: String?,
    val code: String?,
    val name: String,
    val description: String?,
    val defaultCredits: Int?,
)

/** Ubicación de una asignatura dentro de una versión de pensum. */
data class CurriculumSubject(
    val id: String,
    val curriculumVersionId: String,
    val subjectId: String,
    /**
     * Período curricular **original** de la asignatura en el plan. No cambia aunque el estudiante
     * la curse en otro período real. `null` = sin período fijo (p. ej. electivas).
     */
    val curriculumPeriodId: String?,
    val displayOrder: Int,
    /** Créditos en este pensum; si es nulo se usan los de la asignatura. */
    val credits: Int?,
    val notes: String?,
    /** En una copia personal, la asignatura del pensum de origen. */
    val sourceCurriculumSubjectId: String? = null,
)

/** Asignatura ubicada en el pensum junto con sus datos generales. */
data class PlacedSubject(
    val placement: CurriculumSubject,
    val subject: Subject,
) {
    /** Créditos efectivos en este pensum, o `null` si se desconocen. */
    val effectiveCredits: Int? get() = placement.credits ?: subject.defaultCredits
}


/**
 * Pensum adoptado por un programa. Un programa tiene como máximo una asociación activa; las
 * anteriores se conservan con [endedAt] como historial, nunca se borran ni se reescriben.
 */
data class StudentCurriculum(
    val id: String,
    val studentProgramId: String,
    val curriculumVersionId: String,
    val adoptedAt: java.time.Instant,
    val endedAt: java.time.Instant?,
    val isActive: Boolean,
)
