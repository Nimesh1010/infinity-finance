package com.infinitygroup.discipline.ui.components

import androidx.compose.ui.res.stringResource
import com.infinitygroup.discipline.R
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.infinitygroup.discipline.core.Weekdays
import com.infinitygroup.discipline.ui.theme.LocalPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

val Gutter = 20.dp

/** Scrolling page with a title, optional back arrow and safe insets. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomSpace: Dp = 32.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = if (onBack == null) Gutter else 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
                Spacer(Modifier.width(4.dp))
            }
            Text(
                title,
                Modifier.weight(1f).semantics { heading() },
                style = if (onBack == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
            )
            actions()
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Gutter),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(2.dp))
            content()
            Spacer(Modifier.height(bottomSpace).navigationBarsPadding())
        }
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val body: @Composable () -> Unit = { Column(Modifier.padding(padding), content = content) }
    if (onClick == null) Surface(modifier.fillMaxWidth(), shape, LocalPalette.current.card, LocalPalette.current.text, content = body)
    else Surface(onClick, modifier.fillMaxWidth(), shape = shape, color = LocalPalette.current.card, contentColor = LocalPalette.current.text, content = body)
}

@Composable
fun SectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = LocalPalette.current.muted, style = MaterialTheme.typography.bodyMedium)

@Composable
fun Ring(
    progress: Float,
    size: Dp,
    modifier: Modifier = Modifier,
    stroke: Dp = 5.dp,
    color: Color = LocalPalette.current.accent,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "ring")
    val track = LocalPalette.current.line
    Box(
        modifier.size(size).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val area = Size(this.size.width - w, this.size.height - w)
            val at = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, at, area, style = Stroke(w))
            if (shown > 0f) drawArc(color, -90f, 360f * shown, false, at, area, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun ThinBar(progress: Float, modifier: Modifier = Modifier, color: Color = LocalPalette.current.accent) {
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), tween(600), label = "bar")
    val track = LocalPalette.current.line
    Canvas(modifier.fillMaxWidth().height(4.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f) }) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        if (shown > 0f) drawRoundRect(color, size = Size(maxOf(size.width * shown, size.height), size.height), cornerRadius = r)
    }
}

/** The infinity mark, traced once when it appears. */
@Composable
fun InfinityMark(modifier: Modifier = Modifier, width: Dp = 96.dp, stroke: Dp = 5.dp) {
    val accent = LocalPalette.current.accent
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    Canvas(modifier.size(width, width * 0.5f)) {
        val w = stroke.toPx()
        val a = (size.width - w) / 2
        val b = (size.height - w) / 2
        val cx = size.width / 2
        val cy = size.height / 2
        val path = Path().apply {
            moveTo(cx, cy)
            cubicTo(cx + a * .36f, cy - b, cx + a * .55f, cy - b, cx + a * .68f, cy - b)
            cubicTo(cx + a * .88f, cy - b, cx + a, cy - b * .55f, cx + a, cy)
            cubicTo(cx + a, cy + b * .55f, cx + a * .88f, cy + b, cx + a * .68f, cy + b)
            cubicTo(cx + a * .36f, cy + b, cx - a * .36f, cy - b, cx - a * .68f, cy - b)
            cubicTo(cx - a * .88f, cy - b, cx - a, cy - b * .55f, cx - a, cy)
            cubicTo(cx - a, cy + b * .55f, cx - a * .88f, cy + b, cx - a * .68f, cy + b)
            cubicTo(cx - a * .55f, cy + b, cx - a * .36f, cy + b, cx, cy)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val part = Path()
        measure.getSegment(0f, measure.length * drawn.value, part)
        drawPath(part, accent, style = Stroke(w, cap = StrokeCap.Round))
    }
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = enabled, shape = RoundedCornerShape(18.dp)) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SideButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val ink = if (!enabled) p.muted.copy(alpha = 0.5f) else if (danger) p.negative else p.text
    OutlinedButton(onClick, modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = enabled, shape = RoundedCornerShape(18.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.clip(CircleShape).background(if (selected) p.accent else p.card)
            .selectable(selected, role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (selected) p.onAccent else p.text, style = MaterialTheme.typography.labelMedium) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Pills(options: List<T>, isSelected: (T) -> Boolean, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { Pill(label(it), isSelected(it)) { onPick(it) } }
    }
}

@Composable
fun FieldLabel(text: String) = Text(text, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall)

@Composable
fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    lines: Int = 1,
    error: String? = null,
    suffix: String = "",
    keyboard: KeyboardType = KeyboardType.Text,
    transformation: VisualTransformation = VisualTransformation.None,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = placeholder.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
        singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else 8,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        suffix = suffix.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
        ),
        visualTransformation = transformation,
        shape = RoundedCornerShape(16.dp),
    )
}

