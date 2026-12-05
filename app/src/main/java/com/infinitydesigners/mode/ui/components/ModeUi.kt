package com.infinitydesigners.mode.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.data.Settings
import com.infinitydesigners.mode.engine.ModeType
import com.infinitydesigners.mode.engine.Trait
import com.infinitydesigners.mode.ui.theme.P

@Composable
fun ModeTile(mode: ModeType, selected: Boolean, badge: String? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val color = Color(mode.color)
    val haptic = rememberHaptic()
    Column(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) color.copy(alpha = 0.12f) else P.c.card)
            .border(1.dp, if (selected) color else P.c.border, RoundedCornerShape(20.dp))
            .clickable { haptic(); onClick() }
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            ModeSymbol(mode, color, 34.dp)
            Spacer(Modifier.weight(1f))
            if (badge != null) Pill(badge, P.c.accent)
        }
        Spacer(Modifier.height(14.dp))
        Text(mode.title, style = MaterialTheme.typography.titleMedium, color = P.c.text)
        Spacer(Modifier.height(4.dp))
        Text(mode.tagline, style = MaterialTheme.typography.bodySmall, color = P.c.text2, minLines = 2, maxLines = 2)
    }
}

@Composable
fun ModeGrid(selected: Set<ModeType>, suggested: List<ModeType>, onClick: (ModeType) -> Unit) {
    val modes = ModeType.entries
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in modes.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (m in row) ModeTile(m, m in selected, if (m in suggested) "Suggested" else null, Modifier.weight(1f)) { onClick(m) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun TimeField(label: String, minutes: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).border(1.dp, P.c.border, RoundedCornerShape(14.dp))
            .clickable { open = true }.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        Text(Settings.fmtTime(minutes), style = MaterialTheme.typography.titleMedium, color = P.c.text)
    }
    if (open) {
        val m = ((minutes % 1440) + 1440) % 1440
        val state = rememberTimePickerState(m / 60, m % 60, false)
        AlertDialog(
            onDismissRequest = { open = false }, containerColor = P.c.card,
            title = { Text(label, color = P.c.text) },
            text = {
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = P.c.bg2, selectorColor = P.c.accent, timeSelectorSelectedContainerColor = P.c.accent.copy(alpha = 0.25f),
                        timeSelectorUnselectedContainerColor = P.c.bg2, periodSelectorSelectedContainerColor = P.c.accent.copy(alpha = 0.25f),
                        timeSelectorSelectedContentColor = P.c.text, timeSelectorUnselectedContentColor = P.c.text2,
                    ),
                )
            },
            confirmButton = { TextButton(onClick = { onChange(state.hour * 60 + state.minute); open = false }) { Text("Set", color = P.c.accent) } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel", color = P.c.text2) } },
        )
    }
}

@Composable
fun TraitChips(selected: Trait, onSelect: (Trait) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (t in Trait.entries) SelectChip(t.short, t == selected) { onSelect(t) }
    }
}

@Composable
fun Logo(size: Int = 72) {
    val gold = P.c.accent
    androidx.compose.foundation.Canvas(Modifier.size(size.dp)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.07f
        val outer = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.12f, h * 0.88f); lineTo(w * 0.12f, h * 0.14f); lineTo(w * 0.5f, h * 0.5f); lineTo(w * 0.88f, h * 0.14f); lineTo(w * 0.88f, h * 0.88f)
        }
        val inner = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.32f, h * 0.88f); lineTo(w * 0.32f, h * 0.62f); lineTo(w * 0.5f, h * 0.76f); lineTo(w * 0.68f, h * 0.62f); lineTo(w * 0.68f, h * 0.88f)
        }
        drawPath(outer, gold, style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
        drawPath(inner, gold, style = androidx.compose.ui.graphics.drawscope.Stroke(sw * 0.65f))
    }
}

@Composable
fun Wordmark() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(64)
        Spacer(Modifier.height(18.dp))
        Text("M O D E", style = MaterialTheme.typography.headlineMedium, color = P.c.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text("BECOME YOUR DESIRED SELF", style = MaterialTheme.typography.labelSmall, color = P.c.accent)
    }
}
