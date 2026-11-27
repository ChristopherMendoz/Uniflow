package com.uniflow.app.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Sustituye `Dispatchers.Main` para probar ViewModels que usan `viewModelScope`.
 *
 * Los ViewModels de las pruebas no se destruyen solos: sus corrutinas siguen vivas y, al cerrar la
 * base en `@After`, Room las reanuda desde sus hilos sobre `Dispatchers.Main` mientras la regla lo
 * restablece («Dispatchers.Main is used concurrently with setting it»). Para evitarlo, registrar
 * cada ViewModel con [track] y llamar a [cancelViewModels] antes de cerrar la base.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {

    private val viewModels = mutableListOf<ViewModel>()

    fun <T : ViewModel> track(viewModel: T): T = viewModel.also { synchronized(viewModels) { viewModels += it } }

    /** Cancela las corrutinas de los ViewModels registrados. Se puede llamar más de una vez. */
    fun cancelViewModels() {
        val tracked = synchronized(viewModels) { viewModels.toList().also { viewModels.clear() } }
        tracked.forEach { it.viewModelScope.cancel() }
    }

    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)

    override fun finished(description: Description) {
        cancelViewModels()
        Dispatchers.resetMain()
    }
}
