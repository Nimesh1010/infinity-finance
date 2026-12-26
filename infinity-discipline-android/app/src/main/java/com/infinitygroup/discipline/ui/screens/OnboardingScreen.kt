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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

/** Text state for every profile field, shared by onboarding and Personal details. */
class ProfileForm(
    val name: MutableState<String>, val age: MutableState<String>, val height: MutableState<String>, val weight: MutableState<String>,
    val targetWeight: MutableState<String>, val currency: MutableState<String>, val wake: MutableState<Int>, val bed: MutableState<Int>,
    val sleep: MutableState<String>, val work: MutableState<String>, val gym: MutableState<Int?>, val gymDays: MutableState<Int>,
    val goals: MutableState<String>, val income: MutableState<String>, val savings: MutableState<String>, val limit: MutableState<String>, val longTerm: MutableState<String>,
) {
    private fun num(s: MutableState<String>, max: Double) = parseNumber(s.value)?.takeIf { it > 0 && it <= max }
    fun ok(s: MutableState<String>, max: Double) = s.value.isBlank() || num(s, max) != null
    fun moneyOk(s: MutableState<String>) = s.value.isBlank() || Money.parse(s.value) != null

    val valid get() = ok(age, 120.0) && ok(height, 260.0) && ok(weight, 500.0) && ok(targetWeight, 500.0) && ok(sleep, 14.0) && ok(work, 24.0) &&
        listOf(income, savings, limit, longTerm).all(::moneyOk)

    /** Anything blank or invalid is simply left out. */
    fun apply(base: UserProfile) = base.copy(
        name = name.value.trim(), age = num(age, 120.0)?.toInt(), heightCm = num(height, 260.0), weightKg = num(weight, 500.0),
        targetWeightKg = num(targetWeight, 500.0), currency = currency.value.trim().uppercase().ifBlank { "LKR" }, wakeMinute = wake.value, bedMinute = bed.value,
        sleepTargetHours = num(sleep, 14.0) ?: base.sleepTargetHours, workingHours = num(work, 24.0), gymMinute = gym.value, gymDays = gymDays.value,
        personalGoals = goals.value.trim(), monthlyIncomeMinor = Money.parse(income.value), monthlySavingsMinor = Money.parse(savings.value),
        monthlyLimitMinor = Money.parse(limit.value), longTermSavingsMinor = Money.parse(longTerm.value),
    )

    fun fill(p: UserProfile) {
        name.value = p.name; age.value = p.age?.toString().orEmpty(); height.value = p.heightCm?.let(::number).orEmpty()
        weight.value = p.weightKg?.let(::number).orEmpty(); targetWeight.value = p.targetWeightKg?.let(::number).orEmpty()
        currency.value = p.currency; wake.value = p.wakeMinute; bed.value = p.bedMinute; sleep.value = number(p.sleepTargetHours)
        work.value = p.workingHours?.let(::number).orEmpty(); gym.value = p.gymMinute; gymDays.value = p.gymDays; goals.value = p.personalGoals
        income.value = p.monthlyIncomeMinor?.let(Money::plain).orEmpty(); savings.value = p.monthlySavingsMinor?.let(Money::plain).orEmpty()
        limit.value = p.monthlyLimitMinor?.let(Money::plain).orEmpty(); longTerm.value = p.longTermSavingsMinor?.let(Money::plain).orEmpty()
    }
}

@Composable
fun rememberProfileForm(initial: UserProfile): ProfileForm {
    @Composable
    fun text(value: String) = rememberSaveable { mutableStateOf(value) }
    val wake = rememberSaveable { mutableStateOf(initial.wakeMinute) }
    val bed = rememberSaveable { mutableStateOf(initial.bedMinute) }
    val gym = rememberSaveable { mutableStateOf(initial.gymMinute) }
    val gymDays = rememberSaveable { mutableStateOf(initial.gymDays) }
    return ProfileForm(
        text(initial.name), text(initial.age?.toString().orEmpty()), text(initial.heightCm?.let(::number).orEmpty()),
        text(initial.weightKg?.let(::number).orEmpty()), text(initial.targetWeightKg?.let(::number).orEmpty()), text(initial.currency), wake, bed,
        text(number(initial.sleepTargetHours)), text(initial.workingHours?.let(::number).orEmpty()), gym, gymDays, text(initial.personalGoals),
        text(initial.monthlyIncomeMinor?.let(Money::plain).orEmpty()), text(initial.monthlySavingsMinor?.let(Money::plain).orEmpty()),
        text(initial.monthlyLimitMinor?.let(Money::plain).orEmpty()), text(initial.longTermSavingsMinor?.let(Money::plain).orEmpty()),
    )
}

