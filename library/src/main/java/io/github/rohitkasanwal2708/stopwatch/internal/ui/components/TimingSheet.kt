package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchType

/** The one menu style of these screens: a sheet with a title and full-width options. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimingSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = StopwatchColors.surface,
    tonalElevation = 0.dp,
    scrimColor = StopwatchColors.scrim,
    dragHandle = null,
    content = content,
)

@Composable
internal fun TimingSheetColumn(
    title: String,
    note: String? = null,
    options: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 12.dp),
    ) {
        Text(
            text = title,
            style = StopwatchType.heading5Medium,
            color = StopwatchColors.textPrimary,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (note != null) {
            Text(
                text = note,
                style = StopwatchType.labelSmallMedium,
                color = StopwatchColors.textSecondary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        options()
    }
}

@Composable
internal fun TimingSheetOption(
    label: String,
    onClick: () -> Unit,
    note: String = "",
    isWarning: Boolean = false,
    isEnabled: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth().singleClickable(enabled = isEnabled, onClick = onClick)) {
        Column(modifier = Modifier.padding(vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = StopwatchType.bodySmallSemiBold,
                color = if (isEnabled) StopwatchColors.title else StopwatchColors.inactive,
            )
            if (note.isNotEmpty()) {
                Text(
                    text = note,
                    style = StopwatchType.labelSmallMedium,
                    color = if (isWarning) StopwatchColors.error else StopwatchColors.textSecondary,
                )
            }
        }
        HorizontalDivider(color = StopwatchColors.cardBorder)
    }
}
