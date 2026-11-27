package com.uniflow.app

import androidx.compose.ui.test.hasContentDescription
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
            composeRule.onNodeWithText(string(R.string.home_open_programs)).performScrollTo().performClick()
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
            // Se espera a que el inicio cargue el programa actual antes de pulsar: si se pulsa
            // mientras aún carga, la recomposición puede perder el clic.
            waitForText("Ingeniería en Sistemas")
            waitForText(string(R.string.home_change_program))
            composeRule.onNodeWithText(string(R.string.home_open_programs)).performScrollTo().performClick()
            waitForText(string(R.string.programs_title))
            // "Ingeniería en Sistemas" ya aparece en el inicio: se espera al otro, que solo está en la lista.
            waitForText("Administración")
            composeRule.onNodeWithText(string(R.string.programs_title)).assertExists()
        }
    }

    @Test
    fun programaActual_seEligeSeConservaAlReabrirYSePideOtroAlArchivarlo() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(string(R.string.onboarding_title))
            composeRule.onNode(hasSetTextAction()).performTextInput("Ana")
            composeRule.onNodeWithText(string(R.string.onboarding_submit)).performClick()

            // Sin programas, el inicio ofrece añadir el primero, que pasa a ser el actual.
            waitForText(string(R.string.home_no_programs_title))
            createProgramFrom(string(R.string.programs_add), "Ingeniería", R.string.study_mode_day)
            waitForText(string(R.string.home_change_program))
            composeRule.onNodeWithText("Ingeniería").assertExists()

            // Un segundo programa no cambia el actual; se elige desde el selector.
            composeRule.onNodeWithText(string(R.string.home_open_programs)).performScrollTo().performClick()
            waitForText(string(R.string.programs_title))
            createProgramFrom(string(R.string.programs_add), "Derecho", R.string.study_mode_saturday)
            waitForText("Derecho")
            composeRule.onNode(hasContentDescription(string(R.string.action_back))).performClick()
            waitForText(string(R.string.home_change_program))
            composeRule.onNodeWithText("Ingeniería").assertExists()

            composeRule.onNodeWithText(string(R.string.home_change_program)).performScrollTo().performClick()
            waitForText(string(R.string.picker_title))
            waitForText("Derecho")
            composeRule.onNodeWithText("Derecho").performClick()
            waitForNoText(string(R.string.picker_title))
            waitForText("Derecho")
            composeRule.onNodeWithText("Ingeniería").assertDoesNotExist()
        }

        // Al reabrir, el programa actual se conserva.
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(string(R.string.home_change_program))
            composeRule.onNodeWithText("Derecho").assertExists()

            // Archivar el actual: el inicio lo detecta y pide elegir otro.
            composeRule.onNodeWithText(string(R.string.home_open_programs)).performScrollTo().performClick()
            waitForText("Derecho")
            composeRule.onNodeWithText("Derecho").performClick()
            waitForText(string(R.string.program_form_edit_title))
            composeRule.onNodeWithText(string(R.string.program_form_archive)).performScrollTo().performClick()
            composeRule.onNodeWithText(string(R.string.program_form_archive_confirm)).performClick()
            waitForNoText(string(R.string.program_form_edit_title))
            composeRule.onNode(hasContentDescription(string(R.string.action_back))).performClick()
            waitForText(string(R.string.home_needs_selection_archived))
        }
    }

    private fun createProgramFrom(addLabel: String, name: String, modeRes: Int) {
        waitForText(addLabel)
        composeRule.onAllNodes(hasText(addLabel))[0].performClick()
        waitForText(string(R.string.program_form_new_title))
        composeRule.onNode(hasSetTextAction()).performTextInput(name)
        composeRule.onNodeWithText(string(modeRes)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.program_form_save)).performScrollTo().performClick()
        waitForNoText(string(R.string.program_form_new_title))
    }

    @Test
    fun planDeEstudios_sinPensumSeCreaUnoPersonalYSeVeVacio() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(string(R.string.onboarding_title))
            composeRule.onNode(hasSetTextAction()).performTextInput("Ana")
            composeRule.onNodeWithText(string(R.string.onboarding_submit)).performClick()

            waitForText(string(R.string.home_no_programs_title))
            createProgramFrom(string(R.string.programs_add), "Ingeniería", R.string.study_mode_saturday)
            waitForText(string(R.string.home_open_plan))
            composeRule.onNodeWithText(string(R.string.home_open_plan)).performScrollTo().performClick()

            waitForText(string(R.string.plan_no_curriculum_title))
            composeRule.onNodeWithText(string(R.string.plan_create_personal)).performClick()
            waitForText(string(R.string.plan_empty_title))
            composeRule.onNodeWithText("Ingeniería").assertExists()
        }
    }

    @Test
    fun editorDePensum_construyeElPlanYSeConservaAlReabrir() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(string(R.string.onboarding_title))
            composeRule.onNode(hasSetTextAction()).performTextInput("Ana")
            composeRule.onNodeWithText(string(R.string.onboarding_submit)).performClick()
            waitForText(string(R.string.home_no_programs_title))
            createProgramFrom(string(R.string.programs_add), "Ingeniería", R.string.study_mode_saturday)
            waitForText(string(R.string.home_open_plan))
            composeRule.onNodeWithText(string(R.string.home_open_plan)).performScrollTo().performClick()
            waitForText(string(R.string.plan_create_personal))
            composeRule.onNodeWithText(string(R.string.plan_create_personal)).performClick()

            // Plan vacío → editor → nuevo período.
            waitForText(string(R.string.plan_edit))
            composeRule.onNodeWithText(string(R.string.plan_edit)).performClick()
            waitForText(string(R.string.editor_add_period))
            composeRule.onNodeWithText(string(R.string.editor_add_period)).performClick()
            waitForText(string(R.string.editor_period_dialog_new))
            composeRule.onNode(hasSetTextAction()).performTextInput("Semestre 1")
            composeRule.onNodeWithText(string(R.string.editor_save)).performClick()
            // El nombre también está en el diálogo: se espera a que se cierre y aparezca la sección.
            waitForNoText(string(R.string.editor_period_dialog_new))
            waitForText(string(R.string.editor_add_subject))

            // Nueva asignatura en ese período.
            composeRule.onNodeWithText(string(R.string.editor_add_subject)).performScrollTo().performClick()
            waitForText(string(R.string.subject_form_new_title))
            waitForText(string(R.string.subject_form_name)) // El formulario termina de cargar los períodos.
            composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("Programación I")
            composeRule.onAllNodes(hasSetTextAction())[2].performTextInput("4")
            composeRule.onNodeWithText(string(R.string.program_form_save)).performScrollTo().performClick()
            waitForNoText(string(R.string.subject_form_new_title))
            waitForText("Programación I")
        }

        // Al reabrir, el plan conserva el período y la asignatura.
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(string(R.string.home_open_plan))
            composeRule.onNodeWithText(string(R.string.home_open_plan)).performScrollTo().performClick()
            waitForText("Programación I")
            composeRule.onNodeWithText("Semestre 1").assertExists()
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
