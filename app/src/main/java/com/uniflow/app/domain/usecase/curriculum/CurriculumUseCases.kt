package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.model.Curriculum
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumPeriod
import com.uniflow.app.domain.model.CurriculumVersion
import com.uniflow.app.domain.model.CurriculumVersionStatus
import com.uniflow.app.domain.model.PeriodType
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Datos de una versión tal como los introduce el estudiante. */
data class VersionInput(
    val versionLabel: String,
    val effectiveFrom: LocalDate? = null,
    val effectiveTo: LocalDate? = null,
)

internal object CurriculumValidator {
    fun validateVersion(input: VersionInput): Set<CurriculumValidationError> = buildSet {
        if (input.versionLabel.isBlank()) add(CurriculumValidationError.VERSION_LABEL_REQUIRED)
        val from = input.effectiveFrom
        val to = input.effectiveTo
        if (from != null && to != null && to.isBefore(from)) add(CurriculumValidationError.EFFECTIVE_RANGE_INVALID)
    }
}

/**
 * Crea un pensum personal vacío para un programa del perfil local, con su primera versión,
 * en una sola transacción. Los períodos y asignaturas se añaden después.
 */
class CreateCustomCurriculumUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val programRepository: StudentProgramRepository,
    private val curriculumRepository: CurriculumRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(
        programId: String,
        name: String,
        description: String? = null,
        version: VersionInput,
    ): CurriculumResult<Pair<Curriculum, CurriculumVersion>> {
        val errors = buildSet {
            if (name.isBlank()) add(CurriculumValidationError.NAME_REQUIRED)
            addAll(CurriculumValidator.validateVersion(version))
        }
        if (errors.isNotEmpty()) return CurriculumResult.Invalid(errors)

        val profile = profileRepository.getProfile() ?: return CurriculumResult.NotFound
        val program = programRepository.getProgram(programId)?.takeIf { it.studentId == profile.id }
            ?: return CurriculumResult.NotFound

        val now = clock.instant()
        val curriculum = Curriculum(
            id = idGenerator.newId(),
            origin = CurriculumOrigin.CUSTOM,
            ownerProgramId = program.id,
            academicProgramId = null,
            name = name.trim(),
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            sourceStatus = null,
            derivedFromVersionId = null,
            createdAt = now,
            updatedAt = now,
        )
        val firstVersion = newVersion(curriculum.id, version, now)
        curriculumRepository.createCurriculumWithVersion(curriculum, firstVersion)
        return CurriculumResult.Success(curriculum to firstVersion)
    }

    private fun newVersion(curriculumId: String, input: VersionInput, now: java.time.Instant) = CurriculumVersion(
        id = idGenerator.newId(),
        curriculumId = curriculumId,
        versionLabel = input.versionLabel.trim(),
        effectiveFrom = input.effectiveFrom,
        effectiveTo = input.effectiveTo,
        status = CurriculumVersionStatus.ACTIVE,
        sourceRevision = null,
        createdAt = now,
        updatedAt = now,
    )
}

/** Añade una versión a un pensum personal. La etiqueta no puede repetirse dentro del pensum. */
class CreateCurriculumVersionUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(curriculumId: String, input: VersionInput): CurriculumResult<CurriculumVersion> {
        val errors = CurriculumValidator.validateVersion(input)
        if (errors.isNotEmpty()) return CurriculumResult.Invalid(errors)

        val curriculum = curriculumRepository.getCurriculum(curriculumId) ?: return CurriculumResult.NotFound
        if (curriculum.origin != CurriculumOrigin.CUSTOM) return CurriculumResult.NotEditable

        val label = input.versionLabel.trim()
        if (curriculumRepository.versionLabelExists(curriculumId, label)) {
            return CurriculumResult.Invalid(setOf(CurriculumValidationError.VERSION_LABEL_DUPLICATE))
        }
        val now = clock.instant()
        val version = CurriculumVersion(
            id = idGenerator.newId(),
            curriculumId = curriculumId,
            versionLabel = label,
            effectiveFrom = input.effectiveFrom,
            effectiveTo = input.effectiveTo,
            status = CurriculumVersionStatus.ACTIVE,
            sourceRevision = null,
            createdAt = now,
            updatedAt = now,
        )
        curriculumRepository.createVersion(version)
        return CurriculumResult.Success(version)
    }
}

/**
 * Comprueba que una versión exista y pertenezca a un pensum personal editable.
 * Devuelve el error a informar, o `null` si se puede modificar.
 */
internal suspend fun CurriculumRepository.editableVersionError(versionId: String): CurriculumResult<Nothing>? {
    val version = getVersion(versionId) ?: return CurriculumResult.NotFound
    val curriculum = getCurriculum(version.curriculumId) ?: return CurriculumResult.NotFound
    return if (curriculum.origin == CurriculumOrigin.CUSTOM) null else CurriculumResult.NotEditable
}

/** Añade un período al final de una versión de un pensum personal (cualquier tipo de período). */
class AddCurriculumPeriodUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
    private val idGenerator: IdGenerator,
) {
    suspend operator fun invoke(versionId: String, name: String, periodType: PeriodType): CurriculumResult<CurriculumPeriod> {
        if (name.isBlank()) return CurriculumResult.Invalid(setOf(CurriculumValidationError.PERIOD_NAME_REQUIRED))
        curriculumRepository.editableVersionError(versionId)?.let { return it }

        val period = curriculumRepository.appendPeriod(
            CurriculumPeriod(
                id = idGenerator.newId(),
                curriculumVersionId = versionId,
                name = name.trim(),
                sequence = 0, // La asigna el repositorio dentro de la transacción.
                periodType = periodType,
            ),
        )
        return CurriculumResult.Success(period)
    }
}

/** Cambia el nombre y el tipo de un período. No cambia su versión ni su posición. */
class UpdateCurriculumPeriodUseCase @Inject constructor(
    private val curriculumRepository: CurriculumRepository,
) {
    suspend operator fun invoke(periodId: String, name: String, periodType: PeriodType): CurriculumResult<CurriculumPeriod> {
        if (name.isBlank()) return CurriculumResult.Invalid(setOf(CurriculumValidationError.PERIOD_NAME_REQUIRED))
        val period = curriculumRepository.getPeriod(periodId) ?: return CurriculumResult.NotFound
        curriculumRepository.editableVersionError(period.curriculumVersionId)?.let { return it }

        val updated = period.copy(name = name.trim(), periodType = periodType)
        if (!curriculumRepository.updatePeriod(updated)) return CurriculumResult.NotFound
        return CurriculumResult.Success(updated)
    }
}
