package com.uniflow.app.domain.usecase.profile

import com.uniflow.app.domain.common.IdGenerator
import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.repository.StudentProfileRepository
import com.uniflow.app.domain.repository.UserPreferencesRepository
import java.time.Clock
import javax.inject.Inject

enum class ProfileValidationError {
    /** El nombre está vacío o solo contiene espacios. */
    NAME_REQUIRED,

    /** El nombre supera [StudentProfileRules.DISPLAY_NAME_MAX_LENGTH] caracteres tras recortar espacios. */
    NAME_TOO_LONG,
}

sealed interface CreateProfileResult {
    data class Success(val profile: StudentProfile) : CreateProfileResult
    data class Invalid(val error: ProfileValidationError) : CreateProfileResult
}

object StudentProfileRules {
    /** Límite del nombre visible: suficiente para nombre y apellidos, legible en la interfaz. */
    const val DISPLAY_NAME_MAX_LENGTH = 50

    fun validateDisplayName(name: String): ProfileValidationError? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> ProfileValidationError.NAME_REQUIRED
            trimmed.length > DISPLAY_NAME_MAX_LENGTH -> ProfileValidationError.NAME_TOO_LONG
            else -> null
        }
    }
}

/**
 * Crea el perfil local del primer uso y marca el onboarding como completado. No requiere
 * cuenta ni conexión.
 *
 * Es seguro reintentarlo: si el perfil ya existe (por ejemplo, porque falló la escritura de la
 * preferencia tras crearlo) no se crea otro; se devuelve el existente y se vuelve a marcar el
 * onboarding. Room es la fuente de verdad: el arranque decide por la existencia del perfil.
 */
class CreateStudentProfileUseCase @Inject constructor(
    private val profileRepository: StudentProfileRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(displayName: String): CreateProfileResult {
        StudentProfileRules.validateDisplayName(displayName)?.let { return CreateProfileResult.Invalid(it) }

        val profile = profileRepository.getProfile() ?: run {
            val now = clock.instant()
            StudentProfile(
                id = idGenerator.newId(),
                displayName = displayName.trim(),
                createdAt = now,
                updatedAt = now,
            ).also { profileRepository.createProfile(it) }
        }
        preferencesRepository.setOnboardingCompleted(true)
        return CreateProfileResult.Success(profile)
    }
}
