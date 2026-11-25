package com.uniflow.app.data.mapper

import com.uniflow.app.data.local.catalog.AcademicProgramEntity
import com.uniflow.app.data.local.catalog.CountryEntity
import com.uniflow.app.data.local.catalog.FacultyEntity
import com.uniflow.app.data.local.catalog.UniversityEntity
import com.uniflow.app.domain.model.AcademicProgram
import com.uniflow.app.domain.model.CatalogEntryStatus
import com.uniflow.app.domain.model.CatalogSourceStatus
import com.uniflow.app.domain.model.Country
import com.uniflow.app.domain.model.Faculty
import com.uniflow.app.domain.model.University

/*
 * Claves persistidas del catálogo. Son parte del esquema y del formato del catálogo (#21):
 * no renombrarlas sin migración. Las consultas del DAO usan 'active' literalmente.
 */
internal val CatalogSourceStatus.dbValue: String
    get() = when (this) {
        CatalogSourceStatus.VERIFIED -> "verified"
        CatalogSourceStatus.UNVERIFIED -> "unverified"
    }

internal val CatalogEntryStatus.dbValue: String
    get() = when (this) {
        CatalogEntryStatus.ACTIVE -> "active"
        CatalogEntryStatus.WITHDRAWN -> "withdrawn"
    }

internal fun catalogSourceStatusFromDb(value: String): CatalogSourceStatus =
    CatalogSourceStatus.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Procedencia de catálogo desconocida en la base de datos: $value")

internal fun catalogEntryStatusFromDb(value: String): CatalogEntryStatus =
    CatalogEntryStatus.entries.firstOrNull { it.dbValue == value }
        ?: throw IllegalStateException("Estado de catálogo desconocido en la base de datos: $value")

internal fun CountryEntity.toDomain() = Country(id = id, isoCode = isoCode, name = name)

internal fun UniversityEntity.toDomain() = University(
    id = id,
    countryId = countryId,
    name = name,
    shortName = shortName,
    website = website,
    sourceStatus = catalogSourceStatusFromDb(sourceStatus),
    status = catalogEntryStatusFromDb(status),
)

internal fun FacultyEntity.toDomain() = Faculty(
    id = id,
    universityId = universityId,
    name = name,
    status = catalogEntryStatusFromDb(status),
)

internal fun AcademicProgramEntity.toDomain() = AcademicProgram(
    id = id,
    universityId = universityId,
    facultyId = facultyId,
    name = name,
    degreeTitle = degreeTitle,
    description = description,
    sourceStatus = catalogSourceStatusFromDb(sourceStatus),
    status = catalogEntryStatusFromDb(status),
)
