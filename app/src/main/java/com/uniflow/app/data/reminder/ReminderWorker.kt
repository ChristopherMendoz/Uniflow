package com.uniflow.app.data.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.uniflow.app.domain.common.ReminderTarget
import com.uniflow.app.domain.usecase.organization.GetReminderNoticeUseCase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Muestra el recordatorio al llegar su hora. Comprueba antes con la base que siga correspondiendo
 * (no completada, no borrada, ajuste activo). Las dependencias llegan por un `EntryPoint` de Hilt,
 * sin una fábrica de workers propia.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun getReminderNotice(): GetReminderNoticeUseCase
        fun notifier(): ReminderNotifier
    }

    override suspend fun doWork(): Result {
        val kind = inputData.getString(KEY_KIND)?.let { runCatching { ReminderTarget.Kind.valueOf(it) }.getOrNull() }
        val id = inputData.getString(KEY_ID)
        if (kind == null || id == null) return Result.failure()
        val deps = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java)
        val target = ReminderTarget(kind, id)
        deps.getReminderNotice()(target)?.let { deps.notifier().show(target, it) }
        return Result.success()
    }

    companion object {
        const val KEY_KIND = "kind"
        const val KEY_ID = "id"
    }
}
