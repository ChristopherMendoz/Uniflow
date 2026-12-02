package com.uniflow.app.data.catalog

import com.uniflow.app.data.mapper.dbValue
import com.uniflow.app.domain.model.CatalogSourceStatus
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumSubject
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.RequirementCondition
import com.uniflow.app.domain.model.RequirementGroup
import com.uniflow.app.domain.model.RequirementKind
import com.uniflow.app.domain.model.Subject
import com.uniflow.app.domain.usecase.curriculum.ConditionInput
import com.uniflow.app.domain.usecase.curriculum.RequirementError
import com.uniflow.app.domain.usecase.curriculum.RequirementValidator
import java.time.LocalDate

/** Problema encontrado en el catálogo; [path] indica dónde (p. ej. "curricula[xx-univ-prog].versions[2020]"). */
data class CatalogIssue(val path: String, val message: String)

/** Catálogo completo (todos los archivos del manifiesto) listo para validar e importar. */
data class CatalogBundle(val manifest: CatalogManifest, val files: List<CatalogFile>) {
    val countries get() = files.flatMap { it.countries }
    val universities get() = files.flatMap { it.universities }
    val faculties get() = files.flatMap { it.faculties }
    val academicPrograms get() = files.flatMap { it.academicPrograms }
    val curricula get() = files.flatMap { it.curricula }
}

/**
 * Valida el catálogo completo antes de escribir nada (docs/CATALOG_AND_BACKUP.md §1.1): versión de
 * esquema, IDs únicos, referencias, claves válidas, fuente verificada y requisitos sin ciclos.
 * Devuelve todos los problemas; una lista vacía significa que se puede importar.
 */
object CatalogValidator {

    private val verified = CatalogSourceStatus.VERIFIED.dbValue
    private val periodTypes = PeriodType.entries.map { it.dbValue }.toSet()
    private val kinds = RequirementKind.entries.associateBy { it.dbValue }

    fun validate(bundle: CatalogBundle): List<CatalogIssue> = buildList {
        val manifest = bundle.manifest
        if (manifest.schemaVersion != SUPPORTED_CATALOG_SCHEMA) {
            add(CatalogIssue("manifest", "Versión de esquema no soportada: ${manifest.schemaVersion}"))
        }
        if (manifest.catalogVersion.isBlank()) add(CatalogIssue("manifest", "Falta catalogVersion"))
        if (!manifest.publishedAt.isIsoDate()) add(CatalogIssue("manifest", "publishedAt no es una fecha AAAA-MM-DD"))
        bundle.files.forEachIndexed { i, file ->
            if (file.schemaVersion != SUPPORTED_CATALOG_SCHEMA) add(CatalogIssue("files[$i]", "Versión de esquema no soportada: ${file.schemaVersion}"))
        }

        val countries = uniqueIds("countries", bundle.countries.map { it.id })
        uniqueIds("countries.isoCode", bundle.countries.map { it.isoCode })
        bundle.countries.forEach { c ->
            if (c.name.isBlank()) add(CatalogIssue("countries[${c.id}]", "Falta el nombre"))
            if (!c.isoCode.matches(Regex("[A-Z]{2}"))) add(CatalogIssue("countries[${c.id}]", "isoCode debe ser ISO 3166-1 alfa-2"))
        }

        val universities = uniqueIds("universities", bundle.universities.map { it.id })
        bundle.universities.forEach { u ->
            val path = "universities[${u.id}]"
            if (u.countryId !in countries) add(CatalogIssue(path, "País inexistente: ${u.countryId}"))
            if (u.name.isBlank()) add(CatalogIssue(path, "Falta el nombre"))
            requireVerified(path, u.sourceStatus, u.source)
        }

        val facultiesById = bundle.faculties.associateBy { it.id }
        uniqueIds("faculties", bundle.faculties.map { it.id })
        bundle.faculties.forEach { f ->
            if (f.universityId !in universities) add(CatalogIssue("faculties[${f.id}]", "Universidad inexistente: ${f.universityId}"))
            if (f.name.isBlank()) add(CatalogIssue("faculties[${f.id}]", "Falta el nombre"))
        }

        val programs = uniqueIds("academicPrograms", bundle.academicPrograms.map { it.id })
        bundle.academicPrograms.forEach { p ->
            val path = "academicPrograms[${p.id}]"
            if (p.universityId !in universities) add(CatalogIssue(path, "Universidad inexistente: ${p.universityId}"))
            p.facultyId?.let { facultyId ->
                val faculty = facultiesById[facultyId]
                if (faculty == null) {
                    add(CatalogIssue(path, "Facultad inexistente: $facultyId"))
                } else if (faculty.universityId != p.universityId) {
                    add(CatalogIssue(path, "La facultad $facultyId no pertenece a la universidad ${p.universityId}"))
                }
            }
            if (p.name.isBlank()) add(CatalogIssue(path, "Falta el nombre"))
            requireVerified(path, p.sourceStatus, p.source)
        }

        uniqueIds("curricula", bundle.curricula.map { it.id })
        uniqueIds("versions", bundle.curricula.flatMap { c -> c.versions.map { it.id } })
        // Los IDs de período son claves globales en la base: deben ser únicos en todo el catálogo,
        // no solo dentro de su versión (con INSERT OR IGNORE, un ID repetido se omitiría en silencio).
        uniqueIds("periods", bundle.curricula.flatMap { c -> c.versions.flatMap { v -> v.periods.map { it.id } } })
        val subjectNames = mutableMapOf<String, String>()
        bundle.curricula.forEach { curriculum ->
            val path = "curricula[${curriculum.id}]"
            curriculum.academicProgramId?.let { if (it !in programs) add(CatalogIssue(path, "Carrera inexistente: $it")) }
            if (curriculum.name.isBlank()) add(CatalogIssue(path, "Falta el nombre"))
            if (curriculum.versions.isEmpty()) add(CatalogIssue(path, "Un pensum necesita al menos una versión"))
            requireVerified(path, curriculum.sourceStatus, curriculum.source)
            uniqueIds("$path.versions.label", curriculum.versions.map { it.label })
            curriculum.versions.forEach { version -> validateVersion("$path.versions[${version.id}]", version, subjectNames) }
        }
    }

