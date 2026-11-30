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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.model.ExtractionWarningCode
import androidx.compose.ui.res.pluralStringResource

@Composable
fun ImportScreen(onBack: () -> Unit, onOpenReview: (programId: String, reviewId: String) -> Unit, viewModel: ImportViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnOpenReview by rememberUpdatedState(onOpenReview)
    LaunchedEffect(state.openReview) {
        state.openReview?.let {
            viewModel.onReviewOpened()
            currentOnOpenReview(it.programId, it.reviewId)
        }
    }
    // Storage Access Framework: el usuario elige el archivo; la app no pide permisos de almacenamiento.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> viewModel.onDocumentPicked(uri?.toString()) }
    ImportContent(state, onBack, onPick = { picker.launch(DocumentValidator.PICKER_MIME_TYPES) }, onRead = viewModel::onRead, onReview = viewModel::onReview)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportContent(
    state: ImportUiState,
    onBack: () -> Unit,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
    onRead: () -> Unit = {},
    onReview: () -> Unit = {},
) {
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
                        state.reading?.let { ReadingResult(it, state.interpretation) }
                        if (state.interpretation?.curriculum?.allSubjects?.isNotEmpty() == true) {
                            PrimaryButton(
                                text = stringResource(if (state.isPreparingReview) R.string.import_review_preparing else R.string.import_review_open),
                                onClick = onReview,
                                enabled = !state.isPreparingReview,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (state.reviewFailed) {
                                Text(stringResource(R.string.import_review_open_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                            }
                        }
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
            // Las imágenes también se leen, con OCR local (#47).
            when {
                state.isReading -> {
                    val reading = stringResource(R.string.import_reading)
                    CircularProgressIndicator(Modifier.semantics { contentDescription = reading })
                }
                state.reading == null -> SecondaryButton(stringResource(R.string.import_read), onRead, Modifier.fillMaxWidth())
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
private fun ReadingResult(result: TextExtraction, interpretation: ExtractionResult?) {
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
                // Poco texto y nada reconocido: el contenido probablemente es una imagen (#47).
                val onlyHeadings = text.hasOnlySparseText && interpretation?.curriculum?.allSubjects?.isEmpty() == true
                when {
                    text.looksScanned -> Text("⚠ ${stringResource(R.string.import_read_scanned)}", style = MaterialTheme.typography.bodyMedium)
                    onlyHeadings -> Text("⚠ ${stringResource(R.string.import_read_only_headings)}", style = MaterialTheme.typography.bodyMedium)
                    text.pagesNeedingOcr.isNotEmpty() -> Text(
                        "⚠ ${stringResource(R.string.import_read_some_without_text, text.pagesNeedingOcr.joinToString(", "))}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (text.ocrPages.isNotEmpty()) {
                    Text(pluralStringResource(R.plurals.import_read_ocr, text.ocrPages.size, text.ocrPages.size), style = MaterialTheme.typography.bodyMedium)
                }
                if (text.lowQualityPages.isNotEmpty()) {
                    Text("⚠ ${stringResource(R.string.import_read_ocr_low_quality, text.lowQualityPages.joinToString(", "))}", style = MaterialTheme.typography.bodyMedium)
                }
                if (text.truncated) Text("⚠ ${stringResource(R.string.import_read_truncated)}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (result is TextExtraction.Success && interpretation != null) InterpretationSummary(interpretation, result.text.hasOnlySparseText)
}

/**
 * Lo que se reconoció como pensum (#49): solo un resumen; la revisión y la confirmación son #50.
 * [sparseText]: el documento solo tiene títulos, así que si no se reconoció nada se explica por la imagen.
 */
@Composable
private fun InterpretationSummary(result: ExtractionResult, sparseText: Boolean) {
    val spacing = UniFlowTheme.spacing
    val curriculum = result.curriculum
    val subjects = curriculum.allSubjects
    Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(stringResource(R.string.import_interpretation_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (subjects.isEmpty()) {
                val nothing = if (sparseText) R.string.import_interpretation_nothing_image else R.string.import_interpretation_nothing
                Text(stringResource(nothing), style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            curriculum.name.value?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
            val requirements = subjects.sumOf { it.requirements.size }
            Text(
                listOf(
                    pluralStringResource(R.plurals.import_interpretation_periods, curriculum.periods.size, curriculum.periods.size),
                    pluralStringResource(R.plurals.import_interpretation_subjects, subjects.size, subjects.size),
                    pluralStringResource(R.plurals.import_interpretation_requirements, requirements, requirements),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            curriculum.periods.take(PREVIEW_PERIODS).forEach { period ->
                Text(
                    stringResource(R.string.import_interpretation_period, period.name.value ?: "—", period.subjects.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (curriculum.periods.size > PREVIEW_PERIODS) {
                Text(stringResource(R.string.import_interpretation_more_periods, curriculum.periods.size - PREVIEW_PERIODS), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (curriculum.unassigned.isNotEmpty()) {
                Text(pluralStringResource(R.plurals.import_interpretation_unassigned, curriculum.unassigned.size, curriculum.unassigned.size), style = MaterialTheme.typography.bodySmall)
            }
            val doubtful = subjects.count { it.name.needsReview || it.code.needsReview || it.requirements.any { r -> r.reference.needsReview } }
            if (doubtful > 0) {
                Text("⚠ ${pluralStringResource(R.plurals.import_interpretation_doubtful, doubtful, doubtful)}", style = MaterialTheme.typography.bodyMedium)
            }
            result.warnings.groupingBy { it.code }.eachCount().forEach { (code, count) ->
                Text("⚠ ${warningText(code, count)}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun warningText(code: ExtractionWarningCode, count: Int): String = when (code) {
    ExtractionWarningCode.SUBJECT_WITHOUT_NAME -> pluralStringResource(R.plurals.import_warning_without_name, count, count)
    ExtractionWarningCode.DUPLICATE_CODE -> pluralStringResource(R.plurals.import_warning_duplicate_code, count, count)
    ExtractionWarningCode.POSSIBLE_DUPLICATE_NAME -> pluralStringResource(R.plurals.import_warning_duplicate_name, count, count)
    ExtractionWarningCode.PERIOD_WITHOUT_SEQUENCE -> pluralStringResource(R.plurals.import_warning_period_sequence, count, count)
    ExtractionWarningCode.UNKNOWN_REQUIREMENT -> pluralStringResource(R.plurals.import_warning_unknown_requirement, count, count)
    ExtractionWarningCode.REQUIREMENT_CYCLE -> pluralStringResource(R.plurals.import_warning_cycle, count, count)
    ExtractionWarningCode.LOW_QUALITY_TEXT -> stringResource(R.string.import_warning_low_quality)
    ExtractionWarningCode.MISALIGNED_TABLE -> stringResource(R.string.import_warning_misaligned)
    ExtractionWarningCode.PARTIAL_EXTRACTION -> stringResource(R.string.import_warning_partial)
    ExtractionWarningCode.UNREADABLE_LINK -> stringResource(R.string.import_warning_unreadable_link)
}

private const val PREVIEW_PERIODS = 8

private fun readErrorMessage(code: ImportErrorCode): Int = when (code) {
    ImportErrorCode.PROTECTED_DOCUMENT -> R.string.import_error_protected
    ImportErrorCode.FILE_NOT_ACCESSIBLE -> R.string.import_error_not_accessible
    ImportErrorCode.OUT_OF_MEMORY -> R.string.import_error_memory
    ImportErrorCode.UNSUPPORTED_FORMAT -> R.string.import_error_unknown_format
    ImportErrorCode.OCR_UNAVAILABLE -> R.string.import_error_ocr
    else -> R.string.import_error_corrupt
}

