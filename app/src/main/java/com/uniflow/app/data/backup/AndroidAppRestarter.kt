package com.uniflow.app.data.backup

import android.content.Context
import android.content.Intent
import com.uniflow.app.domain.common.AppRestarter
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Reinicia el proceso para que la restauración se aplique antes de abrir Room
 * ([PendingRestoreApplier]). Abre de nuevo la actividad principal en una tarea limpia.
 */
internal class AndroidAppRestarter @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppRestarter {
    override fun restart() {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        val component = launch.component ?: return
        context.startActivity(Intent.makeRestartActivityTask(component))
        Runtime.getRuntime().exit(0)
    }
}
