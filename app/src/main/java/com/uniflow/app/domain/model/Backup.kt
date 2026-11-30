package com.uniflow.app.domain.model

import java.time.Instant

/*
 * Respaldo local (#51–#53, docs/CATALOG_AND_BACKUP.md §4–§7).
 *
 * Decisiones del usuario (2026-11-25): formato 1 sin cifrar; restaurar **reemplaza todo**, previa
 * copia de los datos actuales para poder volver atrás; se accede desde Ajustes.
 *
 * Las ubicaciones son URIs del Storage Access Framework como texto, para que el dominio no dependa
 * de Android.
 */

/** Estado del respaldo en este teléfono. */
data class BackupStatus(
    val lastBackupAt: Instant? = null,
    /** Hay una copia de los datos anteriores a la última restauración. */
    val canUndoRestore: Boolean = false,
)

sealed interface BackupExportResult {
    data class Success(val createdAt: Instant) : BackupExportResult

    /** No se pudo escribir o validar el archivo. La base activa no se modifica. */
    data object Failed : BackupExportResult
}

/** Por qué un archivo no se puede restaurar. */
enum class BackupProblem {
    /** No es un respaldo de UniFlow. */
    NOT_A_BACKUP,

    /** El archivo está dañado: ZIP inválido, hashes distintos o base inconsistente. */
    CORRUPT,

    /** Supera los límites de tamaño. */
    TOO_LARGE,

    /** Lo creó una versión más nueva de UniFlow: hay que actualizar la app. */
    NEWER_VERSION,

    /** Está cifrado con un método que esta versión no conoce. */
    ENCRYPTED,

    /** La contraseña no abre el respaldo cifrado (#54). Los datos actuales no cambian. */
    WRONG_PASSWORD,

    /** No se pudo leer el archivo elegido. */
    UNREADABLE,
}

/** Contenido de un respaldo, para confirmar antes de reemplazar. */
data class BackupSummary(
    val createdAt: Instant?,
    val appVersion: String?,
    val schemaVersion: Int,
    val programs: Int,
    val periods: Int,
    val attempts: Int,
)

sealed interface BackupInspection {
    /** Validado y preparado: falta la confirmación del usuario. */
    data class Ready(val summary: BackupSummary) : BackupInspection
    data class Invalid(val problem: BackupProblem) : BackupInspection

    /** Está cifrado (#54): hay que volver a inspeccionarlo con la contraseña. */
    data object NeedsPassword : BackupInspection
}

/**
 * Contraseña de un respaldo cifrado (#54). Se usa y se olvida: no se guarda en ningún sitio.
 * Mínimo [MIN_LENGTH] caracteres.
 */
object BackupPassword {
    const val MIN_LENGTH = 8

    fun isValid(password: CharArray): Boolean = password.size >= MIN_LENGTH && password.any { !it.isWhitespace() }
}

/** Resultado de la última restauración, aplicada al arrancar. */
enum class RestoreOutcome {
    RESTORED,

    /** Se volvió a los datos anteriores a una restauración. */
    UNDONE,

    /** Falló: los datos siguen como estaban. */
    FAILED,
}
