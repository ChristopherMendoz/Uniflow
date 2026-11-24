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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme

/**
 * Pantalla inicial mínima de la fundación técnica.
 * Solo comprueba que Compose, Material 3 y el tema de UniFlow están configurados;
 * se sustituirá por el flujo real de inicio (onboarding/dashboard) en issues posteriores.
 */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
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
            Text(
                text = stringResource(R.string.home_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp),
            )
            Text(
                text = stringResource(R.string.home_foundation_status),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp),
            )
        }
    }
}

@Preview(name = "Claro", showBackground = true)
@Composable
private fun HomeScreenLightPreview() {
    UniFlowTheme(darkTheme = false) { HomeScreen() }
}

@Preview(name = "Oscuro", showBackground = true)
@Composable
private fun HomeScreenDarkPreview() {
    UniFlowTheme(darkTheme = true) { HomeScreen() }
}
