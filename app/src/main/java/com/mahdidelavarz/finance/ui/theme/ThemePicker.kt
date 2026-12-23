package com.mahdidelavarz.finance.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
fun ThemePicker(choice: ThemeChoice, onChange: (ThemeChoice) -> Unit, modifier: Modifier = Modifier) {
    val dark = choice.isDark()
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
    ) {
        Text("رنگ برنامه", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.size(16.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ThemeMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = mode == choice.mode,
                    onClick = { onChange(choice.copy(mode = mode)) },
                    shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                    icon = {},
                ) { Text(mode.label) }
            }
        }
        Spacer(Modifier.size(8.dp))
        for (palette in Palettes.all) {
            val colors = if (dark) palette.dark else palette.light
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .selectable(palette.id == choice.palette.id, role = Role.RadioButton) {
                        onChange(choice.copy(palette = palette))
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RadioButton(selected = palette.id == choice.palette.id, onClick = null)
                Text(palette.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                for (color in listOf(colors.canvas, colors.card, colors.cardLines, colors.action)) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .background(color, CircleShape)
                            .border(1.dp, AppTheme.colors.line, CircleShape),
                    )
                }
            }
        }
    }
}

private val ThemeMode.label
    get() = when (this) {
        ThemeMode.SYSTEM -> "خودکار"
        ThemeMode.LIGHT -> "روشن"
        ThemeMode.DARK -> "تیره"
    }
