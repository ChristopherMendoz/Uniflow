package com.uniflow.app.domain.usecase.backup

import com.uniflow.app.domain.common.AppRestarter
import com.uniflow.app.domain.model.BackupExportResult
import com.uniflow.app.domain.model.BackupInspection
import com.uniflow.app.domain.model.BackupStatus
import com.uniflow.app.domain.model.RestoreOutcome
import com.uniflow.app.domain.repository.BackupRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveBackupStatusUseCase @Inject constructor(private val repository: BackupRepository) {
    operator fun invoke(): Flow<BackupStatus> = repository.observeStatus()
}

class ExportBackupUseCase @Inject constructor(private val repository: BackupRepository) {
    suspend operator fun invoke(destinationUri: String, password: CharArray? = null): BackupExportResult = repository.export(destinationUri, password)
}

/** Valida un respaldo elegido por el usuario, o la copia anterior a la última restauración. */
class InspectBackupUseCase @Inject constructor(private val repository: BackupRepository) {
    suspend operator fun invoke(sourceUri: String, password: CharArray? = null): BackupInspection = repository.inspect(sourceUri, password)
    suspend fun undo(): BackupInspection = repository.inspectUndo()
}

/**
 * Confirma la restauración preparada y reinicia la app: se aplica al arrancar, antes de abrir la
 * base. Devuelve `false` si no había nada preparado.
 */
class ConfirmRestoreUseCase @Inject constructor(
    private val repository: BackupRepository,
    private val restarter: AppRestarter,
) {
    suspend operator fun invoke(): Boolean {
        if (!repository.confirmRestore()) return false
        restarter.restart()
        return true
    }
}

class CancelRestoreUseCase @Inject constructor(private val repository: BackupRepository) {
    suspend operator fun invoke() = repository.cancelRestore()
}

class ConsumeRestoreOutcomeUseCase @Inject constructor(private val repository: BackupRepository) {
    suspend operator fun invoke(): RestoreOutcome? = repository.consumeOutcome()
}
