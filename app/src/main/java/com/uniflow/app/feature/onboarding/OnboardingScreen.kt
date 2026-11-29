package com.uniflow.app.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Card
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.uniflow.app.core.designsystem.component.BrandBackground
import com.uniflow.app.core.designsystem.component.IconCircle
import com.uniflow.app.core.designsystem.component.LightStatusBarIcons
import com.uniflow.app.core.designsystem.component.UniFlowLogo
import com.uniflow.app.core.designsystem.component.UniFlowWordmark
import com.uniflow.app.core.designsystem.theme.BrandColors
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
    LightStatusBarIcons()
    // Bienvenida con la identidad de marca (#4): siempre sobre el fondo oscuro, en ambos temas.
    BrandBackground(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.md, vertical = spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.lg),
            ) {
                UniFlowLogo(height = 96.dp)
                UniFlowWordmark(style = MaterialTheme.typography.displayMedium, color = BrandColors.White)
                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.titleMedium,
                    color = BrandColors.OnNavyVariant,
                    textAlign = TextAlign.Center,
                )
                Column(verticalArrangement = Arrangement.spacedBy(spacing.md), modifier = Modifier.fillMaxWidth()) {
                    Feature(R.drawable.ic_trending_up, R.string.onboarding_feature_progress_title, R.string.onboarding_feature_progress_text, BrandColors.Cyan)
                    Feature(R.drawable.ic_edit_calendar, R.string.onboarding_feature_planning_title, R.string.onboarding_feature_planning_text, BrandColors.Violet)
                    Feature(R.drawable.ic_cloud_off, R.string.onboarding_feature_offline_title, R.string.onboarding_feature_offline_text, BrandColors.GreenLight)
                }
                Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                    Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                        Text(
                            text = stringResource(R.string.onboarding_title),
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = stringResource(R.string.onboarding_message),
                            style = MaterialTheme.typography.bodyMedium,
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
                            shape = MaterialTheme.shapes.medium,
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
                            trailingIcon = R.drawable.ic_arrow_forward.takeIf { !state.isSaving },
                        )
                    }
                }
            }
        }
    }
}

/** Una ventaja real de la app, con su icono decorativo. */
@Composable
private fun Feature(@DrawableRes icon: Int, @StringRes title: Int, @StringRes text: Int, tint: Color) {
    val spacing = UniFlowTheme.spacing
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
        IconCircle(icon, containerColor = BrandColors.White.copy(alpha = 0.08f), contentColor = tint, size = 52.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = BrandColors.White)
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = BrandColors.OnNavyVariant)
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
