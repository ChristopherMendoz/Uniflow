package com.uniflow.app

import com.uniflow.app.domain.model.StudentProfile
import com.uniflow.app.domain.usecase.profile.ObserveStudentProfileUseCase
import com.uniflow.app.testing.FakeStudentProfileRepository
import com.uniflow.app.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.Instant

class UniFlowAppViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val profiles = FakeStudentProfileRepository()
    private fun viewModel() = UniFlowAppViewModel(ObserveStudentProfileUseCase(profiles))

    @Test
    fun sinPerfil_iniciaEnElOnboarding() {
        assertEquals(AppStartState.Ready(StartDestination.ONBOARDING), viewModel().state.value)
    }

    @Test
    fun conPerfil_iniciaEnElInicio() {
        profiles.profile.value = StudentProfile("perfil-1", "Ana", Instant.EPOCH, Instant.EPOCH)
        assertEquals(AppStartState.Ready(StartDestination.HOME), viewModel().state.value)
    }

    @Test
    fun errorAlLeer_noAsumeQueNoHayPerfilYPermiteReintentar() {
        profiles.failure = IOException("base no disponible")
        val vm = viewModel()
        assertEquals(AppStartState.Error, vm.state.value)

        profiles.failure = null
        profiles.profile.value = StudentProfile("perfil-1", "Ana", Instant.EPOCH, Instant.EPOCH)
        vm.retry()
        assertEquals(AppStartState.Ready(StartDestination.HOME), vm.state.value)
    }

    @Test
    fun elDestinoSeDecideUnaVez_yNoCambiaAlCrearseElPerfil() {
        val vm = viewModel()
        profiles.profile.value = StudentProfile("perfil-1", "Ana", Instant.EPOCH, Instant.EPOCH)
        assertEquals(AppStartState.Ready(StartDestination.ONBOARDING), vm.state.value)
    }
}
