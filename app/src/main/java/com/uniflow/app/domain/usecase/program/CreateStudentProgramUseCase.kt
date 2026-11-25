package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import com.uniflow.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.time.Clock
import javax.inject.Inject

/**
 * Crea un programa (estado activo) asociado al perfil local.
 *
 * Si todavía no se ha elegido ningún programa activo, el nuevo pasa a serlo: es la elección
 * evidente al crear el primero. Si ya hay una elección guardada (aunque haya dejado de ser
 * válida), no se cambia: elegir otro programa es decisión del estudiante.
 */
class CreateStudentProgramUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val programRepository: StudentProgramRepository,
    private val preferencesRepository: UserPreferencesRepository,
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
        selectIfNoneChosen(program.id)
        return ProgramResult.Success(program)
    }

    /**
     * El programa ya está guardado: un fallo al marcarlo como activo no debe anular la creación
     * (un reintento lo duplicaría). Sin elección guardada, la app pedirá elegirlo
     * (`ActiveProgramState.NeedsSelection`), así que no se pierde nada.
     */
    private suspend fun selectIfNoneChosen(programId: String) {
        try {
            if (preferencesRepository.preferences.first().activeProgramId == null) {
                preferencesRepository.setActiveProgramId(programId)
            }
        } catch (e: IOException) {
            // Consecuencia documentada arriba; no se registra para no exponer datos en logs.
        }
    }
}
