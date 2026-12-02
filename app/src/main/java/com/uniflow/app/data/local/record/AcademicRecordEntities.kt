package com.uniflow.app.data.local.record

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.uniflow.app.data.local.curriculum.SubjectEntity
import com.uniflow.app.data.local.period.AcademicPeriodEntity
import com.uniflow.app.data.local.program.StudentProgramEntity

/*
 * Registro académico e historial de intentos (esquema v11, docs/DATABASE_SCHEMA.md §3.6 y §8).
 *
 * Todas las FK usan RESTRICT: nada con historial se borra en cascada. Un programa, una
 * asignatura o un período con intentos no se pueden borrar, y un registro con intentos tampoco.
 */

/** Un registro por programa y asignatura. `current_status` es el estado del último intento. */
@Entity(
    tableName = "academic_record",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["student_program_id", "subject_id"], unique = true),
        Index(value = ["subject_id"]),
    ],
)
data class AcademicRecordEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "student_program_id") val studentProgramId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "current_status") val currentStatus: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/**
 * - `UNIQUE(academic_record_id, attempt_number)`: numeración sin repeticiones.
 * - `UNIQUE(academic_record_id, academic_period_id)`: una asignatura se cursa una vez por período.
 *   SQLite trata los NULL como distintos, así que admite varios intentos sin período.
 */
@Entity(
    tableName = "course_attempt",
    foreignKeys = [
        ForeignKey(
            entity = AcademicRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["academic_record_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AcademicPeriodEntity::class,
            parentColumns = ["id"],
            childColumns = ["academic_period_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["academic_record_id", "attempt_number"], unique = true),
        Index(value = ["academic_record_id", "academic_period_id"], unique = true),
        Index(value = ["academic_period_id"]),
    ],
)
data class CourseAttemptEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "academic_record_id") val academicRecordId: String,
    @ColumnInfo(name = "academic_period_id") val academicPeriodId: String?,
    @ColumnInfo(name = "attempt_number") val attemptNumber: Int,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "notes") val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** Opción elegida de una asignatura de elegir (#155); debe ser una de sus opciones. */
    @ColumnInfo(name = "elective_choice") val electiveChoice: String? = null,
)
