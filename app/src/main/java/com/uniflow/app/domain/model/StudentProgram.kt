package com.uniflow.app.domain.model

import java.time.Instant
import java.time.LocalDate

/**
 * Programa académico que cursa el estudiante (docs/DATABASE_SCHEMA.md §3.4).
 *
 * Cada programa es independiente: su pensum, historial y planificación no se mezclan con los
 * de otros programas del mismo perfil. La asociación con el catálogo (universidad, facultad,
 * carrera) se incorporará en M3; mientras tanto el programa se identifica por [customProgramName].
 */
data class StudentProgram(
    val id: String,
    val studentId: String,
    val customProgramName: String?,
    /** Modalidad de asistencia; independiente de la estructura de períodos del pensum. */
    val studyMode: StudyMode,
    /** Horario dentro de la modalidad diurna; solo tiene valor si [studyMode] es [StudyMode.DAY]. */
    val dayShift: DayShift? = null,
    val status: ProgramStatus,
    /** Fechas de calendario sin hora. */
    val startDate: LocalDate?,
    val expectedEndDate: LocalDate?,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Referencias opcionales al catálogo institucional (solo lectura); se eligen en #22. */
    val universityId: String? = null,
    val facultyId: String? = null,
    val academicProgramId: String? = null,
    /** Carga máxima de asignaturas por período al planificar (#35); `null` = sin límite. */
    val maxSubjectsPerPeriod: Int? = null,
)

/**
 * Modalidad de estudio (docs/PRODUCT_SPEC.md §5.1). No describe la estructura temporal del
 * pensum (semestres, trimestres...), que pertenece a los períodos curriculares.
 */
enum class StudyMode {
    /** Diurna; su horario se indica con [DayShift]. */
    DAY,
    SATURDAY,
    SUNDAY,
    EVENING,
    ONLINE,
    HYBRID,
    CUSTOM,
}

/** Horario de la modalidad diurna. Puede no indicarse. */
enum class DayShift {
    MORNING,
    AFTERNOON,

    /** Matutino y vespertino a la vez. */
    MORNING_AND_AFTERNOON,
}

/**
 * Estado de visibilidad del programa. Archivar oculta el programa sin eliminar sus datos.
 * Los estados académicos (graduado, en pausa...) no están definidos todavía y no se infieren aquí.
 */
enum class ProgramStatus {
    ACTIVE,
    ARCHIVED,
}
