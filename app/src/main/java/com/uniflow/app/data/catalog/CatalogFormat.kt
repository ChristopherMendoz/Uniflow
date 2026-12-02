package com.uniflow.app.data.catalog

import kotlinx.serialization.Serializable

/*
 * Formato del catálogo offline, versión de esquema 1 (docs/CATALOG_AND_BACKUP.md §1.1).
 *
 * `assets/catalog/catalog_manifest.json` describe la versión del catálogo y la lista de archivos.
 * Cada archivo contiene cualquier combinación de países, universidades, facultades, carreras y
 * pensums. Los IDs son estables y globales en el catálogo (p. ej. "xx", "xx-univ", "xx-univ-prog-2020").
 * Las claves de estado y tipo son las mismas que se guardan en la base (passed, semester, verified…).
 */

const val SUPPORTED_CATALOG_SCHEMA = 1

@Serializable
data class CatalogManifest(
    val schemaVersion: Int,
    /** Versión del contenido, p. ej. "2026.11.0". Una versión ya instalada no se vuelve a cargar. */
    val catalogVersion: String,
    /** Fecha de publicación (ISO 8601, AAAA-MM-DD). */
    val publishedAt: String,
    /** Rutas relativas a `assets/catalog/`. */
    val files: List<String>,
)

/** Procedencia obligatoria de toda entrada institucional: solo se publican datos verificados. */
@Serializable
data class CatalogSourceJson(
    /** Documento o página oficial, p. ej. "Plan de estudios 2015, Facultad de Ciencias y Sistemas". */
    val title: String,
    val url: String? = null,
    /** Fecha de consulta (AAAA-MM-DD). */
    val retrievedAt: String,
)

@Serializable
data class CatalogFile(
    val schemaVersion: Int,
    val countries: List<CountryJson> = emptyList(),
    val universities: List<UniversityJson> = emptyList(),
    val faculties: List<FacultyJson> = emptyList(),
    val academicPrograms: List<AcademicProgramJson> = emptyList(),
    val curricula: List<CurriculumJson> = emptyList(),
)

@Serializable
data class CountryJson(val id: String, val isoCode: String, val name: String)

@Serializable
data class UniversityJson(
    val id: String,
    val countryId: String,
    val name: String,
    val shortName: String? = null,
    val website: String? = null,
    val sourceStatus: String,
    val source: CatalogSourceJson? = null,
)

@Serializable
data class FacultyJson(val id: String, val universityId: String, val name: String)

@Serializable
data class AcademicProgramJson(
    val id: String,
    val universityId: String,
    val facultyId: String? = null,
    val name: String,
    val degreeTitle: String? = null,
    val description: String? = null,
    val sourceStatus: String,
    val source: CatalogSourceJson? = null,
)

@Serializable
data class CurriculumJson(
    val id: String,
    val academicProgramId: String? = null,
    val name: String,
    val description: String? = null,
    val sourceStatus: String,
    val source: CatalogSourceJson? = null,
    val versions: List<CurriculumVersionJson>,
)

@Serializable
data class CurriculumVersionJson(
    val id: String,
    val label: String,
    val effectiveFrom: String? = null,
    val effectiveTo: String? = null,
    val periods: List<PeriodJson> = emptyList(),
    val subjects: List<SubjectJson> = emptyList(),
    val requirements: List<RequirementJson> = emptyList(),
)

@Serializable
data class PeriodJson(val id: String, val name: String, val sequence: Int, val type: String)

/** Asignatura ubicada en la versión. [id] identifica la asignatura en todo el catálogo. */
@Serializable
data class SubjectJson(
    val id: String,
    val name: String,
    val code: String? = null,
    val periodId: String? = null,
    val order: Int,
    /** Si es de elegir (p. ej. una optativa), las opciones entre las que se elige; al menos dos (#155). */
    val electiveOptions: List<String> = emptyList(),
)

/** Requisitos de [subjectId]: lista de alternativas (OR), cada una con condiciones (AND). */
@Serializable
data class RequirementJson(
    val subjectId: String,
    val options: List<List<ConditionJson>>,
    /**
     * Opcional, para asignaturas de elegir (#156): por cada alternativa de [options], la opción de la
     * asignatura a la que pertenece (`null` = vale para toda la asignatura). Misma longitud que [options].
     */
    val electiveOptionOf: List<String?> = emptyList(),
)

@Serializable
data class ConditionJson(
    /** Asignatura requerida, de la misma versión. */
    val subjectId: String,
    /** "passed" (prerrequisito), "taken" (correquisito) o "concurrent" (cursar a la vez, #122). */
    val kind: String,
)
