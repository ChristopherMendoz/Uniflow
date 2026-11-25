package com.uniflow.app.domain.usecase.profile

import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.testing.FakeStudentProfileRepository
import com.uniflow.app.testing.FakeUserPreferencesRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class CreateStudentProfileUseCaseTest {

    private val now = Instant.parse("2026-11-24T12:00:00Z")
    private val profiles = FakeStudentProfileRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val useCase = CreateStudentProfileUseCase(
        profileRepository = profiles,
        preferencesRepository = preferences,
        idGenerator = { "perfil-1" },
        clock = Clock.fixed(now, ZoneOffset.UTC),
    )

    @Test
    fun nombreValido_creaElPerfilRecortadoYMarcaElOnboarding() = runTest {
        val result = useCase("  Ana López  ")

        val expected = StudentProfile(id = "perfil-1", displayName = "Ana López", createdAt = now, updatedAt = now)
        assertEquals(CreateProfileResult.Success(expected), result)
        assertEquals(expected, profiles.profile.value)
        assertTrue(preferences.state.value.onboardingCompleted)
    }

    @Test
    fun nombreVacioOSoloEspacios_esInvalidoYNoGuardaNada() = runTest {
        listOf("", "   ", "\t\n").forEach { name ->
            assertEquals(CreateProfileResult.Invalid(ProfileValidationError.NAME_REQUIRED), useCase(name))
        }
        assertNull(profiles.profile.value)
        assertFalse(preferences.state.value.onboardingCompleted)
    }

    @Test
    fun longitudMaxima_seCuentaTrasRecortarEspacios() = runTest {
        val max = "a".repeat(StudentProfileRules.DISPLAY_NAME_MAX_LENGTH)
        assertEquals(
            CreateProfileResult.Invalid(ProfileValidationError.NAME_TOO_LONG),
            useCase(max + "b"),
        )
        assertNull(profiles.profile.value)

        val result = useCase("  $max  ")
        assertTrue(result is CreateProfileResult.Success)
        assertEquals(max, profiles.profile.value?.displayName)
    }

    @Test
    fun perfilExistente_noSeDuplicaYSeVuelveAMarcarElOnboarding() = runTest {
        val existing = StudentProfile("previo", "Ana", Instant.EPOCH, Instant.EPOCH)
        profiles.profile.value = existing

        val result = useCase("Otro nombre")

        assertEquals(CreateProfileResult.Success(existing), result)
        assertEquals(0, profiles.createCalls)
        assertEquals(existing, profiles.profile.value)
        assertTrue(preferences.state.value.onboardingCompleted)
    }

    @Test
    fun falloAlMarcarElOnboarding_sePropagaYElReintentoNoDuplicaElPerfil() = runTest {
        preferences.writeFailure = IOException("disco lleno")
        val error = runCatching { useCase("Ana") }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals(1, profiles.createCalls)

        preferences.writeFailure = null
        val retry = useCase("Ana")

        assertTrue(retry is CreateProfileResult.Success)
        assertEquals(1, profiles.createCalls)
        assertTrue(preferences.state.value.onboardingCompleted)
    }
}
