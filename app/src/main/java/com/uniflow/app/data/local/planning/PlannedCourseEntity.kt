package com.uniflow.app.data.local.planning

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.uniflow.app.data.local.curriculum.SubjectEntity
import com.uniflow.app.data.local.period.AcademicPeriodEntity
import com.uniflow.app.data.local.program.StudentProgramEntity

/**
 * Asignatura planificada para un período académico futuro (esquema v12, DATABASE_SCHEMA §3.7 y §8).
 *
 * Es una **intención**, no una inscripción ni un intento: no toca el historial.
 * - `UNIQUE(student_program_id, subject_id)`: una asignatura se planifica una sola vez por programa.
 * - Período y asignatura con CASCADE: al borrarlos se borra la intención, que no tiene valor por sí
 *   sola (decisión del usuario). El programa, con RESTRICT, como el resto de datos del estudiante.
 */
@Entity(
    tableName = "planned_course",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AcademicPeriodEntity::class,
            parentColumns = ["id"],
            childColumns = ["academic_period_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["student_program_id", "subject_id"], unique = true),
        Index(value = ["academic_period_id"]),
        Index(value = ["subject_id"]),
    ],
)
data class PlannedCourseEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "student_program_id") val studentProgramId: String,
    @ColumnInfo(name = "academic_period_id") val academicPeriodId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
