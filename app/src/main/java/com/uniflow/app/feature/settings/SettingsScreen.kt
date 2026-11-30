package com.uniflow.app.feature.settings

import com.uniflow.app.domain.model.BackupPassword

import androidx.compose.foundation.text.KeyboardOptions

import androidx.compose.ui.text.input.KeyboardType

import androidx.compose.ui.text.input.PasswordVisualTransformation

import androidx.compose.ui.semantics.Role

import androidx.compose.foundation.selection.toggleable

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.layout.Row

import androidx.compose.material3.OutlinedTextField

import androidx.compose.material3.Switch

import androidx.compose.runtime.setValue

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.LaunchedEffect

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.BackupProblem
import com.uniflow.app.domain.model.BackupStatus
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

data class SettingsActions(
    val onBack: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onRestore: () -> Unit = {},
    val onUndoRestore: () -> Unit = {},
    val onConfirmRestore: () -> Unit = {},
    val onCancelRestore: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
    val onDismissExportOptions: () -> Unit = {},
    /** `null`: sin cifrar. */
    val onExportOptionsChosen: (CharArray?) -> Unit = {},
    val onRestorePassword: (CharArray) -> Unit = {},
    val onDismissPassword: () -> Unit = {},
)

@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val status by viewModel.status.collectAsStateWithLifecycle()
    val actionsState by viewModel.actions.collectAsStateWithLifecycle()
    // Storage Access Framework: el usuario elige dónde guardar y qué abrir; sin permisos de almacenamiento.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME)) { uri ->
        viewModel.onExportDestination(uri?.toString())
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.onRestoreSource(uri?.toString())
    }
    LaunchedEffect(actionsState.pickExportDestination) {
        if (actionsState.pickExportDestination) {
            viewModel.onExportDestinationRequested()
            exportLauncher.launch("uniflow-respaldo-${LocalDate.now()}.zip")
        }
    }
    SettingsContent(
        status = status,
        actionsState = actionsState,
        remindersSection = { RemindersSection() },
        appearanceSection = { AppearanceSection() },
        actions = SettingsActions(
            onBack = onBack,
            onExport = viewModel::onExport,
            onRestore = { restoreLauncher.launch(arrayOf(BACKUP_MIME, "application/octet-stream", "application/x-zip-compressed")) },
            onUndoRestore = viewModel::onUndoRestore,
            onConfirmRestore = viewModel::onConfirmRestore,
            onCancelRestore = viewModel::onCancelRestore,
            onDismissMessage = viewModel::dismissMessage,
            onDismissExportOptions = viewModel::onDismissExportOptions,
            onExportOptionsChosen = viewModel::onExportOptionsChosen,
            onRestorePassword = viewModel::onRestorePassword,
            onDismissPassword = viewModel::onDismissPassword,
        ),
    )
}

private const val BACKUP_MIME = "application/zip"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    status: BackupStatus?,
    actionsState: SettingsActionsState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    /** Sección de recordatorios (#41); vacía en las pruebas de la pantalla de respaldo. */
    remindersSection: @Composable () -> Unit = {},
    /** Tema de la interfaz (#4); vacía en las pruebas de la pantalla de respaldo. */
    appearanceSection: @Composable () -> Unit = {},
) {
    val spacing = UniFlowTheme.spacing
    val formatter = rememberDateTimeFormatter()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()) {
                Column(Modifier.padding(spacing.md)) { appearanceSection() }
            }
            Spacer(Modifier.height(spacing.md))
            Card(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()) {
                Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    BackupSection(status, actionsState, actions, formatter)
                }
            }
            Spacer(Modifier.height(spacing.md))
            Card(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth()) {
                Column(Modifier.padding(spacing.md)) { remindersSection() }
            }
        }
    }

    actionsState.pendingRestore?.let { pending -> ConfirmRestoreDialog(pending, actions, formatter) }
    if (actionsState.exportOptions) ExportOptionsDialog(actions)
    actionsState.passwordPrompt?.let { prompt -> RestorePasswordDialog(prompt, actions) }
    actionsState.message?.let { message ->
        AlertDialog(
            onDismissRequest = actions.onDismissMessage,
            title = { Text(stringResource(messageTitle(message))) },
            text = { Text(messageText(message, formatter)) },
            confirmButton = { TextButton(onClick = actions.onDismissMessage) { Text(stringResource(R.string.dialog_accept)) } },
        )
    }
}

