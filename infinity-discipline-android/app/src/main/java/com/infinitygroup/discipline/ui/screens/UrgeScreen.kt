package com.infinitygroup.discipline.ui.screens

import androidx.compose.ui.res.stringResource
import com.infinitygroup.discipline.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.infinitygroup.discipline.core.*
import com.infinitygroup.discipline.data.*
import com.infinitygroup.discipline.ui.*
import com.infinitygroup.discipline.ui.components.*
import com.infinitygroup.discipline.ui.theme.LocalPalette
import java.time.Instant
import java.time.LocalDate
import android.content.Intent
import android.content.ActivityNotFoundException
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.scale
import androidx.core.net.toUri
import java.time.Duration

@Composable
fun UrgeScreen(back: () -> Unit, toSetback: (Long) -> Unit) {
    PrivateScreen()
    val vm = infinityViewModel(::UrgeViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val session by vm.open.collectAsStateWithLifecycle()
    var checking by rememberSaveable { mutableStateOf(false) }
    var done by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val now = rememberNow(500)
    val current = session
    Page(stringResource(R.string.manage_an_urge), back) {
        when {
            done == true -> {
                Spacer(Modifier.height(40.dp))
                InfinityMark(Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(20.dp))
                Text(stringResource(R.string.you_managed_it), style = MaterialTheme.typography.headlineMedium)
                Muted(stringResource(R.string.the_urge_rose_and_you_let))
                MainButton(stringResource(R.string.done), onClick = back)
            }
            current == null -> UrgeStart(snap, vm)
            checking || current.timerEndsAt?.let { it <= now } == true -> UrgeCheckIn(
                current,
                keepGoing = if (current.timerEndsAt?.let { it <= now } == true) null else ({ checking = false }),
            ) { final, managed ->
                vm.finish(current, final, managed) {
                    checking = false
                    val tracker = current.trackerId
                    if (managed) done = true else if (tracker != null) toSetback(tracker) else back()
                }
            }
            else -> UrgeActive(snap, current, now, vm) { checking = true }
        }
        if (current != null && done == null) TextButton({ vm.discard(current) { checking = false } }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.discard_this_session)) }
    }
}

@Composable
private fun UrgeStart(snap: Snapshot, vm: UrgeViewModel) {
    val other = stringResource(R.string.something_else)
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    var intensity by rememberSaveable { mutableIntStateOf(5) }
    var trigger by rememberSaveable { mutableStateOf<Trigger?>(null) }
    val trackers = snap.activeTrackers
    FieldLabel(stringResource(R.string.what_is_the_urge))
    Pills(trackers.map { it.id } + 0L, { it == picked }, { id -> trackers.firstOrNull { it.id == id }?.name ?: other }) { picked = it }
    IntensityPicker(stringResource(R.string.how_strong_is_it), intensity) { intensity = it }
    FieldLabel(stringResource(R.string.what_set_it_off_optional))
    Pills(Trigger.entries, { it == trigger }, { it.label() }) { trigger = if (trigger == it) null else it }
    Spacer(Modifier.height(4.dp))
    val tracker = trackers.firstOrNull { it.id == picked }
    MainButton(stringResource(R.string.start_a_10_minute_countdown), enabled = picked != null) { vm.start(tracker, tracker?.name ?: other, intensity, trigger, true) }
    SideButton(stringResource(R.string.continue_without_a_timer), enabled = picked != null) { vm.start(tracker, tracker?.name ?: other, intensity, trigger, false) }
}

@Composable
private fun IntensityPicker(title: String, value: Int, onChange: (Int) -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("$value", style = MaterialTheme.typography.displaySmall, color = LocalPalette.current.accent)
        }
        Slider(value.toFloat(), { onChange(Math.round(it)) }, valueRange = 1f..10f, steps = 8)
        Row { Muted(stringResource(R.string.n1_faint), Modifier.weight(1f)); Muted(stringResource(R.string.n10_overwhelming)) }
    }
}

@Composable
private fun ColumnScope.UrgeActive(snap: Snapshot, session: UrgeSession, now: Instant, vm: UrgeViewModel, onCheckIn: () -> Unit) {
    val ctx = LocalContext.current
    val end = session.timerEndsAt
    if (end != null) {
        val left = Duration.between(now, end).coerceAtLeast(Duration.ZERO)
        Ring(left.toMillis() / (UrgeViewModel.TIMER_SECONDS * 1000f), 216.dp, Modifier.align(Alignment.CenterHorizontally), stroke = 6.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%d:%02d".format(java.util.Locale.UK, left.toMinutes(), left.seconds % 60), style = MaterialTheme.typography.displayLarge)
                Muted(stringResource(R.string.wait_it_out))
            }
        }
        Muted(stringResource(R.string.you_can_leave_the_app_the))
    }
    SectionTitle(stringResource(R.string.do_one_thing_now))
    val contact = snap.profile.trustedPhone.isNotBlank()
    Pills(UrgeActivity.entries.filter { it != UrgeActivity.CONTACT || contact }, { it == session.activity }, { it.label() }) { vm.choose(session, it) }
    when (session.activity) {
        UrgeActivity.BREATHING -> Breathing()
        UrgeActivity.REASONS -> Panel {
            val reasons = snap.trackers.firstOrNull { it.id == session.trackerId }?.reasons.orEmpty()
            if (reasons.isBlank()) Muted(stringResource(R.string.you_have_not_written_any_reasons))
            else Text(reasons, style = MaterialTheme.typography.titleMedium)
        }
        UrgeActivity.CONTACT -> if (contact) SideButton(stringResource(R.string.call_x, snap.profile.trustedName.ifBlank { snap.profile.trustedPhone })) {
            // Opens the dialler with the number filled in. The user places the call.
            try { ctx.startActivity(Intent(Intent.ACTION_DIAL, "tel:${snap.profile.trustedPhone}".toUri())) } catch (_: ActivityNotFoundException) { }
        }
        else -> Unit
    }
    if (!contact) Muted(stringResource(R.string.add_a_trusted_person_under_profile))
    MainButton(stringResource(R.string.check_in_now), onClick = onCheckIn)
}

@Composable
private fun Breathing() {
    val p = LocalPalette.current
    val phase by rememberInfiniteTransition(label = "breath").animateFloat(0f, 1f, infiniteRepeatable(tween(10_000, easing = androidx.compose.animation.core.LinearEasing), RepeatMode.Restart), label = "phase")
    // Four seconds in, six seconds out.
    val inhale = phase < 0.4f
    val size = if (inhale) phase / 0.4f else 1f - (phase - 0.4f) / 0.6f
    Panel {
        Box(Modifier.fillMaxWidth().height(170.dp), Alignment.Center) {
            Box(Modifier.size(150.dp).scale(0.45f + 0.55f * size).clip(CircleShape).background(p.accent.copy(alpha = 0.22f)))
            Text(if (inhale) stringResource(R.string.breathe_in) else stringResource(R.string.breathe_out), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun UrgeCheckIn(session: UrgeSession, keepGoing: (() -> Unit)?, onDone: (Int, Boolean) -> Unit) {
    var final by rememberSaveable { mutableIntStateOf(session.initialIntensity) }
    IntensityPicker(stringResource(R.string.how_strong_is_the_urge_now), final) { final = it }
    Muted(stringResource(R.string.it_was_x_when_you_started, session.initialIntensity))
    MainButton(stringResource(R.string.i_managed_the_urge)) { onDone(final, true) }
    SideButton(stringResource(R.string.it_became_a_setback)) { onDone(final, false) }
    if (keepGoing != null) SideButton(stringResource(R.string.keep_going), onClick = keepGoing)
}
