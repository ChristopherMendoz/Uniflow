package com.uniflow.app.feature.schedule

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.core.os.ConfigurationCompat
import com.uniflow.app.R
import com.uniflow.app.domain.model.ScheduleConflicts
import com.uniflow.app.domain.usecase.schedule.ScheduleEntry
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/* Textos de horas y días del horario, con el idioma del dispositivo. */

@Composable
@ReadOnlyComposable
private fun locale(): Locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()

/** Nombre completo del día, con mayúscula inicial («Lunes»). */
@Composable
@ReadOnlyComposable
fun dayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, locale()).replaceFirstChar { it.titlecase(locale()) }

/** Nombre corto del día («Lun»). */
@Composable
@ReadOnlyComposable
fun dayShortName(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, locale()).trimEnd('.').replaceFirstChar { it.titlecase(locale()) }

/** Hora en el formato corto del dispositivo; las 24:00 se muestran como el último minuto del día. */
@Composable
@ReadOnlyComposable
fun formatMinute(minute: Int): String {
    val time = if (minute >= ScheduleConflicts.MINUTES_PER_DAY) LocalTime.of(23, 59) else LocalTime.of(minute / 60, minute % 60)
    return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale()).format(time)
}

@Composable
@ReadOnlyComposable
fun timeRange(start: Int, end: Int): String = stringResource(R.string.schedule_time_range, formatMinute(start), formatMinute(end))

/** Nombre visible del bloque; si su asignatura ya no está en el plan, se indica. */
@Composable
@ReadOnlyComposable
fun entryName(entry: ScheduleEntry): String = entry.name ?: stringResource(R.string.schedule_subject_missing)

/** Lunes a sábado siempre; el domingo solo si tiene bloques. */
fun visibleDays(entries: List<ScheduleEntry>): List<DayOfWeek> =
    DayOfWeek.entries.filter { it != DayOfWeek.SUNDAY || entries.any { entry -> entry.block.dayOfWeek == DayOfWeek.SUNDAY } }
