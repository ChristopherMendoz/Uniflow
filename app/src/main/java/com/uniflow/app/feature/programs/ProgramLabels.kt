package com.uniflow.app.feature.programs

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.core.os.ConfigurationCompat
import com.uniflow.app.R
import com.uniflow.app.domain.model.DayShift
import com.uniflow.app.domain.model.StudentProgram
import com.uniflow.app.domain.model.StudyMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/* Etiquetas visibles de los valores del dominio. Las claves persistidas no dependen de ellas. */

@get:StringRes
val StudyMode.labelRes: Int
    get() = when (this) {
        StudyMode.DAY -> R.string.study_mode_day
        StudyMode.SATURDAY -> R.string.study_mode_saturday
        StudyMode.SUNDAY -> R.string.study_mode_sunday
        StudyMode.EVENING -> R.string.study_mode_evening
        StudyMode.ONLINE -> R.string.study_mode_online
        StudyMode.HYBRID -> R.string.study_mode_hybrid
        StudyMode.CUSTOM -> R.string.study_mode_custom
    }

@get:StringRes
val DayShift.labelRes: Int
    get() = when (this) {
        DayShift.MORNING -> R.string.day_shift_morning
        DayShift.AFTERNOON -> R.string.day_shift_afternoon
        DayShift.MORNING_AND_AFTERNOON -> R.string.day_shift_morning_afternoon
    }

/** "Diurna · Matutino" o solo la modalidad si no hay horario. */
@Composable
fun studyModeText(program: StudentProgram): String {
    val mode = stringResource(program.studyMode.labelRes)
    val shift = program.dayShift ?: return mode
    return stringResource(R.string.programs_mode_with_shift, mode, stringResource(shift.labelRes))
}

/** Formateador de fechas de calendario según el idioma del dispositivo. */
@Composable
fun rememberDateFormatter(): DateTimeFormatter {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    return remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
}

fun DateTimeFormatter.formatDate(date: LocalDate): String = format(date)
