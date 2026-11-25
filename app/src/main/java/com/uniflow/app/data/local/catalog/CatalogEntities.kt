package com.uniflow.app.data.local.catalog

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Tablas del catálogo institucional (esquema v4, docs/DATABASE_SCHEMA.md §8).
 *
 * - IDs estables definidos por el catálogo (carga idempotente, #21), no UUID locales.
 * - FK con RESTRICT: una entrada referenciada no se puede borrar; se retira con `status`.
 * - `source_status` y `status` guardan claves de texto estables (ver CatalogMapper).
 */

@Entity(
    tableName = "country",
    indices = [Index(value = ["iso_code"], unique = true)],
)
data class CountryEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "iso_code") val isoCode: String,
    @ColumnInfo(name = "name") val name: String,
)

@Entity(
    tableName = "university",
    foreignKeys = [
        ForeignKey(
            entity = CountryEntity::class,
            parentColumns = ["id"],
            childColumns = ["country_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["country_id"])],
)
data class UniversityEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "country_id") val countryId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "short_name") val shortName: String?,
    @ColumnInfo(name = "website") val website: String?,
    @ColumnInfo(name = "source_status") val sourceStatus: String,
    @ColumnInfo(name = "status") val status: String,
)

@Entity(
    tableName = "faculty",
    foreignKeys = [
        ForeignKey(
            entity = UniversityEntity::class,
            parentColumns = ["id"],
            childColumns = ["university_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["university_id"])],
)
data class FacultyEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "university_id") val universityId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "status") val status: String,
)

@Entity(
    tableName = "academic_program",
    foreignKeys = [
        ForeignKey(
            entity = UniversityEntity::class,
            parentColumns = ["id"],
            childColumns = ["university_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = FacultyEntity::class,
            parentColumns = ["id"],
            childColumns = ["faculty_id"],
            onDelete = ForeignKey.RESTRICT,
            onUpdate = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["university_id"]), Index(value = ["faculty_id"])],
)
data class AcademicProgramEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "university_id") val universityId: String,
    @ColumnInfo(name = "faculty_id") val facultyId: String?,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "degree_title") val degreeTitle: String?,
    @ColumnInfo(name = "description") val description: String?,
    @ColumnInfo(name = "source_status") val sourceStatus: String,
    @ColumnInfo(name = "status") val status: String,
)
