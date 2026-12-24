package com.habit1.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun ReportSelector(historySelected: Boolean, onSwitch: () -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf("History", "Analytics").forEachIndexed { index, label ->
            val selected = historySelected == (index == 0)
            SegmentedButton(
                selected = selected,
                onClick = { if (!selected) onSwitch() },
                shape = SegmentedButtonDefaults.itemShape(index, 2)
            ) { Text(label) }
        }
    }
}
