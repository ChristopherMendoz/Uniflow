package com.uniflow.app.data.mapper

import com.uniflow.app.data.local.record.AcademicRecordEntity
import com.uniflow.app.data.local.record.CourseAttemptEntity
import com.uniflow.app.data.local.record.RecordWithAttempts
import com.uniflow.app.domain.model.AcademicHistory
import com.uniflow.app.domain.model.AcademicRecord
import com.uniflow.app.domain.model.AttemptStatus
import com.uniflow.app.domain.model.CourseAttempt
import java.time.Instant

/* Claves persistidas: parte del esquema, no renombrarlas sin migración. */
internal val AttemptStatus.dbValue: String
    get() = when (this) {
        AttemptStatus.IN_PROGRESS -> "in_progress"
        AttemptStatus.PASSED -> "passed"
        AttemptStatus.EXEMPTED -> "exempted"
        AttemptStatus.FAILED -> "failed"
        AttemptStatus.WITHDRAWN -> "withdrawn"
    }

internal fun attemptStatusFromDb(value: String): AttemptStatus =
    AttemptStatus.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Estado de intento desconocido en la base de datos: $value")

internal fun AcademicRecordEntity.toDomain() = AcademicRecord(
    id = id,
    studentProgramId = studentProgramId,
    subjectId = subjectId,
    currentStatus = attemptStatusFromDb(currentStatus),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun AcademicRecord.toEntity() = AcademicRecordEntity(
    id = id,
    studentProgramId = studentProgramId,
    subjectId = subjectId,
    currentStatus = currentStatus.dbValue,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

internal fun CourseAttemptEntity.toDomain() = CourseAttempt(
    id = id,
    academicRecordId = academicRecordId,
    academicPeriodId = academicPeriodId,
    attemptNumber = attemptNumber,
    status = attemptStatusFromDb(status),
    notes = notes,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    electiveChoice = electiveChoice,
)

internal fun CourseAttempt.toEntity() = CourseAttemptEntity(
    id = id,
    academicRecordId = academicRecordId,
    academicPeriodId = academicPeriodId,
    attemptNumber = attemptNumber,
    status = status.dbValue,
    notes = notes,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    electiveChoice = electiveChoice,
)

internal fun RecordWithAttempts.toDomain() = AcademicHistory(
    record = record.toDomain(),
    attempts = attempts.map { it.toDomain() }.sortedBy { it.attemptNumber },
)
