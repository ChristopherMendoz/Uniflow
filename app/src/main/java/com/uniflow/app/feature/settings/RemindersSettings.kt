package com.uniflow.app.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.core.notification.rememberNotificationPermission
import com.uniflow.app.domain.usecase.organization.ObserveRemindersEnabledUseCase
import com.uniflow.app.domain.usecase.organization.SetRemindersEnabledUseCase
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
import javax.inject.Inject

data class RemindersSettingsState(val isBusy: Boolean = false, val failed: Boolean = false)

/** Ajuste global de recordatorios (#41). */
@HiltViewModel
class RemindersSettingsViewModel @Inject constructor(
    observeEnabled: ObserveRemindersEnabledUseCase,
    private val setEnabled: SetRemindersEnabledUseCase,
) : ViewModel() {

    /** `null` mientras carga. Si no se puede leer, se muestra activado (el valor por defecto). */
    val enabled: StateFlow<Boolean?> = observeEnabled()
        .catch { emit(true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _state = MutableStateFlow(RemindersSettingsState())
    val state: StateFlow<RemindersSettingsState> = _state.asStateFlow()

    fun onToggle(value: Boolean) {
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true, failed = false) }
        viewModelScope.launch {
            val ok = try {
                setEnabled(value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            _state.update { it.copy(isBusy = false, failed = !ok) }
        }
    }
}

@Composable
fun RemindersSection(viewModel: RemindersSettingsViewModel = hiltViewModel()) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permission = rememberNotificationPermission()
    RemindersSectionContent(
        enabled = enabled,
        state = state,
        notificationsAllowed = permission.allowed,
        onToggle = { value ->
            viewModel.onToggle(value)
            if (value && !permission.allowed) permission.request()
        },
        onOpenNotificationSettings = permission.request,
    )
}

@Composable
fun RemindersSectionContent(
    enabled: Boolean?,
    state: RemindersSettingsState,
    notificationsAllowed: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val spacing = UniFlowTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Text(stringResource(R.string.reminder_settings_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        val checked = enabled ?: true
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = checked, enabled = enabled != null && !state.isBusy, role = Role.Switch, onValueChange = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.reminder_settings_toggle), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = null, enabled = enabled != null && !state.isBusy)
        }
        Text(stringResource(R.string.reminder_settings_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (checked && !notificationsAllowed) {
            Text("⚠ ${stringResource(R.string.reminder_notifications_off)}", style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onOpenNotificationSettings) { Text(stringResource(R.string.reminder_enable_notifications)) }
        }
        if (state.failed) {
            Text(
                stringResource(R.string.reminder_settings_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
