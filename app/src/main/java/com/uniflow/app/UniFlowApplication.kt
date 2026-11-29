package com.uniflow.app

import android.app.Application
import android.util.Log
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.data.backup.BackupPaths
import com.uniflow.app.data.backup.PendingRestoreApplier
import com.uniflow.app.data.catalog.CatalogInstallResult
import com.uniflow.app.data.catalog.CatalogInstaller
import com.uniflow.app.domain.usecase.organization.ReminderSync
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class UniFlowApplication : Application() {

    @Inject lateinit var catalogInstaller: CatalogInstaller

    @Inject @IoDispatcher lateinit var ioDispatcher: CoroutineDispatcher

    @Inject lateinit var reminderSync: ReminderSync

    private companion object {
        const val TAG = "UniFlowCatalog"
    }

    override fun onCreate() {
        // Antes de que Hilt cree nada que pueda abrir Room: una restauración confirmada sustituye la
        // base solo sin conexiones abiertas (docs/CATALOG_AND_BACKUP.md §6). Solo se registra el
        // tipo de error, nunca contenido.
        runCatching { PendingRestoreApplier(BackupPaths(this)).apply() }
            .onFailure { Log.w("UniFlowBackup", "No se pudo aplicar la restauración: ${it.javaClass.simpleName}") }
        super.onCreate()
        // Carga el catálogo incluido en la app en segundo plano: no bloquea el arranque ni el
        // onboarding, y es idempotente (si la versión ya está instalada, no hace nada). Un catálogo
        // inválido no escribe nada; no se registra su contenido en logs.
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            val outcome = runCatching { catalogInstaller.installBundled() }
            // Solo el tipo de resultado y el número de problemas: nunca el contenido del catálogo.
            val result = outcome.getOrNull()
            when {
                outcome.isFailure -> Log.w(TAG, "No se pudo instalar el catálogo: ${outcome.exceptionOrNull()?.javaClass?.simpleName}")
                result is CatalogInstallResult.Invalid -> Log.w(TAG, "Catálogo incluido inválido: ${result.issues.size} problemas; no se importó")
            }
        }
        // Rehace los recordatorios (#41): cubre una base restaurada y un cambio de zona horaria.
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            val synced = runCatching { reminderSync.syncAll() }.getOrDefault(false)
            if (!synced) Log.w("UniFlowReminders", "No se pudieron programar los recordatorios")
        }
    }
}
