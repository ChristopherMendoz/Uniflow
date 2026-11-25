package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.repository.StudentProgramRepository
import java.time.Clock
import javax.inject.Inject

/**
 * Archiva o restaura un programa. Archivar solo cambia su estado: no elimina el programa
 * ni ningún dato asociado.
 */
class SetStudentProgramStatusUseCase @Inject constructor(
    private val programRepository: StudentProgramRepository,
    private val clock: Clock,
) {
    suspend fun archive(programId: String): ProgramResult = setStatus(programId, ProgramStatus.ARCHIVED)

    suspend fun restore(programId: String): ProgramResult = setStatus(programId, ProgramStatus.ACTIVE)

    private suspend fun setStatus(programId: String, status: ProgramStatus): ProgramResult {
        val current = programRepository.getProgram(programId) ?: return ProgramResult.NotFound
        if (current.status == status) return ProgramResult.Success(current)

        val updated = current.copy(status = status, updatedAt = clock.instant())
        if (!programRepository.updateProgram(updated)) return ProgramResult.NotFound
        return ProgramResult.Success(updated)
    }
}
