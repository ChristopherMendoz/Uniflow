package com.uniflow.app.domain.model

/*
 * Catálogo institucional (docs/DATABASE_SCHEMA.md §3.2). Son datos de referencia compartidos,
 * separados de los datos personales: las operaciones del estudiante solo los leen.
 */

/** Procedencia de una entrada del catálogo (CATALOG_AND_BACKUP §3). */
enum class CatalogSourceStatus {
    /** Revisada contra una fuente institucional. */
    VERIFIED,

    /** Publicada sin verificación completa; la app debe indicarlo. */
    UNVERIFIED,
}

/** Las entradas no se borran si alguien puede referenciarlas: se retiran. */
enum class CatalogEntryStatus {
    ACTIVE,

    /** Ya no se ofrece para nuevas selecciones, pero se conserva para quien la usa. */
    WITHDRAWN,
}

data class Country(
    val id: String,
    /** ISO 3166-1 alfa-2, p. ej. "NI". */
    val isoCode: String,
    val name: String,
)

data class University(
    val id: String,
    val countryId: String,
    val name: String,
    val shortName: String?,
    val website: String?,
    val sourceStatus: CatalogSourceStatus,
    val status: CatalogEntryStatus,
)

data class Faculty(
    val id: String,
    val universityId: String,
    val name: String,
    val status: CatalogEntryStatus,
)

/** Carrera o programa académico ofrecido por una universidad. */
data class AcademicProgram(
    val id: String,
    val universityId: String,
    val facultyId: String?,
    val name: String,
    val degreeTitle: String?,
    val description: String?,
    val sourceStatus: CatalogSourceStatus,
    val status: CatalogEntryStatus,
)
