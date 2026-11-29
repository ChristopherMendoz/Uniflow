package com.uniflow.app.feature.records

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.AttemptStatus

/*
 * Presentación de los estados académicos (DESIGN_SYSTEM §3.2): siempre texto e icono, nunca
 * solo color. Las claves persistidas no dependen de estas etiquetas.
 */

@get:StringRes
val AttemptStatus.labelRes: Int
    get() = when (this) {
        AttemptStatus.IN_PROGRESS -> R.string.attempt_status_in_progress
        AttemptStatus.PASSED -> R.string.attempt_status_passed
        AttemptStatus.EXEMPTED -> R.string.attempt_status_exempted
        AttemptStatus.FAILED -> R.string.attempt_status_failed
        AttemptStatus.WITHDRAWN -> R.string.attempt_status_withdrawn
    }

@get:DrawableRes
val AttemptStatus.iconRes: Int
    get() = when (this) {
        AttemptStatus.IN_PROGRESS -> R.drawable.ic_schedule
        AttemptStatus.PASSED -> R.drawable.ic_check
        AttemptStatus.EXEMPTED -> R.drawable.ic_done_all
        AttemptStatus.FAILED -> R.drawable.ic_close
        AttemptStatus.WITHDRAWN -> R.drawable.ic_remove
    }

/**
 * Color del estado. **Provisional** hasta definir los colores semánticos (success, info...) en
 * #4: usa roles de Material 3 ya existentes y está centralizado aquí para cambiarlo en un solo
 * sitio. Un retiro es neutro: no equivale a una reprobación (DESIGN_SYSTEM §3.3).
 */
@Composable
fun AttemptStatus.color(): Color = when (this) {
    AttemptStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
    // Verde de progreso (#4, DESIGN_SYSTEM §3.2): aprobada = éxito.
    AttemptStatus.PASSED, AttemptStatus.EXEMPTED -> UniFlowTheme.semantic.successText
    AttemptStatus.FAILED -> MaterialTheme.colorScheme.error
    AttemptStatus.WITHDRAWN -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Icono y texto del estado; TalkBack lo lee como un único texto. */
@Composable
fun AttemptStatusLabel(
    status: AttemptStatus,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelLarge,
) {
    val label = stringResource(status.labelRes)
    val color = status.color()
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs),
    ) {
        Icon(painterResource(status.iconRes), contentDescription = null, tint = color, modifier = Modifier.size(UniFlowTheme.spacing.lg))
        Text(label, style = style, color = color)
    }
}

/** "Convalidada" (#27): aprobada sin intento. Violeta (tertiary), como pide DESIGN_SYSTEM §3.2 para equivalencias, e icono propio de doble marca. */
@Composable
fun TransferredLabel(modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.labelLarge) {
    val label = stringResource(R.string.transfer_label)
    val color = MaterialTheme.colorScheme.tertiary
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs),
    ) {
        Icon(painterResource(R.drawable.ic_done_all), contentDescription = null, tint = color, modifier = Modifier.size(UniFlowTheme.spacing.lg))
        Text(label, style = style, color = color)
    }
}
