package com.uniflow.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.core.content.pm.PackageInfoCompat
import androidx.room.Room
import androidx.room.withTransaction
import com.uniflow.app.core.common.dispatcher.IoDispatcher
import com.uniflow.app.core.database.AppDatabase
import com.uniflow.app.core.database.DatabaseMigrations
import com.uniflow.app.domain.model.BackupExportResult
import com.uniflow.app.domain.model.BackupInspection
import com.uniflow.app.domain.model.BackupProblem
import com.uniflow.app.domain.model.BackupStatus
import com.uniflow.app.domain.model.BackupSummary
import com.uniflow.app.domain.model.RestoreOutcome
import com.uniflow.app.domain.repository.BackupRepository
import com.uniflow.app.domain.repository.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Respaldo y restauración locales (docs/CATALOG_AND_BACKUP.md §4–§6). Nunca registra en logs el
 * contenido de la base ni del archivo.
 */
@Singleton
internal class LocalBackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val preferences: UserPreferencesRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val clock: Clock,
) : BackupRepository {

    private val paths = BackupPaths(context)

    /** Serializa las operaciones: dos exportaciones o restauraciones a la vez se pisarían los archivos. */
    private val mutex = Mutex()
    private val changes = MutableStateFlow(0)

    override fun observeStatus(): Flow<BackupStatus> = changes
        .map {
            BackupStatus(
                lastBackupAt = readState()?.lastBackupAt?.let(::parseInstant),
                canUndoRestore = File(paths.previousDir, AppDatabase.NAME).exists(),
            )
        }
        .flowOn(ioDispatcher)

    override suspend fun export(destinationUri: String, password: CharArray?): BackupExportResult {
        val uri = Uri.parse(destinationUri)
        return exportTo(
            openOutput = { context.contentResolver.openOutputStream(uri, "w") },
            openReadBack = { context.contentResolver.openInputStream(uri) },
            password = password,
        )
    }

    /** [export] con flujos explícitos, para probarlo sin SAF. */
    internal suspend fun exportTo(openOutput: () -> OutputStream?, openReadBack: () -> InputStream?, password: CharArray? = null): BackupExportResult =
        mutex.withLock {
            withContext(ioDispatcher) {
                val work = paths.exportWork.resetDir()
                try {
                    val createdAt = clock.instant()
                    val dbCopy = File(work, AppDatabase.NAME)
                    snapshotLiveDatabase(dbCopy)
                    val schemaVersion = SqliteFiles.consolidate(dbCopy)
                    val prefsFile = File(work, "preferences.json")
                    val activeProgramId = preferences.preferences.first().activeProgramId
                    prefsFile.writeText(BackupFormat.json.encodeToString(BackupPreferences.serializer(), BackupPreferences(activeProgramId)))

                    val files = mapOf(BackupFormat.DATABASE to dbCopy, BackupFormat.PREFERENCES to prefsFile)
                    // Cifrado opcional (#54): sal nueva en cada respaldo; la contraseña no se guarda.
                    val salt = BackupCrypto.newSalt()
                    val key = password?.let { BackupCrypto.deriveKey(it, salt, BackupCrypto.ITERATIONS) }
                    val manifest = BackupManifest(
                        format = BackupFormat.FORMAT,
                        formatVersion = BackupFormat.VERSION,
                        createdAt = createdAt.toString(),
                        app = appInfo(),
                        schemaVersion = schemaVersion,
                        installationId = installationId(),
                        encryption = key?.let { BackupCrypto.encryption(it, salt, BackupCrypto.ITERATIONS) } ?: BackupEncryption(),
                        files = files.map { (path, file) -> BackupFileEntry(path, file.length(), file.sha256()) },
                    )
                    val output = openOutput() ?: return@withContext BackupExportResult.Failed
                    output.use { writeBackupZip(it, manifest, files, key) }

                    // El archivo generado debe poder abrirse y validarse (#52): se relee desde el destino.
                    val check = File(work, "check.zip")
                    val readBack = openReadBack() ?: return@withContext BackupExportResult.Failed
                    readBack.use { copyLimited(it, check, BackupFormat.MAX_ARCHIVE_BYTES) }
                    readBackupZip(check, File(work, "verify").resetDir(), password)

                    writeState(readState()?.copy(lastBackupAt = createdAt.toString()) ?: BackupState(UUID.randomUUID().toString(), createdAt.toString()))
                    changes.value++
                    BackupExportResult.Success(createdAt)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    BackupExportResult.Failed
                } finally {
                    work.deleteRecursively()
                }
            }
        }

    override suspend fun inspect(sourceUri: String, password: CharArray?): BackupInspection =
        inspectFrom(password) { context.contentResolver.openInputStream(Uri.parse(sourceUri)) }

    /** [inspect] con un flujo explícito, para probarlo sin SAF. */
    internal suspend fun inspectFrom(password: CharArray? = null, openInput: () -> InputStream?): BackupInspection = mutex.withLock {
        withContext(ioDispatcher) {
            discardStaged()
            val work = paths.restoreWork.resetDir()
            try {
                val archive = File(work, "input.zip")
                val input = try {
                    openInput()
                } catch (e: IOException) {
                    null
                } catch (e: SecurityException) {
                    null
                } ?: return@withContext BackupInspection.Invalid(BackupProblem.UNREADABLE)
                input.use { copyLimited(it, archive, BackupFormat.MAX_ARCHIVE_BYTES) }

                val extractDir = File(work, "extracted").resetDir()
                val manifest = readBackupZip(archive, extractDir, password)
                if (manifest.schemaVersion > AppDatabase.VERSION) throw BackupFormatException(BackupProblem.NEWER_VERSION, "Esquema más nuevo")
                val prefs = extractedFile(extractDir, BackupFormat.PREFERENCES).takeIf { it.exists() }?.let { file ->
                    runCatching { BackupFormat.json.decodeFromString(BackupPreferences.serializer(), file.readText()) }.getOrNull()
                }
                val summary = stage(extractedFile(extractDir, BackupFormat.DATABASE), expectedVersion = manifest.schemaVersion)
                writeMarker(paths.stagedMarker, RestoreMarker(RestoreMarker.RESTORE, prefs?.activeProgramId))
                BackupInspection.Ready(summary.copy(createdAt = parseInstant(manifest.createdAt), appVersion = manifest.app.versionName))
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupPasswordRequiredException) {
                discardStaged()
                BackupInspection.NeedsPassword
            } catch (e: BackupFormatException) {
                discardStaged()
                BackupInspection.Invalid(e.problem)
            } catch (e: IOException) {
                discardStaged()
                BackupInspection.Invalid(BackupProblem.UNREADABLE)
            } finally {
                work.deleteRecursively()
            }
        }
    }

    override suspend fun inspectUndo(): BackupInspection = mutex.withLock {
        withContext(ioDispatcher) {
            discardStaged()
            val previous = File(paths.previousDir, AppDatabase.NAME)
            if (!previous.exists()) return@withContext BackupInspection.Invalid(BackupProblem.NOT_A_BACKUP)
            val work = paths.restoreWork.resetDir()
            try {
                // Se copia: la copia anterior se conserva hasta que la vuelta atrás salga bien.
                val raw = File(work, AppDatabase.NAME)
                SqliteFiles.SUFFIXES.forEach { suffix ->
                    val source = SqliteFiles.companion(previous, suffix)
                    if (source.exists() && suffix != "-shm") source.copyTo(SqliteFiles.companion(raw, suffix), overwrite = true)
                }
                val summary = stage(raw, expectedVersion = null)
                writeMarker(paths.stagedMarker, RestoreMarker(RestoreMarker.UNDO))
                BackupInspection.Ready(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupFormatException) {
                discardStaged()
                BackupInspection.Invalid(e.problem)
            } catch (e: IOException) {
                discardStaged()
                BackupInspection.Invalid(BackupProblem.UNREADABLE)
            } finally {
                work.deleteRecursively()
            }
        }
    }

    override suspend fun confirmRestore(): Boolean = mutex.withLock {
        withContext(ioDispatcher) {
            if (!paths.stagedMarker.exists() || !paths.pendingDb.exists()) return@withContext false
            // Renombrar es atómico: o queda confirmada del todo o no lo está.
            paths.pendingMarker.delete()
            paths.stagedMarker.renameTo(paths.pendingMarker)
        }
    }

    override suspend fun cancelRestore() = mutex.withLock { withContext(ioDispatcher) { discardStaged() } }

    override suspend fun consumeOutcome(): RestoreOutcome? = mutex.withLock {
        withContext(ioDispatcher) {
            val file = paths.outcomeFile
            if (!file.exists()) return@withContext null
            val record = runCatching { BackupFormat.json.decodeFromString(RestoreOutcomeRecord.serializer(), file.readText()) }.getOrNull()
            file.delete()
            val outcome = record?.let { r -> RestoreOutcome.entries.firstOrNull { it.name == r.outcome } } ?: return@withContext null
            if (outcome != RestoreOutcome.FAILED) {
                // El programa activo del respaldo; el caso de uso del programa activo lo valida.
                record.activeProgramId?.let { runCatching { preferences.setActiveProgramId(it) } }
                runCatching { preferences.setOnboardingCompleted(true) }
            }
            changes.value++
            outcome
        }
    }

    /**
     * Copia consistente de la base activa (§5): con el bloqueo de escritura tomado nadie escribe
     * ni hace checkpoint, así que el archivo principal y el WAL forman un estado consistente.
     */
    private suspend fun snapshotLiveDatabase(target: File) {
        // Sin garantías: solo reduce el WAL. Puede no completarse si hay lectores.
        runCatching { database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() } }
        database.withTransaction {
            val live = paths.liveDb
            live.copyTo(target, overwrite = true)
            val wal = SqliteFiles.companion(live, "-wal")
            if (wal.exists() && wal.length() > 0) wal.copyTo(SqliteFiles.companion(target, "-wal"), overwrite = true)
        }
    }

    /**
     * Prepara [raw] como base pendiente: integridad, versión, migraciones con Room y claves foráneas.
     * Lanza [BackupFormatException] si no sirve; nunca toca la base activa.
     */
    private fun stage(raw: File, expectedVersion: Int?): BackupSummary {
        val version = SqliteFiles.consolidate(raw)
        if (expectedVersion != null && version != expectedVersion) throw BackupFormatException(BackupProblem.CORRUPT, "Versión distinta del manifiesto")
        if (version > AppDatabase.VERSION) throw BackupFormatException(BackupProblem.NEWER_VERSION, "Esquema más nuevo")
        if (version < 1) throw BackupFormatException(BackupProblem.NOT_A_BACKUP, "Sin versión")

        val pending = paths.pendingDb
        SqliteFiles.deleteAll(pending)
        pending.parentFile?.mkdirs()
        raw.copyTo(pending, overwrite = true)

        val room = Room.databaseBuilder(context, AppDatabase::class.java, BackupPaths.PENDING_NAME)
            .addMigrations(*DatabaseMigrations.ALL)
            .build()
        val summary = try {
            // Abrirla aplica las migraciones y valida el esquema: un respaldo antiguo se actualiza aquí.
            val db = room.openHelper.writableDatabase
            db.query("PRAGMA foreign_key_check").use { if (it.moveToFirst()) throw BackupFormatException(BackupProblem.CORRUPT, "Claves foráneas") }
            fun count(table: String) = db.query("SELECT COUNT(*) FROM $table").use { if (it.moveToFirst()) it.getInt(0) else 0 }
            BackupSummary(
                createdAt = null,
                appVersion = null,
                schemaVersion = version,
                programs = count("student_program"),
                periods = count("academic_period"),
                attempts = count("course_attempt"),
            )
        } catch (e: BackupFormatException) {
            SqliteFiles.deleteAll(pending)
            throw e
        } catch (e: Exception) {
            // Migración imposible o esquema que no coincide.
            SqliteFiles.deleteAll(pending)
            throw BackupFormatException(BackupProblem.CORRUPT, "No se pudo migrar")
        } finally {
            room.close()
        }
        // Un solo archivo, sin WAL, para renombrarlo al arrancar.
        SqliteFiles.consolidate(pending)
        return summary
    }

    private fun discardStaged() {
        paths.stagedMarker.delete()
        // Lo confirmado no se toca: se aplica al arrancar.
        if (!paths.pendingMarker.exists()) SqliteFiles.deleteAll(paths.pendingDb)
    }

    private fun writeMarker(file: File, marker: RestoreMarker) {
        file.parentFile?.mkdirs()
        file.writeText(BackupFormat.json.encodeToString(RestoreMarker.serializer(), marker))
    }

    private fun readState(): BackupState? = paths.stateFile.takeIf { it.exists() }?.let { file ->
        runCatching { BackupFormat.json.decodeFromString(BackupState.serializer(), file.readText()) }.getOrNull()
    }

    private fun writeState(state: BackupState) {
        paths.stateFile.parentFile?.mkdirs()
        val temp = File(paths.stateFile.path + ".tmp")
        temp.writeText(BackupFormat.json.encodeToString(BackupState.serializer(), state))
        if (!temp.renameTo(paths.stateFile)) {
            paths.stateFile.delete()
            temp.renameTo(paths.stateFile)
        }
    }

    /** Identificador aleatorio de esta instalación (§4.1); se crea la primera vez. */
    private fun installationId(): String = readState()?.installationId
        ?: UUID.randomUUID().toString().also { writeState(BackupState(it)) }

    private fun appInfo(): BackupAppInfo = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        BackupAppInfo(info.versionName, PackageInfoCompat.getLongVersionCode(info))
    }.getOrDefault(BackupAppInfo())

    private fun parseInstant(value: String): Instant? = try {
        Instant.parse(value)
    } catch (e: DateTimeParseException) {
        null
    }
}
