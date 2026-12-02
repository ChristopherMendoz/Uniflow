package com.uniflow.app.data.catalog

import android.content.Context
import com.uniflow.app.data.local.catalog.AcademicProgramEntity
import com.uniflow.app.data.local.catalog.CatalogImportDao
import com.uniflow.app.data.local.catalog.CatalogRevisionEntity
import com.uniflow.app.data.local.catalog.CountryEntity
import com.uniflow.app.data.local.catalog.FacultyEntity
import com.uniflow.app.data.local.catalog.UniversityEntity
import com.uniflow.app.data.local.curriculum.CurriculumEntity
import com.uniflow.app.data.local.curriculum.CurriculumPeriodEntity
import com.uniflow.app.data.local.curriculum.CurriculumSubjectEntity
import com.uniflow.app.data.local.curriculum.CurriculumVersionEntity
import com.uniflow.app.data.local.curriculum.RequirementConditionEntity
import com.uniflow.app.data.local.curriculum.RequirementGroupEntity
import com.uniflow.app.data.local.curriculum.SubjectEntity
import com.uniflow.app.domain.common.TransactionRunner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.security.MessageDigest
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Lee archivos del catálogo por ruta relativa a `assets/catalog/`. Abstracto para las pruebas. */
fun interface CatalogAssetSource {
    /** @throws IOException si el archivo no existe o no se puede leer. */
    fun read(path: String): String
}

class AndroidCatalogAssetSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CatalogAssetSource {
    override fun read(path: String): String = context.assets.open("catalog/$path").bufferedReader().use { it.readText() }
}

sealed interface CatalogInstallResult {
    data class Installed(val catalogVersion: String) : CatalogInstallResult
    data class AlreadyInstalled(val catalogVersion: String) : CatalogInstallResult

    /** Archivo ilegible o con formato/contenido inválido: no se escribió nada. */
    data class Invalid(val issues: List<CatalogIssue>) : CatalogInstallResult
}

/**
 * Carga el catálogo incluido en la app (docs/CATALOG_AND_BACKUP.md §1).
 *
 * 1. Si la versión del manifiesto ya está instalada, no hace nada.
 * 2. Lee y valida **todos** los archivos antes de escribir; ante cualquier problema no escribe nada.
 * 3. Inserta todo y registra la versión en una sola transacción, sin sobrescribir filas existentes
 *    (ni del catálogo ni personales). Repetir la carga no duplica registros.
 */
