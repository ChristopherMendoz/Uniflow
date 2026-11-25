package com.uniflow.app.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import com.uniflow.app.domain.usecase.profile.CreateStudentProfileUseCase
import com.uniflow.app.domain.usecase.profile.ProfileValidationError
import com.uniflow.app.testing.FakeStudentProfileRepository
import com.uniflow.app.testing.FakeUserPreferencesRepository
import com.uniflow.app.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.Clock

class OnboardingViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val profiles = FakeStudentProfileRepository()
    private val preferences = FakeUserPreferencesRepository()
    private val savedStateHandle = SavedStateHandle()

    private fun viewModel(handle: SavedStateHandle = savedStateHandle) = OnboardingViewModel(
        createStudentProfile = CreateStudentProfileUseCase(profiles, preferences, { "perfil-1" }, Clock.systemUTC()),
        savedStateHandle = handle,
    )

    @Test
    fun estadoInicial_campoVacioSinErrores() {
        assertEquals(OnboardingUiState(), viewModel().uiState.value)
    }

    @Test
    fun nombreValido_creaElPerfilYCompleta() {
        val vm = viewModel()
        vm.onNameChange("Ana")
        vm.onSubmit()

        val state = vm.uiState.value
        assertTrue(state.completed)
        assertFalse(state.isSaving)
        assertEquals("Ana", profiles.profile.value?.displayName)
    }

    @Test
    fun nombreInvalido_muestraElErrorYConservaLoEscrito() {
        val vm = viewModel()
        vm.onNameChange("   ")
        vm.onSubmit()

        val state = vm.uiState.value
        assertEquals(ProfileValidationError.NAME_REQUIRED, state.nameError)
        assertEquals("   ", state.name)
        assertFalse(state.completed)
        assertNull(profiles.profile.value)
    }

    @Test
    fun editarElNombre_limpiaElErrorDeValidacion() {
        val vm = viewModel()
        vm.onSubmit()
        assertEquals(ProfileValidationError.NAME_REQUIRED, vm.uiState.value.nameError)

        vm.onNameChange("A")
        assertNull(vm.uiState.value.nameError)
    }

    @Test
    fun falloDeAlmacenamiento_informaYPermiteReintentarSinPerderLoEscrito() {
        profiles.failure = IOException("sin espacio")
        val vm = viewModel()
        vm.onNameChange("Ana")
        vm.onSubmit()

        assertTrue(vm.uiState.value.saveFailed)
        assertEquals("Ana", vm.uiState.value.name)
        assertFalse(vm.uiState.value.isSaving)
        assertFalse(vm.uiState.value.completed)

        profiles.failure = null
        vm.onSubmit()
        assertTrue(vm.uiState.value.completed)
        assertFalse(vm.uiState.value.saveFailed)
    }

    @Test
    fun elNombreSobreviveALaRecreacionDelProceso() {
        viewModel().onNameChange("Ana")

        // Un ViewModel nuevo con el mismo SavedStateHandle equivale a restaurar tras la muerte del proceso.
        assertEquals("Ana", viewModel(SavedStateHandle(mapOf("onboarding_name" to savedStateHandle.get<String>("onboarding_name")))).uiState.value.name)
    }
}
