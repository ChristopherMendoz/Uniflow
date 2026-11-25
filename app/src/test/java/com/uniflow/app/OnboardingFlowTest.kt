package com.uniflow.app

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Flujo de primer uso de extremo a extremo con el grafo de Hilt real: Room y DataStore sobre
 * archivos del almacenamiento privado (aislado por prueba en Robolectric), sin conexión.
 */
@HiltAndroidTest
@Config(application = HiltTestApplication::class)
@RunWith(AndroidJUnit4::class)
class OnboardingFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    private fun string(id: Int, vararg args: Any): String =
        ApplicationProvider.getApplicationContext<HiltTestApplication>().getString(id, *args)

    /** Room y DataStore trabajan en Dispatchers.IO, que la regla de Compose no espera por sí sola. */
    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun primerUso_creaElPerfilYAlReabrirNoRepiteElOnboarding() {
        ActivityScenario.launch(MainActivity::class.java).use { first ->
            waitForText(string(R.string.onboarding_title))

            composeRule.onNode(hasSetTextAction()).performTextInput("  Ana  ")
            composeRule.onNodeWithText(string(R.string.onboarding_submit)).performClick()

            waitForText(string(R.string.home_greeting, "Ana"))
            // El onboarding salió de la pila: atrás desde el inicio cierra la app.
            first.onActivity { activity ->
                activity.onBackPressedDispatcher.onBackPressed()
                assertTrue(activity.isFinishing)
            }
        }

        // Abrir la app de nuevo: el perfil se conserva y se va directamente al inicio.
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(string(R.string.home_greeting, "Ana"))
            composeRule.onNodeWithText(string(R.string.onboarding_title)).assertDoesNotExist()
        }
    }

    @Test
    fun nombreVacio_muestraElErrorYNoSaleDelOnboarding() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(string(R.string.onboarding_title))

            composeRule.onNodeWithText(string(R.string.onboarding_submit)).performClick()

            waitForText(string(R.string.onboarding_name_error_required))
            composeRule.onNodeWithText(string(R.string.onboarding_title)).assertExists()
        }
    }
}
