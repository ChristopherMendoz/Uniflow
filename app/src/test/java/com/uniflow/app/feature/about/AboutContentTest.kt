package com.uniflow.app.feature.about

import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pantalla «Acerca de»: versión, creador, enlaces y licencias. */
@RunWith(AndroidJUnit4::class)
class AboutContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    @Test
    fun muestraVersionCreador_yAbreLosEnlaces() {
        val opened = mutableListOf<String>()
        val events = mutableListOf<String>()
        composeRule.setContent {
            val handler = object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
            CompositionLocalProvider(LocalUriHandler provides handler) {
                UniFlowTheme { AboutContent(version = AppVersion("0.1.0-alpha.2", 2), onBack = { events += "back" }) }
            }
        }

        composeRule.onNodeWithText(string(R.string.about_version, "0.1.0-alpha.2", 2L)).assertExists()
        composeRule.onNodeWithText("ChristopherMendoz").performClick()
        composeRule.onNodeWithText("github.com/ChristopherMendoz/Uniflow").performClick()
        composeRule.onNodeWithText("Plus Jakarta Sans").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription(string(R.string.action_back)).performClick()

        assertEquals(
            listOf("https://github.com/ChristopherMendoz", "https://github.com/ChristopherMendoz/Uniflow", "https://openfontlicense.org"),
            opened,
        )
        assertEquals(listOf("back"), events)
    }

    @Test
    fun sinVersion_noMuestraLaPildora() {
        composeRule.setContent { UniFlowTheme { AboutContent(version = null, onBack = {}) } }
        composeRule.onNodeWithText("ChristopherMendoz").assertExists()
    }
}
