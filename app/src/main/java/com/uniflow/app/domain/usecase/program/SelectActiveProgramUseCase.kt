package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import com.uniflow.app.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Elige el programa activo. Solo acepta programas existentes, del perfil local y no archivados;
 * en otro caso no modifica la preferencia.
 */
class SelectActiveProgramUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val programRepository: StudentProgramRepository,
    private val preferencesRepository: UserPreferencesRepository,
) {
    suspend operator fun invoke(programId: String): ProgramResult {
        val profile = profileRepository.getProfile() ?: return ProgramResult.ProfileMissing
        val program = programRepository.getProgram(programId)
            ?.takeIf { it.studentId == profile.id }
            ?: return ProgramResult.NotFound
        if (program.status != ProgramStatus.ACTIVE) return ProgramResult.Invalid(setOf(ProgramValidationError.PROGRAM_ARCHIVED))
        preferencesRepository.setActiveProgramId(program.id)
        return ProgramResult.Success(program)
    }
}