    private fun MutableList<CatalogIssue>.validateVersion(path: String, version: CurriculumVersionJson, subjectNames: MutableMap<String, String>) {
        if (version.label.isBlank()) add(CatalogIssue(path, "Falta la etiqueta de la versión"))
        listOfNotNull(version.effectiveFrom, version.effectiveTo).filterNot { it.isIsoDate() }.forEach {
            add(CatalogIssue(path, "Fecha de vigencia inválida: $it"))
        }
        val periods = uniqueIds("$path.periods", version.periods.map { it.id })
        uniqueIds("$path.periods.sequence", version.periods.map { it.sequence.toString() })
        version.periods.forEach { p ->
            if (p.sequence < 1) add(CatalogIssue("$path.periods[${p.id}]", "La secuencia debe ser 1 o mayor"))
            if (p.type !in periodTypes) add(CatalogIssue("$path.periods[${p.id}]", "Tipo de período desconocido: ${p.type}"))
            if (p.name.isBlank()) add(CatalogIssue("$path.periods[${p.id}]", "Falta el nombre"))
        }
        val subjects = uniqueIds("$path.subjects", version.subjects.map { it.id })
        version.subjects.forEach { s ->
            val subjectPath = "$path.subjects[${s.id}]"
            if (s.name.isBlank()) add(CatalogIssue(subjectPath, "Falta el nombre"))
            if (s.electiveOptions.isNotEmpty()) {
                if (s.electiveOptions.size < 2) add(CatalogIssue(subjectPath, "Una asignatura de elegir necesita al menos dos opciones"))
                if (s.electiveOptions.any { it.isBlank() || it.contains('\n') }) add(CatalogIssue(subjectPath, "Opción de elegir vacía o con saltos de línea"))
                if (s.electiveOptions.distinct().size != s.electiveOptions.size) add(CatalogIssue(subjectPath, "Opciones de elegir repetidas"))
            }
            if (s.periodId != null && s.periodId !in periods) add(CatalogIssue(subjectPath, "Período inexistente: ${s.periodId}"))
            // Una asignatura con el mismo ID en varias versiones es la misma asignatura: el nombre debe coincidir.
            val known = subjectNames.putIfAbsent(s.id, s.name)
            if (known != null && known != s.name) add(CatalogIssue(subjectPath, "La asignatura ${s.id} tiene otro nombre en otra versión"))
        }

        // Requisitos: claves válidas y, con el validador de dominio, referencias y ciclos.
        val placed = version.subjects.map { s ->
            PlacedSubject(
                CurriculumSubject(s.id, version.id, s.id, s.periodId, s.order, null),
                Subject(s.id, CurriculumOrigin.CATALOG, null, s.code, s.name, null),
            )
        }
        val periodModels = version.periods.map { CurriculumPeriod(it.id, version.id, it.name, it.sequence, PeriodType.OTHER) }
        val accepted = mutableListOf<RequirementGroup>()
        version.requirements.forEach { requirement ->
            val reqPath = "$path.requirements[${requirement.subjectId}]"
            if (requirement.subjectId !in subjects) add(CatalogIssue(reqPath, "Asignatura inexistente en la versión"))
            if (requirement.electiveOptionOf.isNotEmpty()) {
                val subjectOptions = version.subjects.firstOrNull { it.id == requirement.subjectId }?.electiveOptions.orEmpty()
                if (requirement.electiveOptionOf.size != requirement.options.size) {
                    add(CatalogIssue(reqPath, "electiveOptionOf debe tener una entrada por alternativa"))
                }
                if (requirement.electiveOptionOf.any { it != null && it !in subjectOptions }) {
                    add(CatalogIssue(reqPath, "electiveOptionOf nombra una opción que la asignatura no tiene"))
                }
            }
            requirement.options.forEachIndexed { index, option ->
                val optionPath = "$reqPath.options[$index]"
                val conditions = option.mapNotNull { c ->
                    val kind = kinds[c.kind]
                    if (kind == null) add(CatalogIssue(optionPath, "Tipo de condición desconocido: ${c.kind}"))
                    kind?.let { ConditionInput(c.subjectId, it) }
                }
                val result = RequirementValidator.validate(requirement.subjectId, conditions, placed, periodModels, accepted)
                result.errors.forEach { add(CatalogIssue(optionPath, it.describe())) }
                if (result.isValid) {
                    accepted += RequirementGroup(
                        "${requirement.subjectId}#$index", requirement.subjectId, index + 1,
                        conditions.map { RequirementCondition("${requirement.subjectId}#$index/${it.requiredCurriculumSubjectId}", "", it.kind, it.requiredCurriculumSubjectId) },
                    )
                }
            }
        }
    }