@Composable
private fun NumberField(form: ProfileForm, label: String, state: MutableState<String>, max: Double, suffix: String, modifier: Modifier = Modifier) =
    Field(label, state.value, modifier, suffix = suffix, keyboard = KeyboardType.Decimal, error = if (form.ok(state, max)) null else stringResource(R.string.check_this_number)) { state.value = it }

@Composable
private fun MoneyField(form: ProfileForm, label: String, state: MutableState<String>) =
    Field(label, state.value, suffix = form.currency.value, keyboard = KeyboardType.Decimal, error = if (form.moneyOk(state)) null else stringResource(R.string.check_this_amount)) { state.value = it }

@Composable
fun AboutFields(form: ProfileForm) {
    Field(stringResource(R.string.name), form.name.value) { form.name.value = it.take(40) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberField(form, stringResource(R.string.age), form.age, 120.0, "", Modifier.weight(1f))
        NumberField(form, stringResource(R.string.height), form.height, 260.0, "cm", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberField(form, stringResource(R.string.weight), form.weight, 500.0, "kg", Modifier.weight(1f))
        NumberField(form, stringResource(R.string.target_weight), form.targetWeight, 500.0, "kg", Modifier.weight(1f))
    }
}

@Composable
fun RhythmFields(form: ProfileForm) {
    Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
        TimeRow(stringResource(R.string.wake_up_time), form.wake.value) { form.wake.value = it }
        TimeRow(stringResource(R.string.bedtime), form.bed.value) { form.bed.value = it }
        TimeRow(stringResource(R.string.gym_time), form.gym.value, stringResource(R.string.not_set), { form.gym.value = null }) { form.gym.value = it }
    }
    FieldLabel(stringResource(R.string.gym_days))
    WeekdayPicker(form.gymDays.value) { form.gymDays.value = it }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberField(form, stringResource(R.string.sleep_target), form.sleep, 14.0, stringResource(R.string.hours), Modifier.weight(1f))
        NumberField(form, stringResource(R.string.work_per_day), form.work, 24.0, stringResource(R.string.hours), Modifier.weight(1f))
    }
}

@Composable
fun MoneyFields(form: ProfileForm) {
    Field(stringResource(R.string.currency), form.currency.value, placeholder = "LKR") { form.currency.value = it.filter(Char::isLetter).uppercase().take(4) }
    MoneyField(form, stringResource(R.string.monthly_income), form.income)
    MoneyField(form, stringResource(R.string.monthly_savings_target), form.savings)
    MoneyField(form, stringResource(R.string.monthly_spending_limit), form.limit)
    MoneyField(form, stringResource(R.string.long_term_savings_target), form.longTerm)
}

private const val LAST_STEP = 6

