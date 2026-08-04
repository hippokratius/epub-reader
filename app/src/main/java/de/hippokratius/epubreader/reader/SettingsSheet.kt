package de.hippokratius.epubreader.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hippokratius.epubreader.R
import java.util.Locale
import kotlin.math.roundToInt
import org.readium.r2.navigator.preferences.Theme

/**
 * Darstellungseinstellungen. Der Lesemodus ist hier nur ein Schalter: Readium rechnet die
 * aktuelle Stelle beim Wechsel zwischen Scrollen und Blättern selbst um, die gespeicherte
 * Position bleibt dabei gültig.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(viewModel: ReaderViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.reader_settings),
                style = MaterialTheme.typography.titleMedium,
            )

            SectionLabel(stringResource(R.string.settings_layout))
            val scroll = preferences.scroll ?: true
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = scroll,
                    onClick = { viewModel.updatePreferences(preferences.copy(scroll = true)) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) { Text(stringResource(R.string.settings_layout_scroll)) }
                SegmentedButton(
                    selected = !scroll,
                    onClick = { viewModel.updatePreferences(preferences.copy(scroll = false)) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) { Text(stringResource(R.string.settings_layout_paginated)) }
            }

            SectionLabel(stringResource(R.string.settings_theme))
            val theme = preferences.theme ?: Theme.LIGHT
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val themes = listOf(
                    Theme.LIGHT to R.string.settings_theme_light,
                    Theme.SEPIA to R.string.settings_theme_sepia,
                    Theme.DARK to R.string.settings_theme_dark,
                )
                themes.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = theme == value,
                        onClick = {
                            viewModel.updatePreferences(preferences.copy(theme = value))
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, themes.size),
                    ) { Text(stringResource(label)) }
                }
            }

            LabelledSlider(
                label = stringResource(R.string.settings_font_size),
                value = (preferences.fontSize ?: 1.0).toFloat(),
                range = 0.5f..2.5f,
                steps = 19,
                format = { "${(it * 100).roundToInt()} %" },
                onChange = {
                    viewModel.updatePreferences(preferences.copy(fontSize = it.toDouble()))
                },
            )

            LabelledSlider(
                label = stringResource(R.string.settings_line_height),
                value = (preferences.lineHeight ?: 1.4).toFloat(),
                range = 1.0f..2.5f,
                steps = 14,
                // Mit Locale: sonst steht in einer deutschen Oberfläche „1.4“ statt „1,4“.
                format = { String.format(Locale.getDefault(), "%.1f", it) },
                onChange = {
                    viewModel.updatePreferences(preferences.copy(lineHeight = it.toDouble()))
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_publisher_styles))
                    Text(
                        text = stringResource(R.string.settings_publisher_styles_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = preferences.publisherStyles ?: false,
                    onCheckedChange = {
                        viewModel.updatePreferences(preferences.copy(publisherStyles = it))
                    },
                )
            }

            TextButton(onClick = viewModel::resetPreferences) {
                Text(stringResource(R.string.settings_reset))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun LabelledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    format: (Float) -> String,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SectionLabel(label)
            Text(text = format(value), style = MaterialTheme.typography.labelLarge)
        }
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
        )
    }
}
