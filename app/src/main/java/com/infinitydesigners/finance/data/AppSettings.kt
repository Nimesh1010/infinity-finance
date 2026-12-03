package com.infinitydesigners.finance.data

import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.Thresholds

/** Typed view over the key/value settings table. Sensitive values (PIN) live in the Keystore store. */
class AppSettings(private val m: Map<String, String>) {
    private fun s(k: String, d: String) = m[k] ?: d
    private fun b(k: String, d: Boolean) = m[k]?.toBooleanStrictOrNull() ?: d
    private fun l(k: String, d: Long) = m[k]?.toLongOrNull() ?: d
    private fun i(k: String, d: Int) = m[k]?.toIntOrNull() ?: d

    val setupDone get() = b(K.SETUP_DONE, false)
    val defaultBudget get() = l(K.DEFAULT_BUDGET, Money.major(100_000))
    val defaultReserve get() = l(K.DEFAULT_RESERVE, 0)
    val adaptiveMode get() = s(K.BUDGET_MODE, "STRICT") == "ADAPTIVE"
    val thresholds get() = Thresholds(
        l(K.T_YELLOW, 50 * Money.RATE_SCALE), l(K.T_ORANGE, 75 * Money.RATE_SCALE),
        l(K.T_RED, 90 * Money.RATE_SCALE), l(K.T_CRITICAL, 100 * Money.RATE_SCALE),
    )
    val fxFeePct get() = l(K.FX_FEE, 0)
    val cardMarkupPct get() = l(K.CARD_MARKUP, 0)
    val morningEnabled get() = b(K.MORNING_ON, true)
    val morningMinutes get() = i(K.MORNING_AT, 7 * 60)
    val eveningEnabled get() = b(K.EVENING_ON, true)
    val eveningMinutes get() = i(K.EVENING_AT, 21 * 60)
    val weeklyEnabled get() = b(K.WEEKLY_ON, true)
    val monthlyEnabled get() = b(K.MONTHLY_ON, true)
    val paymentReminders get() = b(K.PAYMENT_REM_ON, true)
    val investmentReminders get() = b(K.INV_REM_ON, true)
    val dailyAlerts get() = b(K.DAILY_ALERTS_ON, true)
    val monthlyAlerts get() = b(K.MONTHLY_ALERTS_ON, true)
    val vibrate get() = b(K.VIBRATE, true)
    val theme get() = s(K.THEME, "LIGHT")
    val lockEnabled get() = b(K.LOCK_ON, false)
    val lockTimeoutSec get() = i(K.LOCK_TIMEOUT, 60)
    val blockScreenshots get() = b(K.BLOCK_SCREENSHOTS, false)
    val hideValues get() = b(K.HIDE_VALUES, false)
    val discretionaryTargetPct get() = i(K.DISC_TARGET, 10)
    val defaultAccountId get() = m[K.DEFAULT_ACCOUNT]?.toLongOrNull()
    val maturityReminderDays get() = s(K.MATURITY_DAYS, "30,14,7,3,1")
    val runwayCustom get() = l(K.RUNWAY_CUSTOM, Money.major(120_000))
    fun raw(k: String): String? = m[k]

    object K {
        const val SETUP_DONE = "setup_done"
        const val DEFAULT_BUDGET = "default_budget"
        const val DEFAULT_RESERVE = "default_reserve"
        const val BUDGET_MODE = "budget_mode"
        const val T_YELLOW = "t_yellow"; const val T_ORANGE = "t_orange"; const val T_RED = "t_red"; const val T_CRITICAL = "t_critical"
        const val FX_FEE = "fx_fee"; const val CARD_MARKUP = "card_markup"
        const val MORNING_ON = "morning_on"; const val MORNING_AT = "morning_at"
        const val EVENING_ON = "evening_on"; const val EVENING_AT = "evening_at"
        const val WEEKLY_ON = "weekly_on"; const val MONTHLY_ON = "monthly_on"
        const val PAYMENT_REM_ON = "payment_rem_on"; const val INV_REM_ON = "inv_rem_on"
        const val DAILY_ALERTS_ON = "daily_alerts_on"; const val MONTHLY_ALERTS_ON = "monthly_alerts_on"
        const val VIBRATE = "vibrate"; const val THEME = "theme"
        const val LOCK_ON = "lock_on"; const val LOCK_TIMEOUT = "lock_timeout"
        const val BLOCK_SCREENSHOTS = "block_screenshots"; const val HIDE_VALUES = "hide_values"
        const val DISC_TARGET = "disc_target"; const val DEFAULT_ACCOUNT = "default_account"
        const val MATURITY_DAYS = "maturity_days"; const val RUNWAY_CUSTOM = "runway_custom"
    }
}
