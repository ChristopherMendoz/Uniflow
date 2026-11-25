package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import java.time.Clock
import javax.inject.Inject

/** Crea un programa activo asociado al perfil local. */
class CreateStudentProgramUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val programRepository: StudentProgramRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(input: ProgramInput): ProgramResult {
        val errors = ProgramValidator.validate(input)
        if (errors.isNotEmpty()) return ProgramResult.Invalid(errors)

        val profile = profileRepository.getProfile() ?: return ProgramResult.ProfileMissing
        val now = clock.instant()
        val program = StudentProgram(
            id = idGenerator.newId(),
            studentId = profile.id,
            customProgramName = input.name.trim(),
            studyMode = input.studyMode,
            dayShift = input.normalizedDayShift,
            status = ProgramStatus.ACTIVE,
            startDate = input.startDate,
            expectedEndDate = input.expectedEndDate,
            createdAt = now,
            updatedAt = now,
        )
        programRepository.createProgram(program)
        return ProgramResult.Success(program)
    }
}
