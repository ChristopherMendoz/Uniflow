package com.uniflow.app.core.designsystem.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Lista y detalle lado a lado (#147), para ventanas expandidas. La lista ocupa la parte izquierda y
 * el detalle, algo más ancha, la derecha. Cada panel gestiona sus propios márgenes e insets.
 */
@Composable
fun ListDetailPane(
    list: @Composable (Modifier) -> Unit,
    detail: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxSize()) {
        Box(Modifier.weight(LIST_WEIGHT).fillMaxHeight().testTag(LIST_PANE_TAG)) { list(Modifier.fillMaxSize()) }
        VerticalDivider(Modifier.fillMaxHeight())
        Box(Modifier.weight(1f - LIST_WEIGHT).fillMaxHeight().testTag(DETAIL_PANE_TAG)) { detail(Modifier.fillMaxSize()) }
    }
}

private const val LIST_WEIGHT = 0.42f
const val LIST_PANE_TAG = "list_pane"
const val DETAIL_PANE_TAG = "detail_pane"
