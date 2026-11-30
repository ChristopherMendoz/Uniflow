package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.common.DeleteOutcome
import com.uniflow.app.domain.repository.StudentProgramRepository
import com.uniflow.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import java.io.IOException
import javax.inject.Inject

enum class ProgramDeleteResult {
    DELETED,
    NOT_FOUND,

    /** Tiene pensum: se archiva, no se borra. */
    HAS_CURRICULUM,

    /** Tiene otros datos (períodos, tareas, exámenes…): se archiva, no se borra. */
    HAS_DATA,
}

/**
 * Elimina un programa vacío, por ejemplo uno creado por error. Uno con pensum o con datos no se
 * borra (se archiva), para no perder historial. Si era el programa actual, se olvida la selección
 * y el inicio pide elegir otro.
 */
class DeleteStudentProgramUseCase @Inject constructor(
    private val programRepository: StudentProgramRepository,
    private val preferencesRepository: UserPreferencesRepository,
) {
    /** Se ofrece eliminar solo si no tiene pensum; otros datos se detectan al intentarlo. */
    suspend fun isOffered(programId: String): Boolean = !programRepository.hasCurriculum(programId)

    suspend operator fun invoke(programId: String): ProgramDeleteResult {
        if (programRepository.getProgram(programId) == null) return ProgramDeleteResult.NOT_FOUND
        if (programRepository.hasCurriculum(programId)) return ProgramDeleteResult.HAS_CURRICULUM
        return when (programRepository.deleteProgram(programId)) {
            DeleteOutcome.NOT_FOUND -> ProgramDeleteResult.NOT_FOUND
            DeleteOutcome.BLOCKED -> ProgramDeleteResult.HAS_DATA
            DeleteOutcome.DELETED -> {
                if (preferencesRepository.preferences.first().activeProgramId == programId) {
                    try {
                        preferencesRepository.setActiveProgramId(null)
                    } catch (e: IOException) {
                        // El programa ya se borró: el inicio detecta que el elegido no existe y pide otro.
                    }
                }
                ProgramDeleteResult.DELETED
            }
        }
    }
}
