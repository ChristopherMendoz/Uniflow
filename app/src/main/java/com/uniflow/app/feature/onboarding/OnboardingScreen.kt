package com.uniflow.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.PrimaryButton
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.usecase.profile.ProfileValidationError
import com.uniflow.app.domain.usecase.profile.StudentProfileRules

@Composable
fun OnboardingScreen(
    onCompleted: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnCompleted by rememberUpdatedState(onCompleted)
    LaunchedEffect(state.completed) {
        if (state.completed) currentOnCompleted()
    }
    OnboardingContent(
        state = state,
        onNameChange = viewModel::onNameChange,
        onSubmit = viewModel::onSubmit,
    )
}

@Composable
fun OnboardingContent(
    state: OnboardingUiState,
    onNameChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = UniFlowTheme.spacing
    val nameErrorText = state.nameError?.let { nameErrorMessage(it) }
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md, vertical = spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.onboarding_message),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.onboarding_name_label)) },
                    supportingText = {
                        Text(nameErrorText ?: stringResource(R.string.onboarding_name_supporting))
                    },
                    isError = nameErrorText != null,
                    enabled = !state.isSaving,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { if (nameErrorText != null) error(nameErrorText) },
                )
                if (state.saveFailed) {
                    Text(
                        text = stringResource(R.string.onboarding_save_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                PrimaryButton(
                    text = stringResource(if (state.isSaving) R.string.onboarding_saving else R.string.onboarding_submit),
                    onClick = onSubmit,
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun nameErrorMessage(error: ProfileValidationError): String = when (error) {
    ProfileValidationError.NAME_REQUIRED -> stringResource(R.string.onboarding_name_error_required)
    ProfileValidationError.NAME_TOO_LONG -> StudentProfileRules.DISPLAY_NAME_MAX_LENGTH.let { max ->
        pluralStringResource(R.plurals.onboarding_name_error_too_long, max, max)
    }
}

@Preview(name = "Onboarding · claro", showBackground = true)
@Composable
private fun OnboardingLightPreview() {
    UniFlowTheme(darkTheme = false) {
        OnboardingContent(state = OnboardingUiState(), onNameChange = {}, onSubmit = {})
    }
}

@Preview(name = "Onboarding · oscuro · error", showBackground = true)
@Composable
private fun OnboardingDarkErrorPreview() {
    UniFlowTheme(darkTheme = true) {
        OnboardingContent(
            state = OnboardingUiState(nameError = ProfileValidationError.NAME_REQUIRED, saveFailed = true),
            onNameChange = {},
            onSubmit = {},
        )
    }
}
