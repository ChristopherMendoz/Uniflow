package com.uniflow.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.BackupExportResult
import com.uniflow.app.domain.model.BackupInspection
import com.uniflow.app.domain.model.BackupPassword
import com.uniflow.app.domain.model.BackupProblem
import com.uniflow.app.domain.model.BackupStatus
import com.uniflow.app.domain.model.BackupSummary
import com.uniflow.app.domain.usecase.backup.CancelRestoreUseCase
import com.uniflow.app.domain.usecase.backup.ConfirmRestoreUseCase
import com.uniflow.app.domain.usecase.backup.ExportBackupUseCase
import com.uniflow.app.domain.usecase.backup.InspectBackupUseCase
import com.uniflow.app.domain.usecase.backup.ObserveBackupStatusUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

enum class SettingsBusy { EXPORTING, CHECKING, RESTARTING }

/** Respaldo validado que espera confirmación. [isUndo]: vuelta a los datos anteriores. */
data class PendingRestore(val summary: BackupSummary, val isUndo: Boolean)

sealed interface SettingsMessage {
    data class Exported(val createdAt: Instant) : SettingsMessage
    data object ExportFailed : SettingsMessage
    data class Invalid(val problem: BackupProblem) : SettingsMessage
    data object RestoreFailed : SettingsMessage
}

/** Respaldo cifrado elegido para restaurar: se pide la contraseña. [wrong]: la última no sirvió. */
data class PasswordPrompt(val sourceUri: String, val wrong: Boolean = false)

data class SettingsActionsState(
    val busy: SettingsBusy? = null,
    val pendingRestore: PendingRestore? = null,
    val message: SettingsMessage? = null,
    /** Opciones de exportación abiertas (proteger con contraseña o no). */
    val exportOptions: Boolean = false,
    /** Elegidas las opciones: la pantalla debe abrir el selector de destino. */
    val pickExportDestination: Boolean = false,
    val passwordPrompt: PasswordPrompt? = null,
)

/** Ajustes: respaldo local (#52) y restauración segura (#53). */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    observeStatus: ObserveBackupStatusUseCase,
    private val exportBackup: ExportBackupUseCase,
    private val inspectBackup: InspectBackupUseCase,
    private val confirmRestore: ConfirmRestoreUseCase,
    private val cancelRestore: CancelRestoreUseCase,
) : ViewModel() {

    /** `null` mientras carga. Si no se puede leer, se muestra como «sin respaldos». */
    val status: StateFlow<BackupStatus?> = observeStatus()
        .catch { emit(BackupStatus()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _actions = MutableStateFlow(SettingsActionsState())
    val actions: StateFlow<SettingsActionsState> = _actions.asStateFlow()

    /**
     * Contraseña del respaldo que se va a exportar (#54), solo en memoria hasta exportar. No se
     * guarda en el estado: si Android cierra la app entre medias, se pide de nuevo.
     */
    private var exportPassword: CharArray? = null

    fun onExport() = _actions.update { it.copy(exportOptions = true) }

    fun onDismissExportOptions() = _actions.update { it.copy(exportOptions = false) }

    /** [password]: `null` para exportar sin cifrar; si no es válida, no se continúa. */
    fun onExportOptionsChosen(password: CharArray?) {
        if (password != null && !BackupPassword.isValid(password)) return
        clearExportPassword()
        exportPassword = password
        _actions.update { it.copy(exportOptions = false, pickExportDestination = true) }
    }

    fun onExportDestinationRequested() = _actions.update { it.copy(pickExportDestination = false) }

    /** [uri]: destino elegido con SAF; `null` si el usuario canceló. */
    fun onExportDestination(uri: String?) {
        if (uri == null) {
            clearExportPassword()
            return
        }
        val password = exportPassword
        exportPassword = null
        perform(SettingsBusy.EXPORTING, SettingsMessage.ExportFailed) {
            val result = try {
                exportBackup(uri, password)
            } finally {
                password?.fill(' ')
            }
            val message = when (result) {
                is BackupExportResult.Success -> SettingsMessage.Exported(result.createdAt)
                BackupExportResult.Failed -> SettingsMessage.ExportFailed
            }
            _actions.update { it.copy(message = message) }
        }
    }

    /** [uri]: respaldo elegido con SAF; `null` si el usuario canceló. */
    fun onRestoreSource(uri: String?) {
        if (uri == null) return
        perform(SettingsBusy.CHECKING, SettingsMessage.Invalid(BackupProblem.UNREADABLE)) { show(inspectBackup(uri), isUndo = false, sourceUri = uri) }
    }

    /** Contraseña del respaldo cifrado elegido (#54). Se borra de la memoria al terminar. */
    fun onRestorePassword(password: CharArray) {
        val prompt = _actions.value.passwordPrompt ?: return
        _actions.update { it.copy(passwordPrompt = null) }
        perform(SettingsBusy.CHECKING, SettingsMessage.Invalid(BackupProblem.UNREADABLE)) {
            val inspection = try {
                inspectBackup(prompt.sourceUri, password)
            } finally {
                password.fill(' ')
            }
            show(inspection, isUndo = false, sourceUri = prompt.sourceUri)
        }
    }

    fun onDismissPassword() = _actions.update { it.copy(passwordPrompt = null) }

    fun onUndoRestore() = perform(SettingsBusy.CHECKING, SettingsMessage.Invalid(BackupProblem.UNREADABLE)) {
        show(inspectBackup.undo(), isUndo = true)
    }

    fun onConfirmRestore() {
        if (_actions.value.pendingRestore == null) return
        _actions.update { it.copy(pendingRestore = null) }
        perform(SettingsBusy.RESTARTING, SettingsMessage.RestoreFailed) {
            // Si se confirma, la app se reinicia y no se vuelve de aquí.
            if (!confirmRestore()) _actions.update { it.copy(message = SettingsMessage.RestoreFailed) }
        }
    }

    fun onCancelRestore() {
        _actions.update { it.copy(pendingRestore = null) }
        viewModelScope.launch { runCatching { cancelRestore() } }
    }

    fun dismissMessage() = _actions.update { it.copy(message = null) }

    private fun show(inspection: BackupInspection, isUndo: Boolean, sourceUri: String? = null) = _actions.update {
        when {
            inspection is BackupInspection.Ready -> it.copy(pendingRestore = PendingRestore(inspection.summary, isUndo))
            // Cifrado: se pide la contraseña; si la anterior no sirvió, se vuelve a pedir avisando.
            inspection is BackupInspection.NeedsPassword && sourceUri != null -> it.copy(passwordPrompt = PasswordPrompt(sourceUri))
            inspection is BackupInspection.Invalid && inspection.problem == BackupProblem.WRONG_PASSWORD && sourceUri != null ->
                it.copy(passwordPrompt = PasswordPrompt(sourceUri, wrong = true))
            inspection is BackupInspection.Invalid -> it.copy(message = SettingsMessage.Invalid(inspection.problem))
            else -> it.copy(message = SettingsMessage.Invalid(BackupProblem.UNREADABLE))
        }
    }

    private fun clearExportPassword() {
        exportPassword?.fill(' ')
        exportPassword = null
    }

    override fun onCleared() {
        clearExportPassword()
    }

    private fun perform(busy: SettingsBusy, failure: SettingsMessage, block: suspend () -> Unit) {
        if (_actions.value.busy != null) return
        _actions.update { it.copy(busy = busy, message = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _actions.update { it.copy(message = failure) }
            } finally {
                _actions.update { it.copy(busy = null) }
            }
        }
    }
}
