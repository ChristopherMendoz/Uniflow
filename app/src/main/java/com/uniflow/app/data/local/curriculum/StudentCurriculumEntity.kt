package com.uniflow.app.data.local.curriculum

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.uniflow.app.data.local.program.StudentProgramEntity

/**
 * Pensum adoptado por un programa (esquema v8, docs/DATABASE_SCHEMA.md §7.2).
 *
 * - `active_flag` vale 1 en la asociación activa y NULL en las históricas. Con
 *   `UNIQUE(student_program_id, active_flag)` la base garantiza como mucho una activa por
 *   programa: SQLite trata los NULL como distintos en un índice único. Room no permite declarar
 *   índices parciales (WHERE), por eso este patrón.
 * - FK con RESTRICT: un programa o una versión con asociaciones no se pueden borrar.
 */
@Entity(
    tableName = "student_curriculum",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CurriculumVersionEntity::class,
            parentColumns = ["id"],
            childColumns = ["curriculum_version_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["student_program_id", "active_flag"], unique = true),
        Index(value = ["curriculum_version_id"]),
    ],
)
data class StudentCurriculumEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "student_program_id") val studentProgramId: String,
    @ColumnInfo(name = "curriculum_version_id") val curriculumVersionId: String,
    @ColumnInfo(name = "adopted_at") val adoptedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long?,
    @ColumnInfo(name = "active_flag") val activeFlag: Int?,
) {
    companion object {
        const val ACTIVE = 1
    }
}
