package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import com.uniflow.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Programa activo validado. Reacciona a cambios de la preferencia y de los programas: si el
 * programa elegido se archiva o desaparece, emite [ActiveProgramState.NeedsSelection] con el
 * motivo. Nunca elige otro programa por su cuenta ni modifica la preferencia.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveActiveProgramUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val programRepository: StudentProgramRepository,
    private val preferencesRepository: UserPreferencesRepository,
) {
    operator fun invoke(): Flow<ActiveProgramState> =
        profileRepository.observeProfile().flatMapLatest { profile ->
            if (profile == null) return@flatMapLatest flowOf(ActiveProgramState.NoActivePrograms)
            combine(
                preferencesRepository.preferences.map { it.activeProgramId }.distinctUntilChanged(),
                programRepository.observePrograms(profile.id, ProgramStatus.ACTIVE),
            ) { selectedId, activePrograms ->
                val selected = activePrograms.firstOrNull { it.id == selectedId }
                when {
                    selected != null -> ActiveProgramState.Selected(selected)
                    activePrograms.isEmpty() -> ActiveProgramState.NoActivePrograms
                    selectedId == null -> ActiveProgramState.NeedsSelection(ActiveProgramState.Reason.NONE_SELECTED)
                    else -> {
                        // El elegido no está entre los activos del perfil: averiguar por qué.
                        val stored = programRepository.getProgram(selectedId)
                        val archived = stored != null && stored.studentId == profile.id &&
                            stored.status == ProgramStatus.ARCHIVED
                        ActiveProgramState.NeedsSelection(
                            if (archived) ActiveProgramState.Reason.ARCHIVED else ActiveProgramState.Reason.MISSING,
                        )
                    }
                }
            }
        }.distinctUntilChanged()
}
