package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.repository.StudentProgramRepository
import javax.inject.Inject

/** Programa por ID, o `null` si no existe. */
class GetStudentProgramUseCase @Inject constructor(
    private val programRepository: StudentProgramRepository,
) {
    suspend operator fun invoke(programId: String): StudentProgram? = programRepository.getProgram(programId)
}
