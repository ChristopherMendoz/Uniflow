package com.uniflow.app.data.mapper

import com.uniflow.app.data.local.program.StudentProgramEntity
import com.uniflow.app.domain.model.DayShift
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import java.time.Instant
import java.time.LocalDate

/*
 * Claves persistidas de los enums. Son parte del esquema: no renombrarlas ni reutilizarlas sin
 * migración. No dependen del ordinal ni del nombre Kotlin del enum.
 */
internal val StudyMode.dbValue: String
    get() = when (this) {
        StudyMode.DAY -> "day"
        StudyMode.SATURDAY -> "saturday"
        StudyMode.SUNDAY -> "sunday"
        StudyMode.EVENING -> "evening"
        StudyMode.ONLINE -> "online"
        StudyMode.HYBRID -> "hybrid"
        StudyMode.CUSTOM -> "custom"
    }

internal val DayShift.dbValue: String
    get() = when (this) {
        DayShift.MORNING -> "morning"
        DayShift.AFTERNOON -> "afternoon"
        DayShift.MORNING_AND_AFTERNOON -> "morning_afternoon"
    }

internal val ProgramStatus.dbValue: String
    get() = when (this) {
        ProgramStatus.ACTIVE -> "active"
        ProgramStatus.ARCHIVED -> "archived"
    }

/** Un valor desconocido indica datos corruptos o incompatibles: se informa, no se sustituye. */
internal fun studyModeFromDb(value: String): StudyMode =
    StudyMode.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Modalidad de estudio desconocida en la base de datos: $value")

internal fun dayShiftFromDb(value: String): DayShift =
    DayShift.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Horario diurno desconocido en la base de datos: $value")

internal fun programStatusFromDb(value: String): ProgramStatus =
    ProgramStatus.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Estado de programa desconocido en la base de datos: $value")

internal fun StudentProgramEntity.toDomain(): StudentProgram = StudentProgram(
    id = id,
    studentId = studentId,
    customProgramName = customProgramName,
    studyMode = studyModeFromDb(studyMode),
    dayShift = dayShift?.let(::dayShiftFromDb),
    status = programStatusFromDb(status),
    startDate = startDate?.let(LocalDate::ofEpochDay),
    expectedEndDate = expectedEndDate?.let(LocalDate::ofEpochDay),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    universityId = universityId,
    facultyId = facultyId,
    academicProgramId = academicProgramId,
    maxSubjectsPerPeriod = maxSubjectsPerPeriod,
)

internal fun StudentProgram.toEntity(): StudentProgramEntity = StudentProgramEntity(
    id = id,
    studentId = studentId,
    customProgramName = customProgramName,
    studyMode = studyMode.dbValue,
    dayShift = dayShift?.dbValue,
    status = status.dbValue,
    startDate = startDate?.toEpochDay(),
    expectedEndDate = expectedEndDate?.toEpochDay(),
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    universityId = universityId,
    facultyId = facultyId,
    academicProgramId = academicProgramId,
    maxSubjectsPerPeriod = maxSubjectsPerPeriod,
)
