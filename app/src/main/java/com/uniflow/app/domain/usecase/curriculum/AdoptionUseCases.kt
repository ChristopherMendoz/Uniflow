package com.uniflow.app.domain.usecase.curriculum

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.common.TransactionRunner
import com.uniflow.app.domain.model.CurriculumOrigin
import com.uniflow.app.domain.model.CurriculumVersionStatus
import com.uniflow.app.domain.model.StudentCurriculum
import com.uniflow.app.domain.repository.CurriculumRepository
import com.uniflow.app.domain.repository.StudentCurriculumRepository
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import java.time.Clock
import javax.inject.Inject

sealed interface AdoptionResult {
    data class Success(val association: StudentCurriculum) : AdoptionResult

    /** El programa o la versión no existen (o el programa no es del perfil local). */
    data object NotFound : AdoptionResult

    /** La versión está retirada del catálogo: no se ofrece para nuevas adopciones. */
    data object VersionWithdrawn : AdoptionResult

    /** Es un pensum personal de otro programa: cada programa mantiene su propio pensum. */
    data object BelongsToOtherProgram : AdoptionResult
}

/**
 * Adopta una versión de pensum (del catálogo o personal del programa) como la activa del programa.
 *
 * Nunca reescribe historial: la asociación anterior se cierra con fecha de fin y se conserva.
 * Trasladar el progreso a la nueva versión (equivalencias) corresponde al motor académico (M4).
 * Adoptar la versión que ya está activa no cambia nada.
 */
class AdoptCurriculumVersionUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val programRepository: StudentProgramRepository,
    private val curriculumRepository: CurriculumRepository,
    private val studentCurriculumRepository: StudentCurriculumRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, versionId: String): AdoptionResult {
        val profile = profileRepository.getProfile() ?: return AdoptionResult.NotFound
        val program = programRepository.getProgram(programId)?.takeIf { it.studentId == profile.id }
            ?: return AdoptionResult.NotFound
        val version = curriculumRepository.getVersion(versionId) ?: return AdoptionResult.NotFound
        val curriculum = curriculumRepository.getCurriculum(version.curriculumId) ?: return AdoptionResult.NotFound

        if (curriculum.origin == CurriculumOrigin.CUSTOM && curriculum.ownerProgramId != program.id) {
            return AdoptionResult.BelongsToOtherProgram
        }
        studentCurriculumRepository.getActive(program.id)
            ?.takeIf { it.curriculumVersionId == versionId }
            ?.let { return AdoptionResult.Success(it) }
        if (version.status == CurriculumVersionStatus.WITHDRAWN) return AdoptionResult.VersionWithdrawn

        val association = StudentCurriculum(
            id = idGenerator.newId(),
            studentProgramId = program.id,
            curriculumVersionId = versionId,
            adoptedAt = clock.instant(),
            endedAt = null,
            isActive = true,
        )
        studentCurriculumRepository.adopt(association)
        return AdoptionResult.Success(association)
    }
}

/**
 * Crea un pensum personal vacío para el programa (con su primera versión) y lo adopta como
 * activo, todo en una sola transacción. Para programas cuyo pensum no está en el catálogo.
 */
class CreateAndAdoptEmptyCustomCurriculumUseCase @Inject constructor(
    private val createCustomCurriculum: CreateCustomCurriculumUseCase,
    private val adoptCurriculumVersion: AdoptCurriculumVersionUseCase,
    private val transactionRunner: TransactionRunner,
) {
    suspend operator fun invoke(
        programId: String,
        curriculumName: String,
        versionLabel: String,
    ): CurriculumResult<StudentCurriculum> = try {
        transactionRunner.run {
            when (val created = createCustomCurriculum(programId, curriculumName, version = VersionInput(versionLabel))) {
                is CurriculumResult.Success -> when (val adopted = adoptCurriculumVersion(programId, created.value.second.id)) {
                    is AdoptionResult.Success -> CurriculumResult.Success(adopted.association)
                    // No debería ocurrir con un pensum recién creado para este programa; se revierte todo.
                    else -> throw AdoptionFailed(adopted)
                }
                is CurriculumResult.Invalid -> created
                CurriculumResult.NotFound -> CurriculumResult.NotFound
                CurriculumResult.NotEditable -> CurriculumResult.NotEditable
                is CurriculumResult.Blocked -> created
            }
        }
    } catch (e: AdoptionFailed) {
        CurriculumResult.NotFound
    }

    /** Fuerza la reversión de la transacción si la adopción no se completa. */
    private class AdoptionFailed(val result: AdoptionResult) : RuntimeException()
}
