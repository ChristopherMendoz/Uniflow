package com.uniflow.app.data.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.uniflow.app.domain.common.ReminderScheduler
import com.uniflow.app.domain.common.ReminderTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/**
 * Recordatorios con WorkManager (decisión del usuario, #41). Un trabajo único por tarea o examen,
 * que se reemplaza al cambiar. WorkManager lo conserva tras reiniciar el dispositivo; Android puede
 * retrasarlo unos minutos para ahorrar batería.
 */
class WorkManagerReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
) : ReminderScheduler {

    private val workManager get() = WorkManager.getInstance(context)

    override fun schedule(target: ReminderTarget, at: Instant) {
        val delay = Duration.between(clock.instant(), at).coerceAtLeast(Duration.ZERO)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay)
            .setInputData(workDataOf(ReminderWorker.KEY_KIND to target.kind.name, ReminderWorker.KEY_ID to target.id))
            .addTag(TAG)
            .build()
        workManager.enqueueUniqueWork(workName(target), ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel(target: ReminderTarget) {
        workManager.cancelUniqueWork(workName(target))
    }

    override fun cancelAll() {
        workManager.cancelAllWorkByTag(TAG)
    }

    private fun workName(target: ReminderTarget) = "reminder-${target.kind.name.lowercase()}-${target.id}"

    private companion object {
        const val TAG = "uniflow-reminder"
    }
}
