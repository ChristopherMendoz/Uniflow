package com.uniflow.app.feature.programs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.uniflow.app.R
import com.uniflow.app.core.designsystem.component.formatDate
import com.uniflow.app.core.designsystem.component.rememberDateFormatter
import com.uniflow.app.core.designsystem.theme.UniFlowTheme
import com.uniflow.app.domain.model.StudentProgram

/** Nombre, modalidad y fechas de un programa. Lo reutilizan la lista, el inicio y el selector. */
@Composable
fun ProgramSummary(program: StudentProgram, modifier: Modifier = Modifier) {
    val formatter = rememberDateFormatter()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(UniFlowTheme.spacing.xxs)) {
        Text(
            text = program.customProgramName ?: stringResource(R.string.programs_unnamed),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = studyModeText(program),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        program.startDate?.let {
            Text(
                text = stringResource(R.string.programs_start_date, formatter.formatDate(it)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        program.expectedEndDate?.let {
            Text(
                text = stringResource(R.string.programs_expected_end_date, formatter.formatDate(it)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
