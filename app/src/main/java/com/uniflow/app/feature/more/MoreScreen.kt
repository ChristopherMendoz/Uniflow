package com.uniflow.app.feature.more

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.IconCircle
import com.uniflow.app.core.designsystem.theme.UniFlowTheme

data class MoreActions(
    val onOpenSchedule: () -> Unit = {},
    val onOpenOrganization: () -> Unit = {},
    val onOpenEligibility: () -> Unit = {},
    val onOpenPeriods: () -> Unit = {},
    val onOpenPrograms: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onOpenAbout: () -> Unit = {},
)

private data class MoreItem(@DrawableRes val icon: Int, @StringRes val title: Int, @StringRes val subtitle: Int, val tone: Tone, val onClick: () -> Unit)

private enum class Tone { BLUE, VIOLET, GREEN, NEUTRAL }

/** Secciones que no están en la barra inferior (#4): un solo lugar para llegar a todo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(actions: MoreActions, modifier: Modifier = Modifier) {
    val spacing = UniFlowTheme.spacing
    val academic = listOf(
        MoreItem(R.drawable.ic_event, R.string.home_open_schedule, R.string.more_schedule_hint, Tone.BLUE, actions.onOpenSchedule),
        MoreItem(R.drawable.ic_assignment, R.string.home_open_organization, R.string.more_organization_hint, Tone.GREEN, actions.onOpenOrganization),
        MoreItem(R.drawable.ic_fact_check, R.string.home_open_eligibility, R.string.more_eligibility_hint, Tone.VIOLET, actions.onOpenEligibility),
        MoreItem(R.drawable.ic_view_timeline, R.string.home_open_periods, R.string.more_periods_hint, Tone.BLUE, actions.onOpenPeriods),
    )
    val general = listOf(
        MoreItem(R.drawable.ic_swap_horiz, R.string.home_open_programs, R.string.more_programs_hint, Tone.VIOLET, actions.onOpenPrograms),
        MoreItem(R.drawable.ic_settings, R.string.home_open_settings, R.string.more_settings_hint, Tone.NEUTRAL, actions.onOpenSettings),
        MoreItem(R.drawable.ic_info, R.string.about_title, R.string.more_about_hint, Tone.BLUE, actions.onOpenAbout),
    )
    Scaffold(modifier = modifier.fillMaxSize(), topBar = { TopAppBar(title = { Text(stringResource(R.string.more_title)) }) }) { innerPadding ->
        Column(
            Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = spacing.maxContentWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Section(stringResource(R.string.more_section_academic), academic)
                Section(stringResource(R.string.more_section_general), general)
            }
        }
    }
}

@Composable
private fun Section(title: String, items: List<MoreItem>) {
    val spacing = UniFlowTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.semantics { heading() })
        Card(Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.huge + spacing.md)
                        .clickable(role = Role.Button, onClick = item.onClick)
                        .padding(horizontal = spacing.md, vertical = spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val (container, content) = toneColors(item.tone)
                    IconCircle(item.icon, container, content)
                    Column(Modifier.weight(1f).padding(horizontal = spacing.sm)) {
                        Text(stringResource(item.title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(item.subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun toneColors(tone: Tone): Pair<Color, Color> = when (tone) {
    Tone.BLUE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    Tone.VIOLET -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    Tone.GREEN -> UniFlowTheme.semantic.successContainer to UniFlowTheme.semantic.onSuccessContainer
    Tone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
}
