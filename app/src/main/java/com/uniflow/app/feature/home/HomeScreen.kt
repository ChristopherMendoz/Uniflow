package com.uniflow.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme

/**
 * Inicio provisional tras el onboarding: saluda con el perfil local para confirmar que se
 * conserva. Se sustituirá por el dashboard o la lista de programas en issues posteriores.
 */
@Composable
fun HomeScreen(onOpenPrograms: () -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeContent(displayName = state.displayName, onOpenPrograms = onOpenPrograms)
}

@Composable
fun HomeContent(displayName: String?, onOpenPrograms: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = UniFlowTheme.spacing
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            if (displayName != null) {
                Text(
                    text = stringResource(R.string.home_greeting, displayName),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = spacing.maxContentWidth),
                )
            }
            Text(
                text = stringResource(R.string.home_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = spacing.maxContentWidth),
            )
            Text(
                text = stringResource(R.string.home_foundation_status),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = spacing.maxContentWidth),
            )
            PrimaryButton(text = stringResource(R.string.home_open_programs), onClick = onOpenPrograms)
        }
    }
}

@Preview(name = "Claro", showBackground = true)
@Composable
private fun HomeScreenLightPreview() {
    UniFlowTheme(darkTheme = false) { HomeContent(displayName = "Ana", onOpenPrograms = {}) }
}

@Preview(name = "Oscuro", showBackground = true)
@Composable
private fun HomeScreenDarkPreview() {
    UniFlowTheme(darkTheme = true) { HomeContent(displayName = "Ana", onOpenPrograms = {}) }
}
