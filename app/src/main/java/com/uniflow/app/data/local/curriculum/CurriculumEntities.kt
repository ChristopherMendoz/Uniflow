package com.uniflow.app.data.local.curriculum

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.uniflow.app.data.local.catalog.AcademicProgramEntity
import com.uniflow.app.data.local.program.StudentProgramEntity

/*
 * Pensum, versiones y períodos (esquema v5, docs/DATABASE_SCHEMA.md §7).
 *
 * - Composición con CASCADE (pensum → versiones → períodos): la estructura interna se borra junta.
 *   Lo que referencie datos del estudiante usará RESTRICT, de modo que un borrado con historial
 *   falle en la base de datos.
 * - Pertenencia y referencias al catálogo con RESTRICT; la procedencia de una copia con SET NULL.
 * - Fechas de vigencia como día de época; enums como claves de texto estables (CurriculumMapper).
 */

@Entity(
    tableName = "curriculum",
    foreignKeys = [
        ForeignKey(
            entity = StudentProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["owner_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AcademicProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["academic_program_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CurriculumVersionEntity::class,
            parentColumns = ["id"],
            childColumns = ["derived_from_version_id"],
            onDelete = ForeignKey.SET_NULL,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["owner_program_id"]),
        Index(value = ["academic_program_id"]),
        Index(value = ["derived_from_version_id"]),
    ],
)
data class CurriculumEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "origin") val origin: String,
    @ColumnInfo(name = "owner_program_id") val ownerProgramId: String?,
    @ColumnInfo(name = "academic_program_id") val academicProgramId: String?,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "description") val description: String?,
    @ColumnInfo(name = "source_status") val sourceStatus: String?,
    @ColumnInfo(name = "derived_from_version_id") val derivedFromVersionId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "curriculum_version",
    foreignKeys = [
        ForeignKey(
            entity = CurriculumEntity::class,
            parentColumns = ["id"],
            childColumns = ["curriculum_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["curriculum_id", "version_label"], unique = true)],
)
data class CurriculumVersionEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "curriculum_id") val curriculumId: String,
    @ColumnInfo(name = "version_label") val versionLabel: String,
    @ColumnInfo(name = "effective_from") val effectiveFrom: Long?,
    @ColumnInfo(name = "effective_to") val effectiveTo: Long?,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "source_revision") val sourceRevision: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "curriculum_period",
    foreignKeys = [
        ForeignKey(
            entity = CurriculumVersionEntity::class,
            parentColumns = ["id"],
            childColumns = ["curriculum_version_id"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["curriculum_version_id", "sequence"], unique = true)],
)
data class CurriculumPeriodEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "curriculum_version_id") val curriculumVersionId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "sequence") val sequence: Int,
    @ColumnInfo(name = "period_type") val periodType: String,
)
