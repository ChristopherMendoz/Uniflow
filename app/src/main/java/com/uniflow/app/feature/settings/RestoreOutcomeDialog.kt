package com.uniflow.app.feature.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.uniflow.app.R
import com.uniflow.app.domain.model.RestoreOutcome
import com.uniflow.app.domain.usecase.backup.ConsumeRestoreOutcomeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Informa una vez del resultado de la restauración aplicada al arrancar (#53). */
@HiltViewModel
class RestoreOutcomeViewModel @Inject constructor(
    consumeOutcome: ConsumeRestoreOutcomeUseCase,
) : ViewModel() {

    private val _outcome = MutableStateFlow<RestoreOutcome?>(null)
    val outcome: StateFlow<RestoreOutcome?> = _outcome.asStateFlow()

    init {
        viewModelScope.launch { _outcome.value = runCatching { consumeOutcome() }.getOrNull() }
    }

    fun dismiss() {
        _outcome.value = null
    }
}

@Composable
fun RestoreOutcomeDialog(viewModel: RestoreOutcomeViewModel = hiltViewModel()) {
    val outcome by viewModel.outcome.collectAsStateWithLifecycle()
    val current = outcome ?: return
    AlertDialog(
        onDismissRequest = viewModel::dismiss,
        title = {
            Text(
                stringResource(
                    when (current) {
                        RestoreOutcome.RESTORED -> R.string.restore_outcome_restored_title
                        RestoreOutcome.UNDONE -> R.string.restore_outcome_undone_title
                        RestoreOutcome.FAILED -> R.string.restore_outcome_failed_title
                    },
                ),
            )
        },
        text = {
            Text(
                stringResource(
                    when (current) {
                        RestoreOutcome.RESTORED -> R.string.restore_outcome_restored
                        RestoreOutcome.UNDONE -> R.string.restore_outcome_undone
                        RestoreOutcome.FAILED -> R.string.restore_outcome_failed
                    },
                ),
            )
        },
        confirmButton = { TextButton(onClick = viewModel::dismiss) { Text(stringResource(R.string.dialog_accept)) } },
    )
}
