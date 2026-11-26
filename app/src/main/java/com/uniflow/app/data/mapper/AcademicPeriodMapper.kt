package com.uniflow.app.data.mapper

import com.uniflow.app.data.local.period.AcademicPeriodEntity
import com.uniflow.app.domain.model.AcademicPeriod
import com.uniflow.app.domain.model.AcademicPeriodStatus
import java.time.Instant
import java.time.LocalDate

/* Claves persistidas: parte del esquema, no renombrarlas sin migración. El tipo de período
 * reutiliza las claves de los períodos curriculares (CurriculumMapper). */
internal val AcademicPeriodStatus.dbValue: String
    get() = when (this) {
        AcademicPeriodStatus.PLANNED -> "planned"
        AcademicPeriodStatus.IN_PROGRESS -> "in_progress"
        AcademicPeriodStatus.CLOSED -> "closed"
    }

internal fun academicPeriodStatusFromDb(value: String): AcademicPeriodStatus =
    AcademicPeriodStatus.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Estado de período académico desconocido en la base de datos: $value")

internal fun AcademicPeriodEntity.toDomain(): AcademicPeriod = AcademicPeriod(
    id = id,
    studentProgramId = studentProgramId,
    name = name,
    periodType = periodTypeFromDb(periodType),
    startDate = startDate?.let(LocalDate::ofEpochDay),
    endDate = endDate?.let(LocalDate::ofEpochDay),
    status = academicPeriodStatusFromDb(status),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    termOfYear = termOfYear,
)

internal fun AcademicPeriod.toEntity(): AcademicPeriodEntity = AcademicPeriodEntity(
    id = id,
    studentProgramId = studentProgramId,
    name = name,
    periodType = periodType.dbValue,
    startDate = startDate?.toEpochDay(),
    endDate = endDate?.toEpochDay(),
    status = status.dbValue,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    termOfYear = termOfYear,
)
