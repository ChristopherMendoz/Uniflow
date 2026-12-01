package com.uniflow.app.data.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.uniflow.app.MainActivity
import com.uniflow.app.R
import com.uniflow.app.domain.common.ReminderTarget
import com.uniflow.app.domain.model.ReminderRule
import com.uniflow.app.domain.usecase.organization.ReminderNotice
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

/** Notificación local del recordatorio. No registra nada en logs (PROJECT_DEFINITION, privacidad). */
class ReminderNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    private val zone: ZoneId,
) {

    /** Sin permiso (Android 13+) o con las notificaciones desactivadas, no se muestra nada. */
    fun show(target: ReminderTarget, notice: ReminderNotice) {
        if (!canNotify()) return
        ensureChannel()
        val title = context.getString(
            if (notice.kind == ReminderTarget.Kind.TASK) R.string.reminder_notification_task else R.string.reminder_notification_exam,
            notice.title,
        )
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_schedule)
            .setContentTitle(title)
            .setContentText(whenText(notice.date, notice.minute))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            // En la pantalla bloqueada no se muestra el título de la tarea o el examen (#60).
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_schedule)
                    .setContentTitle(context.getString(R.string.reminder_notification_public))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .build(),
            )
            .build()
        @Suppress("MissingPermission") // Comprobado en canNotify().
        NotificationManagerCompat.from(context).notify(target.notificationId(), notification)
    }

    private fun canNotify(): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.reminder_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = context.getString(R.string.reminder_channel_description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun whenText(date: LocalDate, minute: Int?): String {
        val today = LocalDate.now(clock.withZone(zone))
        val day = when (date) {
            today -> context.getString(R.string.organization_today)
            today.plusDays(1) -> context.getString(R.string.organization_tomorrow)
            else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)
        }
        val time = LocalTime.of((minute ?: ReminderRule.DEFAULT_MINUTE) / 60, (minute ?: ReminderRule.DEFAULT_MINUTE) % 60)
        return if (minute == null) day else context.getString(R.string.organization_date_time, day, DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(time))
    }

    /** Identificador estable por elemento: un aviso nuevo del mismo elemento reemplaza al anterior. */
    private fun ReminderTarget.notificationId(): Int = "${kind.name}:$id".hashCode()

    private companion object {
        const val CHANNEL_ID = "reminders"
    }
}
