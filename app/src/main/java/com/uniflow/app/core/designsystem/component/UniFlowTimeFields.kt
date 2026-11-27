package com.uniflow.app.core.designsystem.component

import android.text.format.DateFormat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.uniflow.app.R
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/* Horas del día (minutos desde las 00:00) compartidas por horario, tareas y exámenes. */

private const val MINUTES_PER_DAY = 24 * 60

/** Hora en el formato corto del dispositivo; las 24:00 se muestran como el último minuto del día. */
@Composable
@ReadOnlyComposable
fun formatMinute(minute: Int): String {
    val time = if (minute >= MINUTES_PER_DAY) LocalTime.of(23, 59) else LocalTime.of(minute / 60, minute % 60)
    return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(LocalConfiguration.current.locales[0]).format(time)
}

/** Selector de hora en formato de 12 o 24 horas según el dispositivo; devuelve minutos desde las 00:00. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockTimePickerDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val context = LocalContext.current
    val clamped = initial.coerceIn(0, MINUTES_PER_DAY - 1)
    val pickerState = rememberTimePickerState(
        initialHour = clamped / 60,
        initialMinute = clamped % 60,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state = pickerState) },
        confirmButton = { TextButton(onClick = { onConfirm(pickerState.hour * 60 + pickerState.minute) }) { Text(stringResource(R.string.dialog_accept)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}
