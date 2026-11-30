package com.uniflow.app.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme

/*
 * Estados comunes de las pantallas que dependen de datos (docs/DESIGN_SYSTEM.md §7.4).
 * Las pantallas eligen cuál mostrar según su estado de UI (docs/ARCHITECTURE.md §7); estos
 * componentes solo presentan, no deciden.
 *
 * Todos ocupan el espacio disponible, centran el contenido con un ancho máximo legible y
 * se desplazan verticalmente si el texto escalado no cabe, para que nunca se recorte.
 */

/** Acción ofrecida por un estado vacío o de error. */
data class StateAction(val label: String, val onClick: () -> Unit)

@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String? = null,
) {
    val description = message ?: stringResource(R.string.state_loading)
    StateLayout(
        // Un único nodo accesible que se anuncia al aparecer; el indicador visual no se lee aparte.
        modifier = modifier.clearAndSetSemantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        CircularProgressIndicator()
        if (message != null) {
            StateMessage(message)
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: StateAction? = null,
    /** Alternativa a [action], debajo de ella (p. ej. importar en vez de crear). */
    secondaryAction: StateAction? = null,
    /** Otra alternativa, debajo de [secondaryAction]. */
    tertiaryAction: StateAction? = null,
) {
    StateLayout(modifier = modifier) {
        StateTitle(title)
        StateMessage(message)
        action?.let { PrimaryButton(text = it.label, onClick = it.onClick) }
        secondaryAction?.let { SecondaryButton(text = it.label, onClick = it.onClick) }
        tertiaryAction?.let { SecondaryButton(text = it.label, onClick = it.onClick) }
    }
}

/**
 * Error recuperable. El mensaje debe explicar qué falló y, cuando se pueda, cómo resolverlo.
 * Si [onRetry] es nulo no se ofrece reintento (error que requiere otra intervención).
 */
@Composable
fun ErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    retryLabel: String = stringResource(R.string.state_retry),
) {
    StateLayout(modifier = modifier) {
        StateTitle(title, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        StateMessage(message)
        onRetry?.let { PrimaryButton(text = retryLabel, onClick = it) }
    }
}

@Composable
private fun StateLayout(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = UniFlowTheme.spacing
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.md, vertical = spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = spacing.maxContentWidth),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
private fun StateTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun StateMessage(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

// Textos de ejemplo solo para previsualizar la composición; no se muestran en la app.

@Preview(name = "Carga · claro", showBackground = true)
@Composable
private fun LoadingLightPreview() {
    UniFlowTheme(darkTheme = false) { Surface { LoadingState(message = "Cargando tus programas…") } }
}

@Preview(name = "Carga · oscuro", showBackground = true)
@Composable
private fun LoadingDarkPreview() {
    UniFlowTheme(darkTheme = true) { Surface { LoadingState() } }
}

@Preview(name = "Vacío · claro", showBackground = true)
@Composable
private fun EmptyLightPreview() {
    UniFlowTheme(darkTheme = false) { Surface { EmptyPreviewContent() } }
}

@Preview(name = "Vacío · oscuro", showBackground = true)
@Composable
private fun EmptyDarkPreview() {
    UniFlowTheme(darkTheme = true) { Surface { EmptyPreviewContent() } }
}

@Preview(name = "Error · claro", showBackground = true)
@Composable
private fun ErrorLightPreview() {
    UniFlowTheme(darkTheme = false) { Surface { ErrorPreviewContent() } }
}

@Preview(name = "Error · oscuro", showBackground = true, fontScale = 2f)
@Composable
private fun ErrorDarkLargeFontPreview() {
    UniFlowTheme(darkTheme = true) { Surface { ErrorPreviewContent() } }
}

@Composable
private fun EmptyPreviewContent() {
    EmptyState(
        title = "Todavía no hay programas",
        message = "Añade tu primer programa académico para empezar a organizar tu trayectoria.",
        action = StateAction(label = "Añadir programa", onClick = {}),
    )
}

@Composable
private fun ErrorPreviewContent() {
    ErrorState(
        title = "No se pudieron cargar los datos",
        message = "Ocurrió un problema al leer la información guardada en el dispositivo.",
        onRetry = {},
    )
}