class CatalogInstaller @Inject constructor(
    private val source: CatalogAssetSource,
    private val dao: CatalogImportDao,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
) {
    private val json = Json { ignoreUnknownKeys = false } // Una clave desconocida es un error del archivo.

    suspend fun installBundled(): CatalogInstallResult {
        val manifestText = readOrNull(MANIFEST) ?: return invalid(MANIFEST, "No se pudo leer el manifiesto")
        val manifest = parse<CatalogManifest>(MANIFEST, manifestText) ?: return invalid(MANIFEST, "Manifiesto con formato inválido")
        if (dao.isInstalled(manifest.catalogVersion)) return CatalogInstallResult.AlreadyInstalled(manifest.catalogVersion)

        val texts = manifest.files.associateWith { readOrNull(it) }
        texts.filterValues { it == null }.keys.firstOrNull()?.let { return invalid(it, "No se pudo leer el archivo") }
        val files = texts.map { (path, text) -> parse<CatalogFile>(path, text!!) ?: return invalid(path, "Archivo con formato inválido") }

        val bundle = CatalogBundle(manifest, files)
        val issues = CatalogValidator.validate(bundle)
        if (issues.isNotEmpty()) return CatalogInstallResult.Invalid(issues)

        val now = clock.millis()
        transactionRunner.run {
            write(bundle, now)
            dao.insertRevision(
                CatalogRevisionEntity(
                    catalogVersion = manifest.catalogVersion,
                    schemaVersion = manifest.schemaVersion,
                    publishedAt = LocalDate.parse(manifest.publishedAt).toEpochDay(),
                    contentSha256 = sha256(listOf(manifestText) + manifest.files.map { texts.getValue(it)!! }),
                    installedAt = now,
                ),
            )
        }
        return CatalogInstallResult.Installed(manifest.catalogVersion)
    }

    private suspend fun write(bundle: CatalogBundle, now: Long) {
        val revision = bundle.manifest.catalogVersion
        dao.insertCountries(bundle.countries.map { CountryEntity(it.id, it.isoCode, it.name) })
        dao.insertUniversities(bundle.universities.map { UniversityEntity(it.id, it.countryId, it.name, it.shortName, it.website, it.sourceStatus, ACTIVE) })
        dao.insertFaculties(bundle.faculties.map { FacultyEntity(it.id, it.universityId, it.name, ACTIVE) })
        dao.insertAcademicPrograms(
            bundle.academicPrograms.map {
                AcademicProgramEntity(it.id, it.universityId, it.facultyId, it.name, it.degreeTitle, it.description, it.sourceStatus, ACTIVE)
            },
        )
        dao.insertCurricula(
            bundle.curricula.map {
                CurriculumEntity(it.id, CATALOG, null, it.academicProgramId, it.name, it.description, it.sourceStatus, null, now, now)
            },
        )
        val versions = bundle.curricula.flatMap { c -> c.versions.map { c to it } }
        dao.insertVersions(
            versions.map { (c, v) ->
                CurriculumVersionEntity(
                    v.id, c.id, v.label, v.effectiveFrom?.let { LocalDate.parse(it).toEpochDay() },
                    v.effectiveTo?.let { LocalDate.parse(it).toEpochDay() }, ACTIVE, revision, now, now,
                )
            },
        )
        dao.insertPeriods(versions.flatMap { (_, v) -> v.periods.map { CurriculumPeriodEntity(it.id, v.id, it.name, it.sequence, it.type) } })
        dao.insertSubjects(
            versions.flatMap { (_, v) -> v.subjects }.distinctBy { it.id }
                .map { SubjectEntity(it.id, CATALOG, null, it.code, it.name, null, null, it.electiveOptions.takeIf { o -> o.isNotEmpty() }?.joinToString("\n")) },
        )
        // Asignaturas ya instaladas por una versión anterior del catálogo, sin opciones de elegir.
        versions.flatMap { (_, v) -> v.subjects }.filter { it.electiveOptions.isNotEmpty() }.distinctBy { it.id }
            .forEach { dao.fillElectiveOptions(it.id, it.electiveOptions.joinToString("\n")) }
        dao.insertPlacements(
            versions.flatMap { (_, v) ->
                v.subjects.map { CurriculumSubjectEntity(placementId(v.id, it.id), v.id, it.id, it.periodId, it.order, null, null, null) }
            },
        )
        val groups = versions.flatMap { (_, v) ->
            v.requirements.flatMap { requirement ->
                requirement.options.mapIndexed { index, option ->
                    val target = placementId(v.id, requirement.subjectId)
                    val group = RequirementGroupEntity("$target#${index + 1}", target, index + 1, requirement.electiveOptionOf.getOrNull(index))
                    group to option.map { c ->
                        val required = placementId(v.id, c.subjectId)
                        RequirementConditionEntity("${group.id}/$required", group.id, c.kind, required)
                    }
                }
            }
        }
        dao.insertRequirementGroups(groups.map { it.first })
        dao.insertRequirementConditions(groups.flatMap { it.second })
    }

    private fun readOrNull(path: String): String? = try {
        source.read(path)
    } catch (e: IOException) {
        null
    }

    private inline fun <reified T> parse(path: String, text: String): T? = try {
        json.decodeFromString<T>(text)
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun invalid(path: String, message: String) = CatalogInstallResult.Invalid(listOf(CatalogIssue(path, message)))

    private fun sha256(parts: List<String>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        parts.forEach { digest.update(it.toByteArray(Charsets.UTF_8)) }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val MANIFEST = "catalog_manifest.json"
        private const val ACTIVE = "active"
        private const val CATALOG = "catalog"

        /** ID de la asignatura dentro de una versión del catálogo: estable entre cargas. */
        fun placementId(versionId: String, subjectId: String) = "$versionId/$subjectId"
    }
}
