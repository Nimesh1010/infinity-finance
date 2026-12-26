package com.infinitygroup.discipline.ui.components

import androidx.compose.ui.res.stringResource
import com.infinitygroup.discipline.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmokeFree
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.infinitygroup.discipline.core.DayPart
import com.infinitygroup.discipline.core.DayRating
import com.infinitygroup.discipline.core.HabitCategory
import com.infinitygroup.discipline.core.HabitStatus
import com.infinitygroup.discipline.core.MeasurementType
import com.infinitygroup.discipline.core.Trigger
import com.infinitygroup.discipline.core.UrgeActivity
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LONG = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.UK)
private val SHORT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

fun longDate(date: LocalDate): String = date.format(LONG)
fun shortDate(date: LocalDate): String = date.format(SHORT)

fun clock(minute: Int): String {
    val h = minute / 60
    return "%d:%02d %s".format(Locale.UK, if (h % 12 == 0) 12 else h % 12, minute % 60, if (h < 12) "AM" else "PM")
}

/** Shows 8.0 as "8" and 7.5 as "7.5". */
fun number(value: Double): String = java.math.BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

fun hundredths(value: Long): String {
    val text = number(kotlin.math.abs(value) / 100.0).split(".")
    return (if (value < 0) "−" else "") + "%,d".format(Locale.UK, text[0].toLong()) + if (text.size > 1) "." + text[1] else ""
}

fun parseNumber(text: String): Double? = text.replace(",", "").trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

@Composable
fun dayCount(days: Int): String = if (days == 1) stringResource(R.string.n1_day) else stringResource(R.string.x_days, days)

@Composable
fun elapsed(d: Duration): String {
    val days = d.toDays()
    val hours = d.toHours() % 24
    val minutes = d.toMinutes() % 60
    return when {
        days > 0 -> stringResource(R.string.x_d_x_h_x_m, days, hours, minutes)
        hours > 0 -> stringResource(R.string.x_h_x_m, hours, minutes)
        else -> stringResource(R.string.x_m, minutes)
    }
}

@Composable
fun DayRating.label(): String = when (this) {
    DayRating.EXCEPTIONAL -> stringResource(R.string.exceptional)
    DayRating.EXCELLENT -> stringResource(R.string.excellent)
    DayRating.STRONG -> stringResource(R.string.strong)
    DayRating.IMPROVING -> stringResource(R.string.improving)
    DayRating.ATTENTION -> stringResource(R.string.needs_attention)
    DayRating.RESET -> stringResource(R.string.reset_and_review)
}

@Composable
fun HabitStatus.label(): String = when (this) {
    HabitStatus.PENDING -> stringResource(R.string.pending)
    HabitStatus.COMPLETED -> stringResource(R.string.completed)
    HabitStatus.PARTIAL -> stringResource(R.string.partially_completed)
    HabitStatus.MISSED -> stringResource(R.string.missed)
    HabitStatus.EXCUSED -> stringResource(R.string.excused)
    HabitStatus.NOT_SCHEDULED -> stringResource(R.string.not_scheduled)
}

@Composable
fun HabitCategory.label(): String = when (this) {
    HabitCategory.HEALTH -> stringResource(R.string.health)
    HabitCategory.FITNESS -> stringResource(R.string.fitness)
    HabitCategory.PRODUCTIVITY -> stringResource(R.string.productivity)
    HabitCategory.FINANCE -> stringResource(R.string.finance)
    HabitCategory.RECOVERY -> stringResource(R.string.recovery)
    HabitCategory.EDUCATION -> stringResource(R.string.education)
    HabitCategory.RELATIONSHIPS -> stringResource(R.string.relationships)
    HabitCategory.PERSONAL -> stringResource(R.string.personal_development)
    HabitCategory.CUSTOM -> stringResource(R.string.custom)
}