@Composable
fun ToggleRow(title: String, about: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled, Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (about != null) Text(about, color = LocalPalette.current.muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, null, enabled = enabled)
    }
}

@Composable
fun LinkRow(title: String, value: String? = null, icon: ImageVector? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(22.dp), tint = p.accent); Spacer(Modifier.width(16.dp)) }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (value != null) Text(value, Modifier.widthIn(max = 170.dp), color = p.muted, style = MaterialTheme.typography.bodyMedium)
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = p.muted)
    }
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, color = LocalPalette.current.muted, style = MaterialTheme.typography.bodySmall)
    }
}

/** Two statistics per row, so large text still fits. */
@Composable
fun StatGrid(stats: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        stats.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { (value, label) -> Stat(value, label, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun EmptyState(title: String, about: String, action: String? = null, onAction: () -> Unit = {}) {
    Panel {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Muted(about)
        if (action != null) { Spacer(Modifier.height(14.dp)); SideButton(action, onClick = onAction) }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(confirm, color = LocalPalette.current.negative) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A labelled value that opens a clock. Clearing is offered only when [onClear] is given. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeRow(title: String, minute: Int?, empty: String = "", onClear: (() -> Unit)? = null, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { LinkRow(title, minute?.let { clock(it) } ?: empty) { open = true } }
        if (minute != null && onClear != null) IconButton(onClear) { Icon(Icons.Outlined.Close, stringResource(R.string.clear_x, title)) }
    }
    if (open) {
        val state = rememberTimePickerState((minute ?: 480) / 60, (minute ?: 480) % 60, is24Hour = false)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state) } },
            confirmButton = { TextButton({ open = false; onPick(state.hour * 60 + state.minute) }) { Text(stringResource(R.string.set)) } },
            dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRow(title: String, date: LocalDate?, empty: String = "", onClear: (() -> Unit)? = null, onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { LinkRow(title, date?.let { shortDate(it) } ?: empty) { open = true } }
        if (date != null && onClear != null) IconButton(onClear) { Icon(Icons.Outlined.Close, stringResource(R.string.clear_x, title)) }
    }
    if (open) {
        val state = rememberDatePickerState((date ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton({
                    open = false
                    state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                }) { Text(stringResource(R.string.set)) }
            },
            dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
}

@Composable
fun WeekdayPicker(mask: Int, onChange: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (day in 1..7) {
            val on = Weekdays.contains(mask, day)
            val name = java.time.DayOfWeek.of(day).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK)
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(if (on) p.accent else p.surface)
                    .toggleable(on, role = Role.Checkbox) { onChange(mask xor Weekdays.bit(day)) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) { Text(name.take(1), color = if (on) p.onAccent else p.muted, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** Blocks screenshots and recent-app previews while a private screen is showing. */
object SecureWindow {
    private var holders = 0
    var always = false
    fun apply(window: android.view.Window) {
        if (always || holders > 0) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    fun hold(window: android.view.Window, delta: Int) { holders += delta; apply(window) }
}

@Composable
fun PrivateScreen() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        SecureWindow.hold(window, 1)
        onDispose { SecureWindow.hold(window, -1) }
    }
}
