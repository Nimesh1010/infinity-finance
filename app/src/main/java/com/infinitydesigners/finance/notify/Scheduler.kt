package com.infinitydesigners.finance.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.infinitydesigners.finance.FinanceApp
import com.infinitydesigners.finance.core.AlertLevel
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.Ledger
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.data.AppSettings
import com.infinitydesigners.finance.data.FinanceRepository
import com.infinitydesigners.finance.data.toEntry
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * WorkManager survives reboots and respects battery restrictions. Notifications are therefore
 * delivered close to, but not guaranteed exactly at, the configured times.
 */
object Scheduler {
    private const val PERIODIC = "finance_hourly_check"
    private const val NEXT = "finance_next_reminder"

    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<CheckWorker>(1, TimeUnit.HOURS).build()
        )
        scheduleNext(context)
    }

    /** One-time work timed for the next morning / evening reminder for better punctuality. */
    fun scheduleNext(context: Context) {
        val s = runBlocking { (context.applicationContext as FinanceApp).repo.settings() }
        val now = LocalDateTime.now(Money.ZONE)
        val candidates = mutableListOf<LocalDateTime>()
        for (mins in listOf(s.morningMinutes, s.eveningMinutes)) {
            var t = now.toLocalDate().atStartOfDay().plusMinutes(mins.toLong())
            if (!t.isAfter(now)) t = t.plusDays(1)
            candidates += t
        }
        val next = candidates.minOrNull() ?: return
        val delay = ChronoUnit.MILLIS.between(now, next).coerceAtLeast(60_000)
        WorkManager.getInstance(context).enqueueUniqueWork(
            NEXT, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<CheckWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
        )
    }
}

