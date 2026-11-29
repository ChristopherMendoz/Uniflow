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
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.usecase.importing.DocumentCheck
import com.uniflow.app.domain.usecase.importing.DocumentKind
import com.uniflow.app.domain.usecase.importing.DocumentValidator
import com.uniflow.app.domain.usecase.importing.RejectReason

@Composable
fun ImportScreen(onBack: () -> Unit, viewModel: ImportViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Storage Access Framework: el usuario elige el archivo; la app no pide permisos de almacenamiento.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> viewModel.onDocumentPicked(uri?.toString()) }
    ImportContent(state, onBack, onPick = { picker.launch(DocumentValidator.PICKER_MIME_TYPES) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportContent(state: ImportUiState, onBack: () -> Unit, onPick: () -> Unit, modifier: Modifier = Modifier) {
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
                    enabled = !state.isChecking,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.isChecking) {
                    val checking = stringResource(R.string.import_checking)
                    CircularProgressIndicator(Modifier.semantics { contentDescription = checking })
                }
                when (val check = state.check) {
                    null -> Unit
                    is DocumentCheck.Valid -> ValidCard(check)
                    is DocumentCheck.Rejected -> RejectedCard(check)
                }
            }
        }
    }
}

@Composable
private fun ValidCard(check: DocumentCheck.Valid) {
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
            // La lectura del contenido llega con los adaptadores (#46–#48); no se finge que ya existe.
            Text(stringResource(R.string.import_next_step_pending), style = MaterialTheme.typography.bodySmall)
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
