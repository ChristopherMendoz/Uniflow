package com.uniflow.app.data.mapper

import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumPeriodEntity
import com.uniflow.app.data.local.curriculum.CurriculumSubjectEntity
import com.uniflow.app.data.local.curriculum.PlacedSubjectRow
import com.uniflow.app.data.local.curriculum.StudentCurriculumEntity
import com.uniflow.app.data.local.curriculum.SubjectEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.StudentCurriculum
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.CurriculumVersionStatus
import com.uniflow.app.domain.model.PeriodType
import java.time.Instant
import java.time.LocalDate

/* Claves persistidas: parte del esquema y del formato del catálogo. No renombrar sin migración. */

internal val CurriculumOrigin.dbValue: String
    get() = when (this) {
        CurriculumOrigin.CATALOG -> "catalog"
        CurriculumOrigin.CUSTOM -> "custom"
    }

internal val CurriculumVersionStatus.dbValue: String
    get() = when (this) {
        CurriculumVersionStatus.ACTIVE -> "active"
        CurriculumVersionStatus.WITHDRAWN -> "withdrawn"
    }

internal val PeriodType.dbValue: String
    get() = when (this) {
        PeriodType.SEMESTER -> "semester"
        PeriodType.TRIMESTER -> "trimester"
        PeriodType.QUADRIMESTER -> "quadrimester"
        PeriodType.YEAR -> "year"
        PeriodType.BLOCK -> "block"
        PeriodType.OTHER -> "other"
    }

internal fun curriculumOriginFromDb(value: String): CurriculumOrigin =
    CurriculumOrigin.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Origen de pensum desconocido en la base de datos: $value")

internal fun curriculumVersionStatusFromDb(value: String): CurriculumVersionStatus =
    CurriculumVersionStatus.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Estado de versión desconocido en la base de datos: $value")

internal fun periodTypeFromDb(value: String): PeriodType =
    PeriodType.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Tipo de período desconocido en la base de datos: $value")

internal fun CurriculumEntity.toDomain() = Curriculum(
    id = id,
    origin = curriculumOriginFromDb(origin),
    ownerProgramId = ownerProgramId,
    academicProgramId = academicProgramId,
    name = name,
    description = description,
    sourceStatus = sourceStatus?.let(::catalogSourceStatusFromDb),
    derivedFromVersionId = derivedFromVersionId,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun Curriculum.toEntity() = CurriculumEntity(
    id = id,
    origin = origin.dbValue,
    ownerProgramId = ownerProgramId,
    academicProgramId = academicProgramId,
    name = name,
    description = description,
    sourceStatus = sourceStatus?.dbValue,
    derivedFromVersionId = derivedFromVersionId,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

internal fun CurriculumVersionEntity.toDomain() = CurriculumVersion(
    id = id,
    curriculumId = curriculumId,
    versionLabel = versionLabel,
    effectiveFrom = effectiveFrom?.let(LocalDate::ofEpochDay),
    effectiveTo = effectiveTo?.let(LocalDate::ofEpochDay),
    status = curriculumVersionStatusFromDb(status),
    sourceRevision = sourceRevision,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun CurriculumVersion.toEntity() = CurriculumVersionEntity(
    id = id,
    curriculumId = curriculumId,
    versionLabel = versionLabel,
    effectiveFrom = effectiveFrom?.toEpochDay(),
    effectiveTo = effectiveTo?.toEpochDay(),
    status = status.dbValue,
    sourceRevision = sourceRevision,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

internal fun CurriculumPeriodEntity.toDomain() = CurriculumPeriod(
    id = id,
    curriculumVersionId = curriculumVersionId,
    name = name,
    sequence = sequence,
    periodType = periodTypeFromDb(periodType),
)

internal fun CurriculumPeriod.toEntity() = CurriculumPeriodEntity(
    id = id,
    curriculumVersionId = curriculumVersionId,
    name = name,
    sequence = sequence,
    periodType = periodType.dbValue,
)

internal fun SubjectEntity.toDomain() = Subject(
    id = id,
    origin = curriculumOriginFromDb(origin),
    ownerProgramId = ownerProgramId,
    code = code,
    name = name,
    description = description,
    electiveOptions = electiveOptions?.lines()?.filter { it.isNotBlank() }.orEmpty(),
)

internal fun Subject.toEntity() = SubjectEntity(
    id = id,
    origin = origin.dbValue,
    ownerProgramId = ownerProgramId,
    code = code,
    name = name,
    description = description,
    // Columna sin uso: UniFlow no maneja créditos (#28).
    defaultCredits = null,
    electiveOptions = electiveOptions.takeIf { it.isNotEmpty() }?.joinToString("\n"),
)

internal fun CurriculumSubjectEntity.toDomain() = CurriculumSubject(
    id = id,
    curriculumVersionId = curriculumVersionId,
    subjectId = subjectId,
    curriculumPeriodId = curriculumPeriodId,
    displayOrder = displayOrder,
    notes = notes,
    sourceCurriculumSubjectId = sourceCurriculumSubjectId,
)

internal fun CurriculumSubject.toEntity() = CurriculumSubjectEntity(
    id = id,
    curriculumVersionId = curriculumVersionId,
    subjectId = subjectId,
    curriculumPeriodId = curriculumPeriodId,
    displayOrder = displayOrder,
    // Columna sin uso: UniFlow no maneja créditos (#28).
    credits = null,
    notes = notes,
    sourceCurriculumSubjectId = sourceCurriculumSubjectId,
)

internal fun PlacedSubjectRow.toDomain() = PlacedSubject(placement = placement.toDomain(), subject = subject.toDomain())

internal fun StudentCurriculumEntity.toDomain() = StudentCurriculum(
    id = id,
    studentProgramId = studentProgramId,
    curriculumVersionId = curriculumVersionId,
    adoptedAt = Instant.ofEpochMilli(adoptedAt),
    endedAt = endedAt?.let(Instant::ofEpochMilli),
    isActive = activeFlag == StudentCurriculumEntity.ACTIVE,
)

internal fun StudentCurriculum.toEntity() = StudentCurriculumEntity(
    id = id,
    studentProgramId = studentProgramId,
    curriculumVersionId = curriculumVersionId,
    adoptedAt = adoptedAt.toEpochMilli(),
    endedAt = endedAt?.toEpochMilli(),
    activeFlag = if (isActive) StudentCurriculumEntity.ACTIVE else null,
)

