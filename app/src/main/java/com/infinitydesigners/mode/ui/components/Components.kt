package com.infinitydesigners.mode.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.infinitydesigners.mode.ui.theme.P

val LocalHapticsEnabled = staticCompositionLocalOf { true }

/** Returns a function that performs a light haptic tick, respecting the user's setting. */
@Composable
fun rememberHaptic(): () -> Unit {
    val h = LocalHapticFeedback.current
    val enabled = LocalHapticsEnabled.current
    return remember(h, enabled) { { if (enabled) h.performHapticFeedback(HapticFeedbackType.LongPress) } }
}

/** A lazy-list item whose children stack vertically (plain items would overlap multiple children). */
fun LazyListScope.block(key: Any? = null, content: @Composable ColumnScope.() -> Unit) =
    item(key = key) { Column(Modifier.fillMaxWidth(), content = content) }

@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(P.c.bg).statusBarsPadding()) {
        TopBar(title, onBack, actions)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = P.c.text) }
        else Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = P.c.text, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = P.c.text2) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, modifier = modifier)
}

@Composable
fun ModeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    border: Color? = null,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    var m = modifier.fillMaxWidth().clip(shape).background(P.c.card)
    m = m.border(BorderStroke(1.dp, border ?: P.c.border.copy(alpha = if (P.c.dark) 0.6f else 1f)), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val haptic = rememberHaptic()
    Button(
        onClick = { haptic(); onClick() }, enabled = enabled, modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = P.c.accent, contentColor = P.c.onAccent, disabledContainerColor = P.c.border, disabledContentColor = P.c.text2),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = P.c.text, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, P.c.border), colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SelectChip(text: String, selected: Boolean, modifier: Modifier = Modifier, color: Color = P.c.accent, onClick: () -> Unit) {
    val haptic = rememberHaptic()
    val bg by animateColorAsState(if (selected) color.copy(alpha = 0.16f) else Color.Transparent, label = "chipbg")
    val bd by animateColorAsState(if (selected) color else P.c.border, label = "chipbd")
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, bd, RoundedCornerShape(14.dp))
            .clickable(role = Role.Checkbox) { haptic(); onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics { contentDescription = text + if (selected) ", selected" else "" },
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = if (selected) P.c.text else P.c.text2)
    }
}

/** 1..5 rating with word labels at both ends. */
@Composable
fun RatingRow(label: String, value: Int, low: String, high: String, color: Color = P.c.accent, onChange: (Int) -> Unit) {
    val haptic = rememberHaptic()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = P.c.text, modifier = Modifier.weight(1f))
            if (value > 0) Text("$value / 5", style = MaterialTheme.typography.bodySmall, color = color)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            for (i in 1..5) {
                val sel = value >= i
                val a by animateFloatAsState(if (sel) 1f else 0f, tween(200), label = "rate")
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp))
                        .background(color.copy(alpha = 0.12f + 0.68f * a * (0.5f + i / 10f)))
                        .border(1.dp, if (value == i) color else P.c.border, RoundedCornerShape(12.dp))
                        .clickable { haptic(); onChange(i) }
                        .semantics { contentDescription = "$label $i of 5" },
                    contentAlignment = Alignment.Center,
                ) { Text("$i", style = MaterialTheme.typography.labelLarge, color = if (sel) P.c.text else P.c.text2) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row { Text(low, style = MaterialTheme.typography.bodySmall, color = P.c.text2, modifier = Modifier.weight(1f)); Text(high, style = MaterialTheme.typography.bodySmall, color = P.c.text2) }
    }
}

@Composable
fun ProgressRing(progress: Float, size: Dp, stroke: Dp = 6.dp, color: Color = P.c.accent, track: Color = P.c.border, content: @Composable BoxScope.() -> Unit = {}) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val s = Size(this.size.width - sw, this.size.height - sw)
            val o = Offset(sw / 2, sw / 2)
            drawArc(track, 0f, 360f, false, o, s, style = Stroke(sw))
            drawArc(color, -90f, 360f * p, false, o, s, style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun LinearBar(progress: Float, color: Color = P.c.accent, height: Dp = 6.dp, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(600), label = "bar")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(P.c.border)) {
        Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(CircleShape).background(color))
    }
}

@Composable
fun Empty(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = P.c.text2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
}

@Composable
fun InfoRow(title: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = P.c.text, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = P.c.text2)
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String = "", checked: Boolean, onChange: (Boolean) -> Unit) {
    val haptic = rememberHaptic()
    Row(Modifier.fillMaxWidth().clickable { haptic(); onChange(!checked) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = P.c.text)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
        }
        Switch(
            checked = checked, onCheckedChange = { haptic(); onChange(it) },
            colors = SwitchDefaults.colors(checkedTrackColor = P.c.accent, checkedThumbColor = P.c.onAccent, uncheckedTrackColor = P.c.bg2, uncheckedBorderColor = P.c.border),
        )
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = color,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
fun ModeTextField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, minLines: Int = 1, singleLine: Boolean = false, placeholder: String = "") {
    val text2 = P.c.text2
    val ph: (@Composable () -> Unit)? = if (placeholder.isNotBlank()) { { Text(placeholder, color = text2) } } else null
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, modifier = modifier.fillMaxWidth(),
        minLines = minLines, singleLine = singleLine, shape = RoundedCornerShape(14.dp),
        placeholder = ph,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = P.c.accent, unfocusedBorderColor = P.c.border, focusedLabelColor = P.c.accent,
            cursorColor = P.c.accent, focusedTextColor = P.c.text, unfocusedTextColor = P.c.text,
        ),
    )
}

@Composable
fun Heading(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = P.c.text)
        if (subtitle != null) { Spacer(Modifier.height(6.dp)); Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = P.c.text2) }
    }
}

@Composable
fun Bullet(text: String, color: Color = P.c.accent) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Box(Modifier.padding(top = 8.dp).size(5.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = P.c.text)
    }
}

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, color: Color = P.c.text) {
    ModeCard(modifier, padding = 14.dp) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color, fontWeight = FontWeight.Normal)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, danger: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = P.c.card,
        title = { Text(title, color = P.c.text) }, text = { Text(text, color = P.c.text2) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = if (danger) P.c.error else P.c.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = P.c.text2) } },
    )
}
