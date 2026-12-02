package com.uniflow.app.domain.usecase.catalog

import com.uniflow.app.domain.model.AcademicProgram
import com.uniflow.app.domain.model.Country
import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.CurriculumVersionStatus
import com.uniflow.app.domain.model.Faculty
import com.uniflow.app.domain.model.PlacedSubject
import com.uniflow.app.domain.model.University
import com.uniflow.app.domain.repository.CatalogRepository
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.RequirementRepository
import com.uniflow.app.domain.usecase.curriculum.AdoptCurriculumVersionUseCase
import com.uniflow.app.domain.usecase.curriculum.AdoptionResult
import com.uniflow.app.domain.usecase.curriculum.ResolvedCondition
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/*
 * Selección de un pensum del catálogo al configurar un programa (#22, PRODUCT_SPEC §4.1): país,
 * universidad, facultad, carrera y versión. Solo lectura del catálogo; la adopción crea la
 * asociación personal y nunca modifica el catálogo.
 */

/** Una versión adoptable de un pensum del catálogo. */
data class CatalogVersionOption(val curriculum: Curriculum, val version: CurriculumVersion)

/** Hay al menos un país en el catálogo instalado: si no, no se ofrece elegir del catálogo. */
class ObserveCatalogAvailabilityUseCase @Inject constructor(private val catalog: CatalogRepository) {
    operator fun invoke(): Flow<Boolean> = catalog.observeCountries().map { it.isNotEmpty() }.distinctUntilChanged()
}

/** Niveles del catálogo, solo con entradas activas. */
class BrowseCatalogUseCase @Inject constructor(
    private val catalog: CatalogRepository,
    private val curricula: CurriculumRepository,
) {
    fun countries(): Flow<List<Country>> = catalog.observeCountries()

    fun universities(countryId: String): Flow<List<University>> = catalog.observeUniversities(countryId)

    fun faculties(universityId: String): Flow<List<Faculty>> = catalog.observeFaculties(universityId)

    /** Carreras de la universidad; con [facultyId], solo las de esa facultad. */
    fun programs(universityId: String, facultyId: String?): Flow<List<AcademicProgram>> =
        catalog.observeAcademicPrograms(universityId, facultyId)

    /**
     * Versiones vigentes de los pensums del catálogo de la carrera: por pensum y, dentro de cada
     * uno, la más reciente primero. Las retiradas no se ofrecen para nuevas adopciones.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun versions(academicProgramId: String): Flow<List<CatalogVersionOption>> =
        curricula.observeCatalogCurricula(academicProgramId).flatMapLatest { list ->
            val catalogOnly = list.filter { it.origin == CurriculumOrigin.CATALOG }
            if (catalogOnly.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(catalogOnly.map { curriculum -> curricula.observeVersions(curriculum.id).map { versions -> curriculum to versions } }) { pairs ->
                    pairs.flatMap { (curriculum, versions) ->
                        versions
                            .filter { it.status == CurriculumVersionStatus.ACTIVE }
                            .sortedWith(compareByDescending<CurriculumVersion> { it.effectiveFrom }.thenByDescending { it.versionLabel })
                            .map { CatalogVersionOption(curriculum, it) }
                    }
                }
            }
        }
}

/**
 * Adopta una versión **del catálogo** como el pensum del programa. Comprueba el origen: un pensum
 * personal no se elige desde aquí. La adopción en sí (cerrar la anterior sin borrar historial) es
 * la de [AdoptCurriculumVersionUseCase].
 */
class AdoptCatalogVersionUseCase @Inject constructor(
    private val curricula: CurriculumRepository,
    private val adopt: AdoptCurriculumVersionUseCase,
) {
    suspend operator fun invoke(programId: String, versionId: String): AdoptionResult {
        val version = curricula.getVersion(versionId) ?: return AdoptionResult.NotFound
        val curriculum = curricula.getCurriculum(version.curriculumId) ?: return AdoptionResult.NotFound
        if (curriculum.origin != CurriculumOrigin.CATALOG) return AdoptionResult.NotFound
        return adopt(programId, versionId)
    }
}

/** Asignatura de una versión del catálogo, con sus requisitos ya resueltos a nombres. */
data class CatalogPreviewSubject(
    val name: String,
    val code: String?,
    /** Alternativas (OR); cada una exige todas sus condiciones (AND). Vacío = sin requisitos. */
    val requirementAlternatives: List<List<ResolvedCondition>>,
    /** Si es de elegir (optativa), las opciones entre las que se elige (#155). */
    val electiveOptions: List<String> = emptyList(),
)

/** Período de la versión; [periodName] `null` agrupa las asignaturas sin período. */
data class CatalogPreviewSection(val periodName: String?, val subjects: List<CatalogPreviewSubject>)

data class CatalogPreview(val curriculumName: String, val versionLabel: String, val sections: List<CatalogPreviewSection>)

/**
 * Contenido de una versión del catálogo para revisarla antes de adoptarla. **Solo lectura:** no
 * asocia nada al programa ni escribe en ninguna tabla. Devuelve `null` si la versión no existe o
 * no es del catálogo (un pensum personal no se revisa desde aquí).
 */
class GetCatalogVersionPreviewUseCase @Inject constructor(
    private val curricula: CurriculumRepository,
    private val requirements: RequirementRepository,
) {
    suspend operator fun invoke(versionId: String): CatalogPreview? {
        val version = curricula.getVersion(versionId) ?: return null
        val curriculum = curricula.getCurriculum(version.curriculumId) ?: return null
        if (curriculum.origin != CurriculumOrigin.CATALOG) return null

        val periods = curricula.observePeriods(versionId).first().sortedBy { it.sequence }
        val placed = curricula.observePlacedSubjects(versionId).first()
        val namesByPlacement = placed.associate { it.placement.id to it.subject.name }
        val groupsByTarget = requirements.observeGroups(versionId).first().groupBy { it.targetCurriculumSubjectId }

        fun toPreview(item: PlacedSubject) = CatalogPreviewSubject(
            name = item.subject.name,
            code = item.subject.code,
            electiveOptions = item.subject.electiveOptions,
            requirementAlternatives = groupsByTarget[item.placement.id].orEmpty().sortedBy { it.displayOrder }.map { group ->
                group.conditions.map { condition ->
                    ResolvedCondition(condition.kind, condition.requiredCurriculumSubjectId, namesByPlacement[condition.requiredCurriculumSubjectId].orEmpty())
                }.sortedWith(compareBy({ it.kind }, { it.requiredName }))
            },
        )

        val byPeriod = placed.groupBy { it.placement.curriculumPeriodId }
        val sections = periods.map { period ->
            CatalogPreviewSection(period.name, byPeriod[period.id].orEmpty().sortedBy { it.placement.displayOrder }.map(::toPreview))
        }
        val unplaced = byPeriod[null].orEmpty().sortedBy { it.placement.displayOrder }.map(::toPreview)
        return CatalogPreview(curriculum.name, version.versionLabel, if (unplaced.isEmpty()) sections else sections + CatalogPreviewSection(null, unplaced))
    }
}
