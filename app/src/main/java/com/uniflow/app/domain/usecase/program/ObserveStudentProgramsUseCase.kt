package com.uniflow.app.domain.usecase.program

import com.uniflow.app.domain.model.ProgramStatus
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.StudentProgramRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/** Lista los programas del perfil local con el estado indicado (activos o archivados). */
class ObserveStudentProgramsUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val programRepository: StudentProgramRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(status: ProgramStatus): Flow<List<StudentProgram>> =
        profileRepository.observeProfile().flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList()) else programRepository.observePrograms(profile.id, status)
        }
}
