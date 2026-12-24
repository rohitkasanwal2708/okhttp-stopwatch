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
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerType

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
    containerColor = ProfilerColors.surface,
    tonalElevation = 0.dp,
    scrimColor = ProfilerColors.scrim,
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
            style = ProfilerType.heading5Medium,
            color = ProfilerColors.textPrimary,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        if (note != null) {
            Text(
                text = note,
                style = ProfilerType.labelSmallMedium,
                color = ProfilerColors.textSecondary,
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
                style = ProfilerType.bodySmallSemiBold,
                color = if (isEnabled) ProfilerColors.title else ProfilerColors.inactive,
            )
            if (note.isNotEmpty()) {
                Text(
                    text = note,
                    style = ProfilerType.labelSmallMedium,
                    color = if (isWarning) ProfilerColors.error else ProfilerColors.textSecondary,
                )
            }
        }
        HorizontalDivider(color = ProfilerColors.cardBorder)
    }
}