    private fun RequirementError.describe(): String = when (this) {
        RequirementError.EmptyGroup -> "Alternativa sin condiciones"
        RequirementError.SelfReference -> "La asignatura se requiere a sí misma"
        is RequirementError.NotInVersion -> "Asignaturas inexistentes en la versión: ${curriculumSubjectIds.sorted().joinToString()}"
        is RequirementError.DuplicateCondition -> "Asignatura repetida en la alternativa: $curriculumSubjectId"
        is RequirementError.Cycle -> "Ciclo de requisitos: ${path.joinToString(" → ")}"
    }

    /** Toda entrada institucional publicada debe estar verificada y citar su fuente. */
    private fun MutableList<CatalogIssue>.requireVerified(path: String, status: String, source: CatalogSourceJson?) {
        if (status != verified) add(CatalogIssue(path, "Solo se publican datos verificados (sourceStatus = $verified)"))
        if (source == null || source.title.isBlank() || !source.retrievedAt.isIsoDate()) {
            add(CatalogIssue(path, "Falta la fuente verificada (título y fecha de consulta)"))
        }
    }

    /** Registra los IDs repetidos o vacíos y devuelve el conjunto de IDs. */
    private fun MutableList<CatalogIssue>.uniqueIds(path: String, ids: List<String>): Set<String> {
        ids.filter { it.isBlank() }.forEach { _ -> add(CatalogIssue(path, "ID vacío")) }
        ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.forEach { add(CatalogIssue(path, "ID repetido: $it")) }
        return ids.toSet()
    }

    private fun String.isIsoDate(): Boolean = runCatching { LocalDate.parse(this) }.isSuccess
}
