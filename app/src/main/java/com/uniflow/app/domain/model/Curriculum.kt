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
