package com.uniflow.app.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.uniflow.app.core.designsystem.theme.BrandColors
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

/**
 * Acción principal: píldora con el degradado azul de la marca y texto blanco (5.2:1). Deshabilitada
 * usa los roles de Material 3.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes trailingIcon: Int? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 52.dp)
            .then(if (enabled) Modifier.clip(CircleShape).background(ActionGradient) else Modifier),
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = BrandColors.White),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
    ) {
        ButtonLabel(text)
        trailingIcon?.let {
            Spacer(Modifier.width(8.dp))
            Icon(painterResource(it), contentDescription = null, modifier = Modifier.size(20.dp))
        }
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
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = CircleShape,
        border = BorderStroke(1.dp, if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant),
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
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = CircleShape,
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
