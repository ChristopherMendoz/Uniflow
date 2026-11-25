package com.uniflow.app.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/* Campos de fecha de calendario (sin hora) compartidos por los formularios. */

/** Formateador de fechas de calendario según el idioma del dispositivo. */
@Composable
fun rememberDateFormatter(): DateTimeFormatter {
    // Idioma observable: si el usuario lo cambia, la pantalla se recompone con el nuevo formato.
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
}

fun DateTimeFormatter.formatDate(date: LocalDate): String = format(date)

/** Fila "Etiqueta: fecha" con acciones para elegirla y, si tiene valor, quitarla. */
@Composable
fun DateRow(
    label: String,
    date: LocalDate?,
    enabled: Boolean,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    val formatter = rememberDateFormatter()
    val value = date?.let { formatter.formatDate(it) } ?: stringResource(R.string.date_field_unset)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.date_field_value, label, value),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f, fill = true),
        )
        TextButton(onClick = onPick, enabled = enabled) { Text(stringResource(R.string.date_field_choose)) }
        if (date != null) {
            TextButton(onClick = onClear, enabled = enabled) { Text(stringResource(R.string.date_field_clear)) }
        }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

/** El selector trabaja en milisegundos UTC a medianoche; se convierte a fecha de calendario. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarDatePickerDialog(
    initial: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial?.toEpochDay()?.times(MILLIS_PER_DAY))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { pickerState.selectedDateMillis?.let { onConfirm(LocalDate.ofEpochDay(Math.floorDiv(it, MILLIS_PER_DAY))) } },
                enabled = pickerState.selectedDateMillis != null,
            ) { Text(stringResource(R.string.dialog_accept)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    ) {
        DatePicker(state = pickerState)
    }
}
