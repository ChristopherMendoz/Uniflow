package com.uniflow.app.feature.onboarding

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.usecase.profile.ProfileValidationError
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun show(initial: OnboardingUiState, onSubmit: () -> Unit = {}) {
        composeRule.setContent {
            var state by remember { mutableStateOf(initial) }
            UniFlowTheme {
                OnboardingContent(state = state, onNameChange = { state = state.copy(name = it) }, onSubmit = onSubmit)
            }
        }
    }

    @Test
    fun muestraBienvenidaComoEncabezadoYCampoConAyuda() {
        show(OnboardingUiState())
        composeRule.onNode(isHeading()).assertTextContains(string(R.string.onboarding_title))
        composeRule.onNodeWithText(string(R.string.onboarding_name_supporting)).assertExists()
    }

    @Test
    fun errorDeValidacion_apareceJuntoAlCampoYConservaElTexto() {
        show(OnboardingUiState(name = "  ", nameError = ProfileValidationError.NAME_REQUIRED))

        val message = string(R.string.onboarding_name_error_required)
        // El error se asocia al propio campo para TalkBack, además de mostrarse debajo.
        composeRule.onNode(hasSetTextAction() and SemanticsMatcher.expectValue(SemanticsProperties.Error, message))
            .assertExists()
        composeRule.onNodeWithText(message).assertExists()
        composeRule.onNodeWithText(string(R.string.onboarding_name_supporting)).assertDoesNotExist()
    }

    @Test
    fun nombreDemasiadoLargo_indicaElLimite() {
        show(OnboardingUiState(name = "x", nameError = ProfileValidationError.NAME_TOO_LONG))
        composeRule.onNodeWithText(composeRule.activity.resources.getQuantityString(R.plurals.onboarding_name_error_too_long, 50, 50)).assertExists()
    }

    @Test
    fun escribirYPulsarComenzar_enviaElFormulario() {
        var submits = 0
        show(OnboardingUiState(), onSubmit = { submits++ })

        composeRule.onNode(hasSetTextAction()).performTextInput("Ana")
        composeRule.onNode(hasSetTextAction()).assertTextContains("Ana")
        composeRule.onNodeWithText(string(R.string.onboarding_submit)).performClick()
        assertEquals(1, submits)
    }

    @Test
    fun guardando_deshabilitaCampoYBoton() {
        show(OnboardingUiState(name = "Ana", isSaving = true))
        composeRule.onNodeWithText(string(R.string.onboarding_saving)).assertIsNotEnabled()
        // Un campo deshabilitado deja de exponer SetText; se localiza por su texto editable.
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)).assertIsNotEnabled()
    }

    @Test
    fun falloAlGuardar_muestraElErrorSinBorrarElNombre() {
        show(OnboardingUiState(name = "Ana", saveFailed = true))
        composeRule.onNodeWithText(string(R.string.onboarding_save_error)).assertExists()
        composeRule.onNode(hasSetTextAction()).assertTextContains("Ana")
    }
}
