package com.uniflow.app.data.local.curriculum

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.uniflow.app.data.local.program.StudentProgramEntity

/*
 * Asignaturas y su ubicación en el pensum (esquema v6, docs/DATABASE_SCHEMA.md §7.2).
 *
 * - `curriculum_subject.curriculum_version_id` CASCADE: forma parte de la estructura de la versión.
 * - `subject_id` RESTRICT: una asignatura ubicada en algún pensum no se puede borrar.
 * - `curriculum_period_id` NO ACTION (no RESTRICT): borrar un período con asignaturas sigue
 *   fallando, pero se comprueba al final de la sentencia, de modo que borrar una versión
 *   completa en cascada (períodos y asignaturas a la vez) funciona sin depender del orden.
 * - `source_curriculum_subject_id` SET NULL: procedencia de una copia personal.
 */

@Entity(
    tableName = "subject",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["owner_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["owner_program_id"])],
)
data class SubjectEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "origin") val origin: String,
    @ColumnInfo(name = "owner_program_id") val ownerProgramId: String?,
    @ColumnInfo(name = "code") val code: String?,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "description") val description: String?,
    @ColumnInfo(name = "default_credits") val defaultCredits: Int?,
    /** Opciones entre las que se elige al cursarla (optativas), una por línea; `null` si no es de elegir (#155). */
    @ColumnInfo(name = "elective_options") val electiveOptions: String? = null,
)

@Entity(
    tableName = "curriculum_subject",
    foreignKeys = [
        ForeignKey(
            entity = CurriculumVersionEntity::class,
            parentColumns = ["id"],
            childColumns = ["curriculum_version_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CurriculumPeriodEntity::class,
            parentColumns = ["id"],
            childColumns = ["curriculum_period_id"],
            onDelete = ForeignKey.NO_ACTION,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CurriculumSubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_curriculum_subject_id"],
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["curriculum_version_id", "subject_id"], unique = true),
        Index(value = ["subject_id"]),
        Index(value = ["curriculum_period_id"]),
        Index(value = ["source_curriculum_subject_id"]),
    ],
)
data class CurriculumSubjectEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "curriculum_version_id") val curriculumVersionId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "curriculum_period_id") val curriculumPeriodId: String?,
    @ColumnInfo(name = "display_order") val displayOrder: Int,
    @ColumnInfo(name = "credits") val credits: Int?,
    @ColumnInfo(name = "notes") val notes: String?,
    @ColumnInfo(name = "source_curriculum_subject_id") val sourceCurriculumSubjectId: String?,
)

/** Ubicación con su asignatura, leída en una sola transacción. */
data class PlacedSubjectRow(
    @Embedded val placement: CurriculumSubjectEntity,
    @Relation(parentColumn = "subject_id", entityColumn = "id")
    val subject: SubjectEntity,
)
