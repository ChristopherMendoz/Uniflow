package com.uniflow.app.domain.repository

import com.uniflow.app.domain.model.BackupExportResult
import com.uniflow.app.domain.model.BackupInspection
import com.uniflow.app.domain.model.BackupStatus
import com.uniflow.app.domain.model.RestoreOutcome
import kotlinx.coroutines.flow.Flow

/** Respaldo local (#51–#53, docs/CATALOG_AND_BACKUP.md §4–§7). Las ubicaciones son URIs SAF como texto. */
interface BackupRepository {
    fun observeStatus(): Flow<BackupStatus>

    /** Exporta un respaldo a [destinationUri] y lo vuelve a leer para validarlo. */
    suspend fun export(destinationUri: String): BackupExportResult

    /** Valida un respaldo y lo prepara para restaurar, sin tocar los datos actuales. */
    suspend fun inspect(sourceUri: String): BackupInspection

    /** Prepara la vuelta a los datos anteriores a la última restauración. */
    suspend fun inspectUndo(): BackupInspection

    /** Marca lo preparado para aplicarse en el próximo arranque. `false` si no hay nada preparado. */
    suspend fun confirmRestore(): Boolean

    /** Descarta lo preparado. */
    suspend fun cancelRestore()

    /** Resultado de la última restauración, una sola vez. */
    suspend fun consumeOutcome(): RestoreOutcome?
}
