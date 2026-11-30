package com.uniflow.app.feature.importing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.usecase.importing.CheckImportDocumentUseCase
import com.uniflow.app.domain.usecase.importing.DocumentCheck
import com.uniflow.app.domain.model.ExtractionResult
import com.uniflow.app.domain.usecase.importing.InterpretCurriculumUseCase
import com.uniflow.app.domain.usecase.importing.ReadDocumentTextUseCase
import com.uniflow.app.core.common.dispatcher.DefaultDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import com.uniflow.app.domain.usecase.importing.RejectReason
import com.uniflow.app.domain.usecase.importing.TextExtraction
import com.uniflow.app.domain.model.ActiveProgramState
import com.uniflow.app.domain.usecase.importing.DocumentInput
import com.uniflow.app.domain.usecase.importing.ImportResult
import com.uniflow.app.domain.usecase.importing.StartImportReviewUseCase
import com.uniflow.app.domain.usecase.program.ObserveActiveProgramUseCase
import kotlinx.coroutines.flow.first
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ImportUiState(
    val isChecking: Boolean = false,
    /** Resultado del último archivo elegido; `null` si aún no se eligió ninguno. */
    val check: DocumentCheck? = null,
    val isReading: Boolean = false,
    /** Texto leído del documento válido (#46); `null` si aún no se leyó. */
    val reading: TextExtraction? = null,
    /** Pensum interpretado a partir del texto (#49); borrador para revisar en #50. */
    val interpretation: ExtractionResult? = null,
    /** Guardando el borrador para abrir la revisión (#50). */
    val isPreparingReview: Boolean = false,
    val reviewFailed: Boolean = false,
    /** Borrador guardado: la pantalla navega a su revisión y lo consume con [ImportViewModel.onReviewOpened]. */
    val openReview: ReviewTarget? = null,
)

/** Revisión que abrir: programa y borrador guardado. */
data class ReviewTarget(val programId: String, val reviewId: String)

/** Elegir y validar el documento (#45), leer su texto (#46), interpretarlo (#49) y abrir su revisión (#50). */
@HiltViewModel
class ImportViewModel @Inject constructor(
    private val checkDocument: CheckImportDocumentUseCase,
    private val readText: ReadDocumentTextUseCase,
    private val interpret: InterpretCurriculumUseCase,
    private val observeActiveProgram: ObserveActiveProgramUseCase,
    private val startReview: StartImportReviewUseCase,
    @param:DefaultDispatcher private val computation: CoroutineDispatcher,
) : ViewModel() {

    /** URI del documento válido; se usa mientras la pantalla siga abierta (permiso temporal de SAF). */
    private var pickedUri: String? = null

    private val _uiState = MutableStateFlow(ImportUiState())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    /** [uri]: archivo elegido con SAF; `null` si el usuario canceló (no cambia nada). */
    fun onDocumentPicked(uri: String?) {
        if (uri == null || _uiState.value.isChecking || _uiState.value.isReading) return
        _uiState.update { it.copy(isChecking = true, reading = null, interpretation = null) }
        viewModelScope.launch {
            val result = try {
                checkDocument(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DocumentCheck.Rejected(ImportErrorCode.FILE_NOT_ACCESSIBLE, RejectReason.NOT_ACCESSIBLE)
            }
            pickedUri = uri.takeIf { result is DocumentCheck.Valid }
            _uiState.update { it.copy(isChecking = false, check = result) }
        }
    }

    /** Lee el texto del documento válido, página por página, en el dispositivo. */
    fun onRead() {
        val check = _uiState.value.check as? DocumentCheck.Valid ?: return
        val uri = pickedUri ?: return
        if (_uiState.value.isReading) return
        _uiState.update { it.copy(isReading = true, reading = null, interpretation = null) }
        viewModelScope.launch {
            val result = try {
                readText(check.kind, uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TextExtraction.Failure(ImportErrorCode.CORRUPT_DOCUMENT)
            }
            // La interpretación es pura y rápida, pero se hace fuera del hilo principal.
            val interpretation = (result as? TextExtraction.Success)?.let { success ->
                try {
                    withContext(computation) { interpret(check.displayName, success.text) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
            _uiState.update { it.copy(isReading = false, reading = result, interpretation = interpretation) }
        }
    }

    /**
     * Guarda el pensum interpretado como borrador del programa actual y abre su revisión. Nada
     * llega al pensum hasta confirmarlo allí.
     */
    fun onReview() {
        val state = _uiState.value
        val check = state.check as? DocumentCheck.Valid ?: return
        val draft = state.interpretation?.takeIf { it.curriculum.allSubjects.isNotEmpty() } ?: return
        if (state.isPreparingReview) return
        _uiState.update { it.copy(isPreparingReview = true, reviewFailed = false) }
        viewModelScope.launch {
            val target = try {
                val program = (observeActiveProgram().first() as? ActiveProgramState.Selected)?.program
                program?.let {
                    val document = DocumentInput(check.displayName, check.mimeType, check.sizeBytes ?: 0, pickedUri)
                    (startReview(it.id, document, draft) as? ImportResult.Success)?.let { saved -> ReviewTarget(it.id, saved.value) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _uiState.update { it.copy(isPreparingReview = false, reviewFailed = target == null, openReview = target) }
        }
    }

    fun onReviewOpened() {
        _uiState.update { it.copy(openReview = null) }
    }

    fun clear() {
        pickedUri = null
        _uiState.update { ImportUiState() }
    }
}