@Composable
fun MeasurementType.label(): String = when (this) {
    MeasurementType.YES_NO -> stringResource(R.string.yes_or_no)
    MeasurementType.DURATION -> stringResource(R.string.duration)
    MeasurementType.QUANTITY -> stringResource(R.string.quantity)
    MeasurementType.MINIMUM -> stringResource(R.string.minimum_target)
    MeasurementType.MAXIMUM -> stringResource(R.string.maximum_limit)
    MeasurementType.AVOIDANCE -> stringResource(R.string.avoidance)
    MeasurementType.SCHEDULED -> stringResource(R.string.scheduled_activity)
}

val MeasurementType.hasTarget get() = this in listOf(MeasurementType.DURATION, MeasurementType.QUANTITY, MeasurementType.MINIMUM, MeasurementType.MAXIMUM)

@Composable
fun Trigger.label(): String = when (this) {
    Trigger.BOREDOM -> stringResource(R.string.boredom)
    Trigger.STRESS -> stringResource(R.string.stress)
    Trigger.LONELINESS -> stringResource(R.string.loneliness)
    Trigger.BEDTIME -> stringResource(R.string.bedtime)
    Trigger.SOCIAL_MEDIA -> stringResource(R.string.social_media)
    Trigger.FRIENDS -> stringResource(R.string.friends)
    Trigger.FATIGUE -> stringResource(R.string.fatigue)
    Trigger.ALCOHOL -> stringResource(R.string.alcohol)
    Trigger.ROUTINE -> stringResource(R.string.habit_or_routine)
    Trigger.OTHER -> stringResource(R.string.other)
}

@Composable
fun UrgeActivity.label(): String = when (this) {
    UrgeActivity.WATER -> stringResource(R.string.drink_water)
    UrgeActivity.LEAVE_ROOM -> stringResource(R.string.leave_the_current_room)
    UrgeActivity.WALK -> stringResource(R.string.take_a_short_walk)
    UrgeActivity.BREATHING -> stringResource(R.string.practise_slow_breathing)
    UrgeActivity.REASONS -> stringResource(R.string.read_my_reasons_for_quitting)
    UrgeActivity.PRODUCTIVE -> stringResource(R.string.start_a_productive_activity)
    UrgeActivity.CONTACT -> stringResource(R.string.contact_a_trusted_person)
}

@Composable
fun DayPart.label(): String = when (this) {
    DayPart.MORNING -> stringResource(R.string.morning_5_am_to_noon)
    DayPart.AFTERNOON -> stringResource(R.string.afternoon_noon_to_5_pm)
    DayPart.EVENING -> stringResource(R.string.evening_5_pm_to_9_pm)
    DayPart.NIGHT -> stringResource(R.string.night_9_pm_to_5_am)
}

val HabitIcons: Map<String, ImageVector> = linkedMapOf(
    "check" to Icons.Outlined.Check, "sun" to Icons.Outlined.WbSunny, "moon" to Icons.Outlined.Bedtime,
    "smoke_free" to Icons.Outlined.SmokeFree, "shield" to Icons.Outlined.Shield, "fitness" to Icons.Outlined.FitnessCenter,
    "food" to Icons.Outlined.Restaurant, "focus" to Icons.Outlined.CenterFocusStrong, "phone" to Icons.Outlined.PhoneAndroid,
    "wallet" to Icons.Outlined.AccountBalanceWallet, "plan" to Icons.AutoMirrored.Outlined.EventNote,
    "water" to Icons.Outlined.WaterDrop, "walk" to Icons.AutoMirrored.Outlined.DirectionsWalk,
    "book" to Icons.AutoMirrored.Outlined.MenuBook, "study" to Icons.Outlined.School, "work" to Icons.Outlined.WorkOutline,
    "calm" to Icons.Outlined.SelfImprovement, "heart" to Icons.Outlined.FavoriteBorder, "people" to Icons.Outlined.Groups,
    "create" to Icons.Outlined.Brush,
)

fun habitIcon(key: String): ImageVector = HabitIcons[key] ?: Icons.Outlined.Check
