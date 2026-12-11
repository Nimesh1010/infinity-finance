package com.postclock.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.postclock.core.Tier
import com.postclock.core.hhmm
import com.postclock.core.parseHhmmOrNull

private val Navy = Color(0xFF14365C)
private val Amber = Color(0xFFFFB547)

@Composable
fun PostClockTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF9CC3F2), secondary = Amber, tertiary = Color(0xFF7FD1AE))
    else lightColorScheme(primary = Navy, secondary = Color(0xFF8A5A00), tertiary = Color(0xFF1E7A57), secondaryContainer = Color(0xFFFFE3B5))
    MaterialTheme(colorScheme = scheme) { Surface(color = MaterialTheme.colorScheme.background, content = content) }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(top = 12.dp, bottom = 4.dp))
}

@Composable
fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Pill(text: String, color: Color = MaterialTheme.colorScheme.secondaryContainer) {
    Surface(color = color, shape = MaterialTheme.shapes.small) {
        Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
fun TierPill(tier: Tier) {
    val c = when (tier) {
        Tier.YOUR_ANALYTICS, Tier.YOUR_CHOSEN_TIME -> Color(0xFFD7F0E3)
        Tier.COUNTRY_STUDY, Tier.TIMEZONE_STUDY, Tier.LOCAL_SURVEY -> Color(0xFFDCE8F8)
        Tier.REGIONAL_STUDY -> Color(0xFFEDE3F7)
        Tier.GLOBAL_BENCHMARK -> Color(0xFFF1F1F1)
    }
    Surface(color = c, shape = MaterialTheme.shapes.small) {
        Text(tier.label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF1B1B1B), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
fun InfoCard(modifier: Modifier = Modifier, container: Color = MaterialTheme.colorScheme.surfaceVariant, content: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = container)) {
        Column(Modifier.padding(14.dp)) { content() }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Hint(sub)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun <T> ChipGroup(options: List<T>, selected: Set<T>, label: (T) -> String, onToggle: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o -> FilterChip(selected = o in selected, onClick = { onToggle(o) }, label = { Text(label(o)) }) }
    }
}

/** HH:MM entry. Empty clears the value when [allowEmpty]. */
@Composable
fun TimeField(label: String, value: Int?, modifier: Modifier = Modifier, allowEmpty: Boolean = true, onChange: (Int?) -> Unit) {
    var text by remember(value) { mutableStateOf(value?.let { hhmm(it) } ?: "") }
    var error by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            text = t
            val parsed = parseHhmmOrNull(t)
            when {
                t.isBlank() && allowEmpty -> { error = false; onChange(null) }
                parsed != null && parsed < 1440 -> { error = false; onChange(parsed) }
                else -> error = true
            }
        },
        label = { Text(label) }, placeholder = { Text("HH:MM") }, isError = error, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = modifier
    )
}

@Composable
fun NumberField(label: String, value: Int?, modifier: Modifier = Modifier, onChange: (Int?) -> Unit) {
    var text by remember(value) { mutableStateOf(value?.toString() ?: "") }
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = t.filter { it.isDigit() || it == '.' }; onChange(text.toDoubleOrNull()?.toInt()) },
        label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = modifier
    )
}

@Composable
fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        androidx.compose.material3.OutlinedButton(onClick = { if (value > min) onChange(value - 1) }) { Text("−") }
        Text("$value", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
        androidx.compose.material3.OutlinedButton(onClick = { if (value < max) onChange(value + 1) }) { Text("+") }
    }
}
