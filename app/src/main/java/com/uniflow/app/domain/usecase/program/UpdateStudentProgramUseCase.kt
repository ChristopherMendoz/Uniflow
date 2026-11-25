package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.repository.StudentProgramRepository
import java.time.Clock
import javax.inject.Inject

/**
 * Edita los datos descriptivos de un programa. No cambia su perfil, estado ni fecha de creación.
 */
class UpdateStudentProgramUseCase @Inject constructor(
    private val programRepository: StudentProgramRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(programId: String, input: ProgramInput): ProgramResult {
        val errors = ProgramValidator.validate(input)
        if (errors.isNotEmpty()) return ProgramResult.Invalid(errors)

        val current = programRepository.getProgram(programId) ?: return ProgramResult.NotFound
        val updated = current.copy(
            customProgramName = input.name.trim(),
            studyMode = input.studyMode,
            dayShift = input.normalizedDayShift,
            startDate = input.startDate,
            expectedEndDate = input.expectedEndDate,
            updatedAt = clock.instant(),
        )
        if (!programRepository.updateProgram(updated)) return ProgramResult.NotFound
        return ProgramResult.Success(updated)
    }
}
