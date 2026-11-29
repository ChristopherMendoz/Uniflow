package com.uniflow.app.feature.importing

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.component.SecondaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.usecase.importing.DocumentCheck
import com.uniflow.app.domain.usecase.importing.DocumentKind
import com.uniflow.app.domain.usecase.importing.DocumentValidator
import com.uniflow.app.domain.usecase.importing.RejectReason
import com.uniflow.app.domain.usecase.importing.TextExtraction
import com.uniflow.app.domain.model.ImportErrorCode
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.text.selection.SelectionContainer

@Composable
fun ImportScreen(onBack: () -> Unit, viewModel: ImportViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Storage Access Framework: el usuario elige el archivo; la app no pide permisos de almacenamiento.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> viewModel.onDocumentPicked(uri?.toString()) }
    ImportContent(state, onBack, onPick = { picker.launch(DocumentValidator.PICKER_MIME_TYPES) }, onRead = viewModel::onRead)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportContent(state: ImportUiState, onBack: () -> Unit, onPick: () -> Unit, modifier: Modifier = Modifier, onRead: () -> Unit = {}) {
    val spacing = UniFlowTheme.spacing
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.import_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text(stringResource(R.string.import_intro), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.import_formats), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.import_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PrimaryButton(
                    text = stringResource(if (state.check == null) R.string.import_pick else R.string.import_pick_other),
                    onClick = onPick,
                    enabled = !state.isChecking && !state.isReading,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.isChecking) {
                    val checking = stringResource(R.string.import_checking)
                    CircularProgressIndicator(Modifier.semantics { contentDescription = checking })
                }
                when (val check = state.check) {
                    null -> Unit
                    is DocumentCheck.Valid -> {
                        ValidCard(check, state, onRead)
                        state.reading?.let { ReadingResult(it) }
                    }
                    is DocumentCheck.Rejected -> RejectedCard(check)
                }
            }
        }
    }
}

@Composable
private fun ValidCard(check: DocumentCheck.Valid, state: ImportUiState, onRead: () -> Unit) {
    val spacing = UniFlowTheme.spacing
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(stringResource(R.string.import_valid_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(check.displayName, style = MaterialTheme.typography.bodyLarge)
            val kind = stringResource(
                when (check.kind) {
                    DocumentKind.PDF -> R.string.import_kind_pdf
                    DocumentKind.DOCX -> R.string.import_kind_docx
                    DocumentKind.IMAGE -> R.string.import_kind_image
                },
            )
            Text(
                check.sizeBytes?.let { stringResource(R.string.import_kind_size, kind, Formatter.formatShortFileSize(context, it)) } ?: kind,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (check.kind == DocumentKind.PDF) {
                when {
                    state.isReading -> {
                        val reading = stringResource(R.string.import_reading)
                        CircularProgressIndicator(Modifier.semantics { contentDescription = reading })
                    }
                    state.reading == null -> SecondaryButton(stringResource(R.string.import_read), onRead, Modifier.fillMaxWidth())
                }
            } else {
                // Word (#48) e imágenes (#47) llegan con sus adaptadores; no se finge que ya existen.
                Text(stringResource(R.string.import_kind_pending), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RejectedCard(check: DocumentCheck.Rejected) {
    val spacing = UniFlowTheme.spacing
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(
                stringResource(R.string.import_rejected_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.semantics { heading() },
            )
            val message = when (check.reason) {
                RejectReason.NOT_ACCESSIBLE -> stringResource(R.string.import_error_not_accessible)
                RejectReason.EMPTY -> stringResource(R.string.import_error_empty)
                RejectReason.TOO_LARGE -> stringResource(R.string.import_error_too_large, Formatter.formatShortFileSize(context, check.maxBytes ?: 0))
                RejectReason.LEGACY_WORD -> stringResource(R.string.import_error_legacy_word)
                RejectReason.UNKNOWN_FORMAT -> stringResource(R.string.import_error_unknown_format)
                RejectReason.CONTENT_MISMATCH -> stringResource(R.string.import_error_mismatch)
            }
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

/** Lo que se leyó del PDF (#46): páginas con texto, las que necesitan OCR y un extracto. */
@Composable
private fun ReadingResult(result: TextExtraction) {
    val spacing = UniFlowTheme.spacing
    when (result) {
        is TextExtraction.Failure -> Card(
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        ) {
            Text(
                stringResource(readErrorMessage(result.code)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(spacing.md),
            )
        }
        is TextExtraction.Success -> Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
            val text = result.text
            Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(stringResource(R.string.import_read_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                val useful = text.pages.count { it.useful }
                Text(pluralStringResource(R.plurals.import_read_pages, text.pageCount, text.pageCount, useful), style = MaterialTheme.typography.bodyMedium)
                when {
                    text.looksScanned -> Text("⚠ ${stringResource(R.string.import_read_scanned)}", style = MaterialTheme.typography.bodyMedium)
                    text.pagesNeedingOcr.isNotEmpty() -> Text(
                        "⚠ ${stringResource(R.string.import_read_some_without_text, text.pagesNeedingOcr.joinToString(", "))}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (text.truncated) Text("⚠ ${stringResource(R.string.import_read_truncated)}", style = MaterialTheme.typography.bodyMedium)
                text.pages.firstOrNull { it.useful }?.let { first ->
                    Text(stringResource(R.string.import_read_preview, first.number), style = MaterialTheme.typography.labelLarge)
                    SelectionContainer {
                        Text(first.text.lines().take(PREVIEW_LINES).joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(stringResource(R.string.import_next_step_pending), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private const val PREVIEW_LINES = 12

private fun readErrorMessage(code: ImportErrorCode): Int = when (code) {
    ImportErrorCode.PROTECTED_DOCUMENT -> R.string.import_error_protected
    ImportErrorCode.FILE_NOT_ACCESSIBLE -> R.string.import_error_not_accessible
    ImportErrorCode.OUT_OF_MEMORY -> R.string.import_error_memory
    ImportErrorCode.UNSUPPORTED_FORMAT -> R.string.import_error_unknown_format
    else -> R.string.import_error_corrupt
}