@Composable
private fun BackupSection(status: BackupStatus?, actionsState: SettingsActionsState, actions: SettingsActions, formatter: DateTimeFormatter) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val enabled = actionsState.busy == null
    Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    Text(stringResource(R.string.backup_intro), style = MaterialTheme.typography.bodyMedium)
    if (status != null) {
        Text(
            status.lastBackupAt?.let { stringResource(R.string.backup_last, formatter.format(it)) } ?: stringResource(R.string.backup_never),
            style = MaterialTheme.typography.bodyMedium,
            color = secondary,
        )
    }
    PrimaryButton(text = stringResource(R.string.backup_export), onClick = actions.onExport, enabled = enabled, modifier = Modifier.fillMaxWidth())
    Text(stringResource(R.string.backup_encryption_note), style = MaterialTheme.typography.bodySmall, color = secondary)

    Text(
        stringResource(R.string.backup_restore_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = UniFlowTheme.spacing.sm).semantics { heading() },
    )
    Text(stringResource(R.string.backup_restore_intro), style = MaterialTheme.typography.bodyMedium)
    SecondaryButton(text = stringResource(R.string.backup_restore), onClick = actions.onRestore, enabled = enabled, modifier = Modifier.fillMaxWidth())
    if (status?.canUndoRestore == true) {
        SecondaryButton(text = stringResource(R.string.backup_undo), onClick = actions.onUndoRestore, enabled = enabled, modifier = Modifier.fillMaxWidth())
    }

    actionsState.busy?.let { busy ->
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
            stringResource(
                when (busy) {
                    SettingsBusy.EXPORTING -> R.string.backup_busy_exporting
                    SettingsBusy.CHECKING -> R.string.backup_busy_checking
                    SettingsBusy.RESTARTING -> R.string.backup_busy_restarting
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** Exportar con o sin contraseña (#54). La contraseña solo vive en esta pantalla y en memoria. */
@Composable
private fun ExportOptionsDialog(actions: SettingsActions) {
    var protect by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val tooShort = password.length < BackupPassword.MIN_LENGTH || password.isBlank()
    val mismatch = repeat.isNotEmpty() && repeat != password
    val canContinue = !protect || (!tooShort && repeat == password)
    AlertDialog(
        onDismissRequest = actions.onDismissExportOptions,
        title = { Text(stringResource(R.string.backup_export_options_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.sm)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = UniFlowTheme.spacing.minTouchTarget)
                        .toggleable(value = protect, role = Role.Switch, onValueChange = { protect = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.backup_protect), Modifier.weight(1f))
                    Switch(checked = protect, onCheckedChange = null)
                }
                if (protect) {
                    PasswordField(password, { password = it }, stringResource(R.string.backup_password), stringResource(R.string.backup_password_hint, BackupPassword.MIN_LENGTH), isError = password.isNotEmpty() && tooShort)
                    PasswordField(repeat, { repeat = it }, stringResource(R.string.backup_password_repeat), if (mismatch) stringResource(R.string.backup_password_mismatch) else null, isError = mismatch)
                    Text(stringResource(R.string.backup_password_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                } else {
                    Text(stringResource(R.string.backup_not_encrypted), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { actions.onExportOptionsChosen(if (protect) password.toCharArray() else null) }, enabled = canContinue) {
                Text(stringResource(R.string.backup_export_continue))
            }
        },
        dismissButton = { TextButton(onClick = actions.onDismissExportOptions) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

/** Contraseña de un respaldo cifrado al restaurarlo (#54). */
@Composable
private fun RestorePasswordDialog(prompt: PasswordPrompt, actions: SettingsActions) {
    var password by remember(prompt) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = actions.onDismissPassword,
        title = { Text(stringResource(R.string.backup_password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.sm)) {
                Text(stringResource(R.string.backup_password_needed))
                PasswordField(
                    password,
                    { password = it },
                    stringResource(R.string.backup_password),
                    if (prompt.wrong) stringResource(R.string.backup_problem_wrong_password) else null,
                    isError = prompt.wrong,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { actions.onRestorePassword(password.toCharArray()) }, enabled = password.isNotEmpty()) {
                Text(stringResource(R.string.backup_password_open))
            }
        },
        dismissButton = { TextButton(onClick = actions.onDismissPassword) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, supporting: String?, isError: Boolean) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = supporting?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ConfirmRestoreDialog(pending: PendingRestore, actions: SettingsActions, formatter: DateTimeFormatter) {
    val summary = pending.summary
    AlertDialog(
        onDismissRequest = actions.onCancelRestore,
        title = { Text(stringResource(if (pending.isUndo) R.string.backup_confirm_undo_title else R.string.backup_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xs)) {
                summary.createdAt?.let { Text(stringResource(R.string.backup_summary_created, formatter.format(it))) }
                summary.appVersion?.let { Text(stringResource(R.string.backup_summary_app, it)) }
                Text(
                    listOf(
                        pluralStringResource(R.plurals.backup_summary_programs, summary.programs, summary.programs),
                        pluralStringResource(R.plurals.backup_summary_periods, summary.periods, summary.periods),
                        pluralStringResource(R.plurals.backup_summary_attempts, summary.attempts, summary.attempts),
                    ).joinToString(" · "),
                )
                Text(stringResource(R.string.backup_confirm_warning), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = actions.onConfirmRestore) {
                Text(stringResource(R.string.backup_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = actions.onCancelRestore) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

private fun messageTitle(message: SettingsMessage): Int = when (message) {
    is SettingsMessage.Exported -> R.string.backup_exported_title
    SettingsMessage.ExportFailed -> R.string.backup_export_failed_title
    is SettingsMessage.Invalid, SettingsMessage.RestoreFailed -> R.string.backup_invalid_title
}

@Composable
private fun messageText(message: SettingsMessage, formatter: DateTimeFormatter): String = when (message) {
    is SettingsMessage.Exported -> stringResource(R.string.backup_exported, formatter.format(message.createdAt))
    SettingsMessage.ExportFailed -> stringResource(R.string.backup_export_failed)
    SettingsMessage.RestoreFailed -> stringResource(R.string.backup_restore_not_started)
    is SettingsMessage.Invalid -> stringResource(
        when (message.problem) {
            BackupProblem.NOT_A_BACKUP -> R.string.backup_problem_not_backup
            BackupProblem.CORRUPT -> R.string.backup_problem_corrupt
            BackupProblem.TOO_LARGE -> R.string.backup_problem_too_large
            BackupProblem.NEWER_VERSION -> R.string.backup_problem_newer
            BackupProblem.ENCRYPTED -> R.string.backup_problem_encrypted
            BackupProblem.WRONG_PASSWORD -> R.string.backup_problem_wrong_password
            BackupProblem.UNREADABLE -> R.string.backup_problem_unreadable
        },
    )
}

/** Fecha y hora en la zona y el idioma del teléfono. */
@Composable
private fun rememberDateTimeFormatter(): DateTimeFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).withZone(ZoneId.systemDefault())
    }
}
