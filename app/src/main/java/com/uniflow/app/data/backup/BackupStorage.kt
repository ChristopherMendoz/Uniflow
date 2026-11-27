package com.uniflow.app.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.domain.model.BackupProblem
import kotlinx.serialization.Serializable
import java.io.File

/** Ubicaciones privadas del respaldo y la restauración (docs/CATALOG_AND_BACKUP.md §6). */
internal class BackupPaths(context: Context) {
    val liveDb: File = context.getDatabasePath(AppDatabase.NAME)

    /** Base preparada y ya migrada; en el mismo directorio que la activa para renombrarla de forma atómica. */
    val pendingDb: File = context.getDatabasePath(PENDING_NAME)

    val restoreDir = File(context.filesDir, "restore")

    /** Preparada, sin confirmar. */
    val stagedMarker = File(restoreDir, "staged.json")

    /** Confirmada: se aplica en el próximo arranque. */
    val pendingMarker = File(restoreDir, "pending.json")
    val outcomeFile = File(restoreDir, "outcome.json")

    /** Base actual mientras se aplica la restauración. */
    val incomingDir = File(restoreDir, "incoming")

    /** Base anterior a la última restauración: permite volver atrás. */
    val previousDir = File(restoreDir, "previous")

    val stateFile = File(File(context.filesDir, "backup"), "state.json")
    val exportWork = File(context.cacheDir, "backup-export")
    val restoreWork = File(context.cacheDir, "backup-restore")

    companion object {
        const val PENDING_NAME = "uniflow_pending.db"
    }
}

/** Qué se va a aplicar y qué preferencias acompañan a la base. */
@Serializable
internal data class RestoreMarker(val kind: String, val activeProgramId: String? = null) {
    companion object {
        const val RESTORE = "restore"
        const val UNDO = "undo"
    }
}

@Serializable
internal data class RestoreOutcomeRecord(val outcome: String, val activeProgramId: String? = null)

@Serializable
internal data class BackupState(val installationId: String, val lastBackupAt: String? = null)

/** Operaciones sobre archivos SQLite que no están abiertos por Room. */
internal object SqliteFiles {

    /** Sufijos de los archivos auxiliares de SQLite. */
    val SUFFIXES = listOf("", "-wal", "-shm", "-journal")

    fun companion(db: File, suffix: String) = File(db.path + suffix)

    fun deleteAll(db: File) = SUFFIXES.forEach { companion(db, it).delete() }

    fun deleteAuxiliary(db: File) = SUFFIXES.drop(1).forEach { companion(db, it).delete() }

    /**
     * Integra el WAL en el archivo principal (`journal_mode=DELETE`), comprueba la integridad y que
     * sea una base de Room, y devuelve su `user_version`. No borra el archivo si está dañado.
     */
    fun consolidate(db: File): Int = open(db, readOnly = false) { database ->
        database.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
        val check = database.rawQuery("PRAGMA integrity_check", null).use { if (it.moveToFirst()) it.getString(0) else null }
        if (check != "ok") throw BackupFormatException(BackupProblem.CORRUPT, "integrity_check")
        val isRoom = database.rawQuery("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'room_master_table'", null).use { it.moveToFirst() }
        if (!isRoom) throw BackupFormatException(BackupProblem.NOT_A_BACKUP, "Sin tabla de Room")
        database.version
    }.also { deleteAuxiliary(db) }

    /** Comprobación rápida al arrancar: `quick_check` y versión de esquema. */
    fun quickCheck(db: File): Int = open(db, readOnly = true) { database ->
        val check = database.rawQuery("PRAGMA quick_check", null).use { if (it.moveToFirst()) it.getString(0) else null }
        if (check != "ok") throw BackupFormatException(BackupProblem.CORRUPT, "quick_check")
        database.version
    }

    private fun <T> open(db: File, readOnly: Boolean, block: (SQLiteDatabase) -> T): T {
        val flags = if (readOnly) SQLiteDatabase.OPEN_READONLY else SQLiteDatabase.OPEN_READWRITE
        val database = try {
            // Sin manejador por defecto: borraría el archivo si lo considera dañado.
            SQLiteDatabase.openDatabase(db.path, null, flags) { }
        } catch (e: SQLiteException) {
            throw BackupFormatException(BackupProblem.CORRUPT, "No se pudo abrir")
        }
        return try {
            block(database)
        } catch (e: SQLiteException) {
            throw BackupFormatException(BackupProblem.CORRUPT, "Error de SQLite")
        } finally {
            database.close()
        }
    }
}

/** Borra el directorio y lo vuelve a crear vacío. */
internal fun File.resetDir(): File {
    deleteRecursively()
    mkdirs()
    return this
}
