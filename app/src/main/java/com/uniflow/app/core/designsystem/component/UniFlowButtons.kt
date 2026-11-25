package com.uniflow.app.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.uniflow.app.core.designsystem.theme.UniFlowTheme

/*
 * Acciones comunes sobre Material 3 (docs/DESIGN_SYSTEM.md §7.1):
 * - una sola acción primaria dominante por contexto;
 * - las secundarias, menos prominentes;
 * - las destructivas, con el rol de error. Confirmar antes de ejecutarlas cuando la pérdida
 *   sea relevante es responsabilidad de la pantalla que las usa.
 *
 * El objetivo táctil de 48 dp lo garantiza Material 3 (`minimumInteractiveComponentSize`) y lo
 * verifican las pruebas; la etiqueta ocupa varias líneas en lugar de recortarse con fuentes grandes.
 */

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    ) {
        ButtonLabel(text)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    ) {
        ButtonLabel(text)
    }
}

@Composable
fun DestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
    ) {
        ButtonLabel(text)
    }
}

@Composable
private fun ButtonLabel(text: String) {
    Text(text = text, textAlign = TextAlign.Center)
}

@Preview(name = "Botones · claro", showBackground = true)
@Composable
private fun ButtonsLightPreview() {
    UniFlowTheme(darkTheme = false) { ButtonsPreviewContent() }
}

@Preview(name = "Botones · oscuro", showBackground = true)
@Composable
private fun ButtonsDarkPreview() {
    UniFlowTheme(darkTheme = true) { ButtonsPreviewContent() }
}

@Composable
private fun ButtonsPreviewContent() {
    Surface {
        Column(
            modifier = Modifier.padding(UniFlowTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs),
        ) {
            PrimaryButton(text = "Guardar", onClick = {})
            SecondaryButton(text = "Cancelar", onClick = {})
            DestructiveButton(text = "Eliminar", onClick = {})
            PrimaryButton(text = "Deshabilitado", onClick = {}, enabled = false)
        }
    }
}
