package com.uniflow.app.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.BrandColors

/*
 * Elementos de identidad de UniFlow (#4, docs/DESIGN_SYSTEM.md §7.6): logo, nombre con degradado,
 * fondo de marca, anillo de progreso, iconos en círculo y etiquetas. Los adornos son decorativos:
 * se ocultan a TalkBack y nunca son el único medio para comunicar un estado.
 */

/** Degradado de la marca: cian → azul eléctrico → violeta. */
val BrandGradient: Brush get() = Brush.linearGradient(listOf(BrandColors.Cyan, BrandColors.ElectricBlue, BrandColors.Violet))

/** Degradado de los botones y tarjetas destacadas: azul eléctrico → índigo → violeta. */
val ActionGradient: Brush get() = Brush.horizontalGradient(listOf(BrandColors.ElectricBlue, BrandColors.Indigo))

/** Birrete del logo. Decorativo: el nombre de la app lo anuncia el texto que lo acompaña. */
@Composable
fun UniFlowLogo(modifier: Modifier = Modifier, height: Dp = 48.dp) {
    Image(
        painter = painterResource(R.drawable.ic_uniflow_logo),
        contentDescription = null,
        modifier = modifier.height(height),
    )
}

/** «Uni» en el color del contenido y «Flow» con el degradado de la marca. */
@Composable
fun UniFlowWordmark(modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineLarge, color: Color = Color.Unspecified) {
    val text = buildAnnotatedString {
        append("Uni")
        withStyle(SpanStyle(brush = BrandGradient)) { append("Flow") }
    }
    Text(text, style = style, color = color, modifier = modifier.semantics { contentDescription = "UniFlow" })
}

/**
 * Fondo de marca: azul noche con formas curvas en azul y violeta, como en el diseño aprobado. Se
 * usa en la bienvenida y en la cabecera de Inicio, igual en tema claro y oscuro.
 */
@Composable
fun BrandBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .background(BrandColors.Navy)
            .drawBehind {
                val w = size.width
                val h = size.height
                // Brillo azul arriba a la izquierda.
                drawCircle(
                    brush = Brush.radialGradient(listOf(BrandColors.ElectricBlue.copy(alpha = 0.55f), Color.Transparent), center = Offset(w * 0.05f, h * 0.02f), radius = w * 0.75f),
                    radius = w * 0.75f,
                    center = Offset(w * 0.05f, h * 0.02f),
                )
                // Ola violeta abajo a la derecha.
                val wave = Path().apply {
                    moveTo(w * 0.35f, h)
                    cubicTo(w * 0.6f, h * 0.88f, w * 0.75f, h * 0.95f, w, h * 0.72f)
                    lineTo(w, h)
                    close()
                }
                drawPath(wave, Brush.linearGradient(listOf(BrandColors.Violet.copy(alpha = 0.75f), BrandColors.ElectricBlue.copy(alpha = 0.55f)), start = Offset(w * 0.4f, h), end = Offset(w, h * 0.7f)))
                // Curva azul tenue arriba a la derecha.
                drawCircle(
                    brush = Brush.radialGradient(listOf(BrandColors.Indigo.copy(alpha = 0.35f), Color.Transparent), center = Offset(w * 1.05f, h * 0.3f), radius = w * 0.55f),
                    radius = w * 0.55f,
                    center = Offset(w * 1.05f, h * 0.3f),
                )
            },
        content = content,
    )
}

/**
 * Anillo de progreso (0..1) con el verde de progreso y el contenido en el centro. El texto
 * accesible lo aporta quien lo usa ([description]).
 */
@Composable
fun ProgressRing(
    fraction: Float,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    strokeWidth: Dp = 12.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    progressColors: List<Color> = listOf(BrandColors.Green, BrandColors.GreenLight),
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(modifier.size(size).clearAndSetSemantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(trackColor, 0f, 360f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
            val sweep = 360f * fraction.coerceIn(0f, 1f)
            if (sweep > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(progressColors + progressColors.first()),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}

/** Icono decorativo dentro de un círculo de color. */
@Composable
fun IconCircle(
    @DrawableRes icon: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    Box(modifier.size(size).clip(CircleShape).background(containerColor), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = contentColor, modifier = Modifier.size(size * 0.5f))
    }
}

/** Etiqueta en forma de píldora (tipo de evento, estado). Siempre con texto, nunca solo color. */
@Composable
fun StatusPill(text: String, containerColor: Color, contentColor: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = contentColor,
        modifier = modifier.clip(CircleShape).background(containerColor).padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

/** Fondo con el degradado de acción, para tarjetas destacadas (p. ej. el programa actual). */
fun Modifier.actionGradient(shape: Shape): Modifier = clip(shape).background(ActionGradient)

/** Superficie translúcida sobre el fondo de marca. */
@Composable
fun BrandOverlay(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.clip(MaterialTheme.shapes.large).background(Color.White.copy(alpha = 0.08f)), content = content)
}
