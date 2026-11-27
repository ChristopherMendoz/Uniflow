package com.uniflow.app.data.backup

import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.domain.model.RestoreOutcome
import java.io.File

/**
 * Aplica una restauración confirmada **al arrancar, antes de abrir Room** (docs/CATALOG_AND_BACKUP.md
 * §6, paso 8). Sin conexiones abiertas, sustituir el archivo es seguro.
 *
 * Cada paso es idempotente: si el proceso muere a medias, el siguiente arranque lo retoma. La base
 * actual solo se borra cuando la nueva ya está comprobada, y si algo falla se devuelve a su sitio.
 */
internal class PendingRestoreApplier(private val paths: BackupPaths) {

    /** Devuelve el resultado, o `null` si no había nada pendiente. */
    fun apply(): RestoreOutcome? {
        if (!paths.pendingMarker.exists()) {
            // Preparada pero nunca confirmada (p. ej. se cerró la app): se descarta.
            paths.stagedMarker.delete()
            SqliteFiles.deleteAll(paths.pendingDb)
            return null
        }
        val marker = runCatching { BackupFormat.json.decodeFromString(RestoreMarker.serializer(), paths.pendingMarker.readText()) }
            .getOrDefault(RestoreMarker(RestoreMarker.RESTORE))
        val live = paths.liveDb
        val incoming = paths.incomingDir
        val outcome = try {
            if (paths.pendingDb.exists() && live.exists()) {
                // El archivo principal se mueve primero: si sigue en su sitio, lo que haya en
                // `incoming/` es de un intento anterior ya resuelto, no de este.
                incoming.deleteRecursively()
            }
            incoming.mkdirs()
            if (paths.pendingDb.exists()) {
                // 1. La base actual pasa a `incoming/` (si un arranque anterior ya la movió, se conserva esa).
                SqliteFiles.SUFFIXES.forEach { suffix ->
                    val source = SqliteFiles.companion(live, suffix)
                    val target = File(incoming, AppDatabase.NAME + suffix)
                    if (source.exists()) {
                        if (target.exists()) source.delete() else if (!source.renameTo(target)) error("No se pudo mover la base actual")
                    }
                }
                // 2. La preparada ocupa su lugar.
                SqliteFiles.deleteAuxiliary(paths.pendingDb)
                if (!paths.pendingDb.renameTo(live)) error("No se pudo colocar la base restaurada")
            }
            // 3. Se comprueba la nueva.
            check(live.exists()) { "Falta la base restaurada" }
            val version = SqliteFiles.quickCheck(live)
            check(version in 1..AppDatabase.VERSION) { "Versión no válida" }

            // 4. La anterior queda para poder volver atrás.
            paths.previousDir.deleteRecursively()
            if (!incoming.renameTo(paths.previousDir)) incoming.deleteRecursively()
            if (marker.kind == RestoreMarker.UNDO) RestoreOutcome.UNDONE else RestoreOutcome.RESTORED
        } catch (e: Exception) {
            rollback()
            RestoreOutcome.FAILED
        } finally {
            paths.pendingMarker.delete()
            paths.stagedMarker.delete()
            SqliteFiles.deleteAll(paths.pendingDb)
        }
        writeOutcome(RestoreOutcomeRecord(outcome.name, marker.activeProgramId.takeIf { outcome != RestoreOutcome.FAILED }))
        return outcome
    }

    /**
     * Devuelve a su sitio cada archivo guardado en `incoming/`. Un archivo de la base actual que no
     * llegó a moverse no se toca.
     */
    private fun rollback() {
        val incoming = paths.incomingDir
        val placed = !paths.pendingDb.exists()
        if (placed && !File(incoming, AppDatabase.NAME).exists()) {
            // Se colocó la restaurada y no había base anterior: se quita la que falló.
            SqliteFiles.deleteAll(paths.liveDb)
        }
        SqliteFiles.SUFFIXES.forEach { suffix ->
            val saved = File(incoming, AppDatabase.NAME + suffix)
            if (saved.exists()) {
                val target = SqliteFiles.companion(paths.liveDb, suffix)
                target.delete()
                saved.renameTo(target)
            } else if (placed) {
                // Auxiliar de la restaurada, sin equivalente original.
                SqliteFiles.companion(paths.liveDb, suffix).delete()
            }
        }
        // Solo se borra si todo volvió a su sitio.
        if (incoming.listFiles().isNullOrEmpty()) incoming.deleteRecursively()
    }

    private fun writeOutcome(record: RestoreOutcomeRecord) {
        runCatching {
            paths.restoreDir.mkdirs()
            paths.outcomeFile.writeText(BackupFormat.json.encodeToString(RestoreOutcomeRecord.serializer(), record))
        }
    }
}
