package com.uniflow.app.domain.usecase.profile

import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.repository.StudentProfileRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Perfil local actual, o `null` si todavía no se completó el primer uso. */
class ObserveStudentProfileUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
) {
    operator fun invoke(): Flow<StudentProfile?> = profileRepository.observeProfile()
}
