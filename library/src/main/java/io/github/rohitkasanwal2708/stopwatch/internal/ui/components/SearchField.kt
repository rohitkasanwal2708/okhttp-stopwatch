package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchType

/** One line to type a search into, with a way to empty it. */
@Composable
internal fun SearchField(
    text: String,
    hint: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    val focus = LocalFocusManager.current
    Row(
        modifier =
        modifier
            .fillMaxWidth()
            .heightIn(min = FIELD_HEIGHT)
            .clip(RoundedCornerShape(FIELD_RADIUS))
            .background(StopwatchColors.track)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(text = hint, style = StopwatchType.bodySmallMedium, color = StopwatchColors.textSecondary, maxLines = 1)
            BasicTextField(
                value = text,
                onValueChange = onChange,
                singleLine = true,
                textStyle = StopwatchType.bodySmallMedium.copy(color = StopwatchColors.textPrimary),
                cursorBrush = SolidColor(StopwatchColors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions =
                KeyboardActions(
                    onSearch = {
                        focus.clearFocus()
                        onSearch()
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (text.isNotEmpty()) {
            Text(
                text = "✕",
                style = StopwatchType.bodySmallSemiBold,
                color = StopwatchColors.textLabel,
                modifier =
                Modifier
                    .clip(RoundedCornerShape(FIELD_RADIUS))
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.httpstopwatch_exchange_clear)) { onChange("") }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

private val FIELD_HEIGHT = 44.dp
private val FIELD_RADIUS = 14.dp
