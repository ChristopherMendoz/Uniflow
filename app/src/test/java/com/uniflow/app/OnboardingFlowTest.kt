package com.uniflow.app

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    private fun waitForNoText(text: String) {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty()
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
    fun crearProgramas_seListanYSeConservanAlReabrir() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(string(R.string.onboarding_title))
            composeRule.onNode(hasSetTextAction()).performTextInput("Ana")
            composeRule.onNodeWithText(string(R.string.onboarding_submit)).performClick()

            waitForText(string(R.string.home_open_programs))
            composeRule.onNodeWithText(string(R.string.home_open_programs)).performClick()
            waitForText(string(R.string.programs_empty_active_title))

            listOf("Ingeniería en Sistemas" to R.string.study_mode_day, "Administración" to R.string.study_mode_saturday)
                .forEach { (name, mode) ->
                    composeRule.onAllNodes(hasText(string(R.string.programs_add)))[0].performClick()
                    waitForText(string(R.string.program_form_new_title))
                    composeRule.onNode(hasSetTextAction()).performTextInput(name)
                    composeRule.onNodeWithText(string(mode)).performScrollTo().performClick()
                    composeRule.onNodeWithText(string(R.string.program_form_save)).performScrollTo().performClick()
                    // Al guardar se vuelve a la lista: el formulario desaparece y el programa aparece listado.
                    waitForNoText(string(R.string.program_form_new_title))
                    waitForText(name)
                }
            composeRule.onNodeWithText(string(R.string.programs_title)).assertExists()
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(string(R.string.home_open_programs))
            composeRule.onNodeWithText(string(R.string.home_open_programs)).performClick()
            waitForText("Ingeniería en Sistemas")
            composeRule.onNodeWithText("Administración").assertExists()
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