class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinanceApp
        return try {
            if (app.repo.settings().setupDone) Checks.run(app.repo)
            Scheduler.scheduleNext(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

object Checks {
    suspend fun run(repo: FinanceRepository) {
        val s = repo.settings()
        val now = LocalDateTime.now(Money.ZONE)
        val today = now.toLocalDate()
        val d = repo.computeDashboard(today)
        repo.snapshotNetWorth(d)
        val minutes = now.hour * 60 + now.minute
        val day = today.toEpochDay()

        suspend fun once(key: String, block: suspend () -> Unit) {
            if (s.raw(key) == null) { block(); repo.putSetting(key, "1") }
        }

        if (s.morningEnabled && minutes >= s.morningMinutes && minutes < s.morningMinutes + 240) once("sent_morning_$day") {
            val extra = if (d.r.adaptiveDaily != d.r.strictDaily) " (adaptive: ${Money.format(d.r.adaptiveDaily, decimals = false)})" else ""
            repo.log(Channels.REMINDERS, AlertLevel.GREEN, "Good morning",
                "Good morning. Today's spending allowance is ${Money.format(d.allowance, decimals = false)}$extra.", push = true)
        }
        if (s.eveningEnabled && minutes >= s.eveningMinutes) once("sent_evening_$day") {
            val tail = if (d.deficitToday > 0) "Over by ${Money.format(d.deficitToday, decimals = false)}." else "${Money.format(d.remainingToday, decimals = false)} remaining."
            repo.log(Channels.REMINDERS, d.level, "Today's spending summary",
                "Today's spending summary: ${Money.format(d.r.todayCounted, decimals = false)} spent. $tail", push = true)
        }

        if (s.weeklyEnabled && today.dayOfWeek == DayOfWeek.MONDAY && minutes >= s.morningMinutes) once("sent_weekly_$day") {
            val from = today.minusDays(7); val to = today.minusDays(1)
            val e = repo.entriesBetween(from, to).map { it.toEntry() }
            val total = Ledger.spending(e)
            val cats = repo.dao.categories().associateBy { it.id }
            val top = e.groupBy { it.categoryId }.mapValues { Ledger.spending(it.value) }.maxByOrNull { it.value }
            val within = (0L until 7L).count { i ->
                val dd = from.plusDays(i).toEpochDay()
                Ledger.spending(e.filter { it.epochDay == dd && !it.isCompulsory && !it.isEmergency }) <= d.r.strictDaily
            }
            repo.log(Channels.REMINDERS, AlertLevel.GREEN, "Weekly summary",
                "Last week: ${Money.format(total, decimals = false)} spent, average ${Money.format(total / 7, decimals = false)}/day. " +
                    "Largest category: ${top?.key?.let { cats[it]?.name } ?: "—"}. Days within budget: $within/7. " +
                    "Remaining this month: ${Money.format(d.r.monthRemaining, decimals = false)}.", push = true)
        }

        if (s.monthlyEnabled && today.dayOfMonth == 1 && minutes >= s.morningMinutes) once("sent_monthly_$day") {
            val pm = YearMonth.from(today).minusMonths(1)
            val e = repo.entriesBetween(pm.atDay(1), pm.atEndOfMonth())
            val le = e.map { it.toEntry() }
            val spent = Ledger.spending(le); val income = Ledger.income(le)
            val emergency = Ledger.spending(le) { it.isEmergency }
            val budget = repo.dao.monthBudget(pm.toString())?.limitAmount ?: s.defaultBudget
            val invested = e.filter { it.type == "INVEST_OUT" }.sumOf { it.amount }
            val prevNw = repo.dao.snapshotsFlowOnce(pm.atDay(1).toEpochDay())
            val nwChange = if (prevNw != null) " Net worth change: ${Money.format(d.netWorth - (prevNw.assets - prevNw.liabilities), decimals = false)}." else ""
            repo.log(Channels.REMINDERS, AlertLevel.GREEN, "${pm.format(Dates.MONTH)} summary",
                "Income ${Money.format(income, decimals = false)}, spending ${Money.format(spent, decimals = false)} of ${Money.format(budget, decimals = false)} " +
                    "(${Money.pctString(Money.ratioPct(spent, budget))}). Emergencies ${Money.format(emergency, decimals = false)}. " +
                    "Invested ${Money.format(invested, decimals = false)}.$nwChange Please also confirm your money market interest rate.", push = true)
        }

        if (s.paymentReminders) {
            val offsets = mutableSetOf<Long>()
            for (u in d.upcoming) {
                val c = u.commitment ?: continue
                if (!c.reminderEnabled) continue
                val daysTo = u.occurrence.dueEpochDay - day
                val list = c.reminderDays.split(",").mapNotNull { it.trim().toLongOrNull() }
                val name = c.name
                val amt = Money.format(u.occurrence.expectedAmount, decimals = false)
                when {
                    daysTo in list -> once("rem_${u.occurrence.id}_$daysTo") {
                        repo.log(Channels.PAYMENTS, AlertLevel.YELLOW, "$name due in $daysTo day${if (daysTo == 1L) "" else "s"}",
                            "$name ($amt) is due on ${Dates.fmtDay(u.occurrence.dueEpochDay)}." + if (c.automatic) " Automatic payment — confirm once debited." else "", push = true)
                    }
                    daysTo == 0L -> once("rem_${u.occurrence.id}_0") {
                        repo.log(Channels.PAYMENTS, AlertLevel.ORANGE, "$name due today", "$name ($amt) is due today. Mark it paid once completed.", push = true)
                    }
                    daysTo < 0 -> once("rem_${u.occurrence.id}_overdue") {
                        repo.log(Channels.PAYMENTS, AlertLevel.RED, "$name overdue", "$name ($amt) was due on ${Dates.fmtDay(u.occurrence.dueEpochDay)} and is not marked paid.", push = true)
                    }
                }
                offsets += daysTo
            }
        }

        if (s.investmentReminders) {
            val list = s.maturityReminderDays.split(",").mapNotNull { it.trim().toLongOrNull() }
            for (v in d.investments.filter { it.isFd && it.isActive }) {
                val left = v.daysLeft ?: continue
                if (left in list || left == 0L) once("mat_${v.inv.id}_$left") {
                    repo.log(Channels.INVESTMENTS, AlertLevel.YELLOW,
                        if (left == 0L) "${v.inv.name} matures today" else "${v.inv.name} matures in $left days",
                        "Expected maturity value ${Money.format(v.expectedMaturity)} on ${v.maturityDate?.let { Dates.fmt(it) }}. Decide: renew, renew with interest, or withdraw.", push = true)
                }
            }
            for (v in d.investments.filter { !it.isFd && it.isActive && it.belowMinimum }) {
                once("mm_min_${v.inv.id}_${YearMonth.from(today)}") {
                    repo.log(Channels.INVESTMENTS, AlertLevel.ORANGE, "${v.inv.name} below minimum",
                        "Balance ${Money.format(v.currentValue)} is below the minimum interest-earning balance of ${Money.format(v.inv.minimumBalance)}.", push = true)
                }
            }
        }
        if (s.paymentReminders) {
            for (a in d.accounts.filter { it.account.type == com.infinitydesigners.finance.data.AccountType.LENT && it.balance > 0 }) {
                val due = s.raw(repo.dueKey(a.account.id))?.toLongOrNull() ?: continue
                val left = due - day
                val owed = Money.format(a.balance, decimals = false)
                val name = a.account.name
                when {
                    left == 3L || left == 1L -> once("lend_${a.account.id}_${due}_$left") {
                        repo.log(Channels.PAYMENTS, AlertLevel.YELLOW, "$name repays in $left day${if (left == 1L) "" else "s"}",
                            "$name promised to repay $owed on ${Dates.fmtDay(due)}.", push = true)
                    }
                    left == 0L -> once("lend_${a.account.id}_${due}_0") {
                        repo.log(Channels.PAYMENTS, AlertLevel.ORANGE, "$name repays today", "$name promised to repay $owed today.", push = true)
                    }
                    left < 0L -> once("lend_${a.account.id}_${due}_late") {
                        repo.log(Channels.PAYMENTS, AlertLevel.RED, "$name is late repaying",
                            "$name promised to repay $owed on ${Dates.fmtDay(due)}. It is still outstanding.", push = true)
                    }
                }
            }
        }
        if (s.raw(AppSettings.K.SETUP_DONE) == null) return
    }
}