@Composable
fun OnboardingScreen() {
    val vm = infinityViewModel(::OnboardingViewModel)
    val ctx = LocalContext.current
    val form = rememberProfileForm(UserProfile())
    val defaults = remember { Seed.habits(ctx, UserProfile()).filter { it.key !in listOf("smoking", "pornography") } }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var habits by rememberSaveable { mutableStateOf(ArrayList(defaults.map { it.key })) }
    var trackers by rememberSaveable { mutableStateOf(ArrayList<TrackerType>()) }
    var cigarettes by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var reminders by rememberSaveable { mutableStateOf(false) }
    var imported by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var finishing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) imported = runCatching {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            require(text.size < 100_000)
            val preset = PresetImporter.parse(String(text), UserProfile())
            form.fill(preset.profile)
            trackers = ArrayList(preset.trackers)
            cigarettes = preset.cigarettesPerDay.orEmpty()
            step = 1
        }.isSuccess
    }
    val ask = rememberNotificationRequest { reminders = it }
    BackHandler(step > 0) { step-- }

    val baselineOk = cigarettes.isBlank() || cigarettes.toBigDecimalOrNull()?.let { it.signum() > 0 && it < java.math.BigDecimal(1000) } == true
    val priceOk = price.isBlank() || Money.parse(price) != null
    val valid = when (step) { 1, 2, 4 -> form.valid; 5 -> baselineOk && priceOk; else -> true }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 24.dp)) {
        if (step == 0) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                InfinityMark(width = 132.dp, stroke = 6.dp)
                Spacer(Modifier.height(36.dp))
                Text(stringResource(R.string.master_your_habits_master_your_life), style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(16.dp))
                Muted(stringResource(R.string.set_your_own_standards_record_each))
            }
            if (imported == false) Text(stringResource(R.string.that_file_could_not_be_read), color = LocalPalette.current.negative, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            MainButton(stringResource(R.string.get_started)) { step = 1 }
            Spacer(Modifier.height(10.dp))
            SideButton(stringResource(R.string.import_a_setup_file)) { vm.expectReturn(); picker.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
            Spacer(Modifier.height(20.dp))
        } else {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                ThinBar(step / LAST_STEP.toFloat(), Modifier.weight(1f))
                TextButton({ if (step < LAST_STEP) step++ }, enabled = step < LAST_STEP) { Text(stringResource(R.string.skip)) }
            }
            key(step) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Spacer(Modifier.height(8.dp))
                    when (step) {
                        1 -> {
                            Heading(stringResource(R.string.about_you), if (imported == true) stringResource(R.string.your_setup_file_is_loaded_check) else stringResource(R.string.all_of_this_is_optional))
                            AboutFields(form)
                        }
                        2 -> { Heading(stringResource(R.string.your_daily_rhythm), stringResource(R.string.used_for_reminders_and_quiet_hours)); RhythmFields(form) }
                        3 -> {
                            Heading(stringResource(R.string.habits_to_develop), stringResource(R.string.these_make_up_your_daily_score))
                            defaults.forEach { habit ->
                                val on = habit.key in habits
                                Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                                    ToggleRow(habit.name, stringResource(R.string.x_points, habit.weight), on) { habits = ArrayList(if (on) habits - habit.key else habits + habit.key) }
                                }
                            }
                        }
                        4 -> {
                            Heading(stringResource(R.string.money_and_goals), stringResource(R.string.leave_anything_blank_the_amounts_are))
                            MoneyFields(form)
                            Field(stringResource(R.string.main_personal_goals), form.goals.value, lines = 3) { form.goals.value = it.take(500) }
                        }
                        5 -> {
                            Heading(stringResource(R.string.habits_to_eliminate), stringResource(R.string.choose_any_you_want_to_track))
                            Pills(TrackerType.entries.filter { it != TrackerType.CUSTOM }, { it in trackers }, { Seed.trackerName(ctx, it) }) { t ->
                                trackers = ArrayList(if (t in trackers) trackers - t else trackers + t)
                            }
                            if (TrackerType.SMOKING in trackers) {
                                Field(stringResource(R.string.previous_cigarettes_per_day), cigarettes, keyboard = KeyboardType.Decimal, error = if (baselineOk) null else stringResource(R.string.enter_a_number_above_0)) { cigarettes = it }
                                Field(stringResource(R.string.price_of_one_cigarette), price, suffix = form.currency.value, keyboard = KeyboardType.Decimal, error = if (priceOk) null else stringResource(R.string.check_this_amount)) { price = it }
                                Muted(stringResource(R.string.tracking_starts_now_you_can_set))
                            }
                        }
                        else -> {
                            Heading(stringResource(R.string.stay_on_course), stringResource(R.string.five_short_prompts_a_day_never))
                            Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                                ToggleRow(stringResource(R.string.daily_prompts), stringResource(R.string.android_will_ask_for_permission), reminders) { if (it) ask() else reminders = false }
                            }
                            Muted(stringResource(R.string.to_protect_the_app_with_a))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            MainButton(if (step == LAST_STEP) stringResource(R.string.begin) else stringResource(R.string.continue_label), Modifier.padding(vertical = 16.dp), enabled = valid && !finishing) {
                if (step < LAST_STEP) step++ else {
                    finishing = true
                    vm.finish(ctx, form.apply(UserProfile()), habits.toSet(), trackers.toSet(), if (baselineOk) cigarettes else "", Money.parse(price), reminders)
                }
            }
        }
    }
}

@Composable
private fun Heading(title: String, about: String) {
    Text(title, style = MaterialTheme.typography.headlineLarge)
    Muted(about)
    Spacer(Modifier.height(4.dp))
}
