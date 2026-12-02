package com.uniflow.app.data.local.curriculum

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/*
 * Requisitos y equivalencias (esquema v7, docs/DATABASE_SCHEMA.md §7.2).
 *
 * - Grupo → asignatura objetivo y condición → grupo: CASCADE (estructura del pensum).
 * - Condición → asignatura requerida: NO ACTION. Borrar directamente una asignatura que es
 *   requisito de otra falla (se comprueba al final de la sentencia), pero borrar una versión
 *   entera en cascada funciona aunque SQLite borre la asignatura requerida antes que la condición.
 * - Equivalencia → ambas asignaturas: CASCADE (no contiene historial).
 */

@Entity(
    tableName = "requirement_group",
    foreignKeys = [
        ForeignKey(
            entity = CurriculumSubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["target_curriculum_subject_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["target_curriculum_subject_id"])],
)
data class RequirementGroupEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "target_curriculum_subject_id") val targetCurriculumSubjectId: String,
    @ColumnInfo(name = "display_order") val displayOrder: Int,
    /** Opción de una asignatura de elegir a la que pertenece esta alternativa (#156); `null` = vale para toda la asignatura. */
    @ColumnInfo(name = "elective_option") val electiveOption: String? = null,
)

@Entity(
    tableName = "requirement_condition",
    foreignKeys = [
        ForeignKey(
            entity = RequirementGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["group_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CurriculumSubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["required_curriculum_subject_id"],
            onDelete = ForeignKey.NO_ACTION,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["group_id", "required_curriculum_subject_id"], unique = true),
        Index(value = ["required_curriculum_subject_id"]),
    ],
)
data class RequirementConditionEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "required_curriculum_subject_id") val requiredCurriculumSubjectId: String,
)

@Entity(
    tableName = "curriculum_subject_equivalence",
    foreignKeys = [
        ForeignKey(
            entity = CurriculumSubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["curriculum_subject_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CurriculumSubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["equivalent_curriculum_subject_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["curriculum_subject_id", "equivalent_curriculum_subject_id"], unique = true),
        Index(value = ["equivalent_curriculum_subject_id"]),
    ],
)
data class SubjectEquivalenceEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "curriculum_subject_id") val curriculumSubjectId: String,
    @ColumnInfo(name = "equivalent_curriculum_subject_id") val equivalentCurriculumSubjectId: String,
    @ColumnInfo(name = "notes") val notes: String?,
)

data class RequirementGroupWithConditions(
    @Embedded val group: RequirementGroupEntity,
    @Relation(parentColumn = "id", entityColumn = "group_id")
    val conditions: List<RequirementConditionEntity>,
)
