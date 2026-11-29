package com.uniflow.app.feature.importing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.uniflow.app.domain.model.ImportErrorCode
import com.uniflow.app.domain.usecase.importing.CheckImportDocumentUseCase
import com.uniflow.app.domain.usecase.importing.DocumentCheck
import com.uniflow.app.domain.usecase.importing.RejectReason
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
)

/** Elegir y validar el documento del pensum (#45). La lectura del contenido llega en #46–#48. */
@HiltViewModel
class ImportViewModel @Inject constructor(
    private val checkDocument: CheckImportDocumentUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportUiState())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    /** [uri]: archivo elegido con SAF; `null` si el usuario canceló (no cambia nada). */
    fun onDocumentPicked(uri: String?) {
        if (uri == null || _uiState.value.isChecking) return
        _uiState.update { it.copy(isChecking = true) }
        viewModelScope.launch {
            val result = try {
                checkDocument(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DocumentCheck.Rejected(ImportErrorCode.FILE_NOT_ACCESSIBLE, RejectReason.NOT_ACCESSIBLE)
            }
            _uiState.update { it.copy(isChecking = false, check = result) }
        }
    }

    fun clear() = _uiState.update { it.copy(check = null) }
}
