package com.infinitydesigners.finance.data

import android.content.Context
import com.infinitydesigners.finance.BuildConfig
import com.infinitydesigners.finance.core.AlertLevel
import com.infinitydesigners.finance.core.BudgetInput
import com.infinitydesigners.finance.core.BudgetMath
import com.infinitydesigners.finance.core.Compounding
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.HealthInput
import com.infinitydesigners.finance.core.HealthScore
import com.infinitydesigners.finance.core.InterestMath
import com.infinitydesigners.finance.core.Ledger
import com.infinitydesigners.finance.core.LedgerEntry
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.TxnType
import com.infinitydesigners.finance.notify.Channels
import com.infinitydesigners.finance.notify.Notifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

class FinanceRepository(private val context: Context, db: AppDatabase) {
    val dao: FinanceDao = db.dao()
    private val writeLock = Mutex()

    // ------------------------------------------------------------------ settings

    val settingsFlow: Flow<AppSettings> = dao.settingsFlow().map { list -> AppSettings(list.associate { it.key to it.value }) }
    suspend fun settings(): AppSettings = AppSettings(dao.settings().associate { it.key to it.value })
    suspend fun putSetting(k: String, v: String) = dao.putSetting(SettingEntity(k, v))

    // ------------------------------------------------------------------ change stream

    private val dateTicker: Flow<LocalDate> = flow {
        while (true) { emit(Dates.today()); delay(30_000) }
    }.distinctUntilChanged()

    /** Emits whenever any table that affects the dashboard changes, or the date rolls over. */
    val changes: Flow<Unit> = merge(
        dao.txnsFlow().map { }, dao.accountsFlow().map { }, dao.commitmentsFlow().map { },
        dao.occurrencesFlow().map { }, dao.monthBudgetsFlow().map { }, dao.investmentsFlow().map { },
        dao.flowsFlow().map { }, dao.interestRatesFlow().map { }, dao.settingsFlow().map { }, dateTicker.map { },
    ).onStart { emit(Unit) }.conflate()

    @OptIn(ExperimentalCoroutinesApi::class)
    val dashboard: Flow<Dashboard> = changes.mapLatest { computeDashboard(Dates.today()) }

    // ------------------------------------------------------------------ setup / seed

    suspend fun completeSetup(s: SetupInput) = writeLock.withLock {
        if (settings().setupDone) return@withLock
        val today = Dates.today()
        val todayDay = today.toEpochDay()

        val bank = dao.upsertAccount(AccountEntity(name = if (BuildConfig.PERSONAL) "Commercial Bank savings" else "Bank account", type = AccountType.BANK, openingBalance = s.bankOpening, sortOrder = 0))
        dao.upsertAccount(AccountEntity(name = "Cash wallet", type = AccountType.CASH, openingBalance = s.cashOpening, sortOrder = 1))
        dao.upsertAccount(AccountEntity(name = "Credit card", type = AccountType.CREDIT_CARD, openingBalance = if (BuildConfig.PERSONAL) 16_555L else 0L, sortOrder = 2))
        val loanId = if (s.loanOutstanding > 0)
            dao.upsertAccount(AccountEntity(name = "Loan", type = AccountType.LOAN, openingBalance = -s.loanOutstanding, sortOrder = 3))
        else null

        val expenseNames = listOf(
            "Groceries", "Restaurants and takeaway", "Transport", "Fuel", "Bus and train tickets", "University",
            "Mobile reloads", "Internet", "Electricity", "Water", "Gym and fitness", "Supplements", "Healthcare",
            "Clothing", "Electronics", "Household expenses", "Entertainment", "Alcohol", "Cigarettes", "Gifts",
            "Pet care", "Hotels and accommodation", "Business expenses", "Software subscriptions", "Loan repayments",
            "Bank charges", "Emergency expenses", "Other",
        )
        val essential = setOf("Groceries", "Transport", "Fuel", "Bus and train tickets", "University", "Internet",
            "Electricity", "Water", "Healthcare", "Loan repayments", "Mobile reloads", "Household expenses")
        val incomeNames = listOf("Fiverr income", "Freelancing", "Direct client payments", "Business revenue", "Salary",
            "Fixed deposit interest", "Money market interest", "Bank savings interest", "Other income")
        val emergencyNames = listOf("University travel", "Unexpected transportation", "Healthcare", "Vehicle repairs",
            "Family emergencies", "Urgent household expenses", "Unexpected business obligations", "Other unavoidable expenses")
        dao.insertCategories(
            expenseNames.mapIndexed { i, n -> CategoryEntity(name = n, kind = CategoryKind.EXPENSE, sortOrder = i, essentialDefault = n in essential) } +
                incomeNames.mapIndexed { i, n -> CategoryEntity(name = n, kind = CategoryKind.INCOME, sortOrder = i) } +
                emergencyNames.mapIndexed { i, n -> CategoryEntity(name = n, kind = CategoryKind.EMERGENCY, sortOrder = i, essentialDefault = true) }
        )
        val cats = dao.categories().filter { it.kind == CategoryKind.EXPENSE }.associateBy { it.name }

        if (s.usdRate > 0) dao.insertRate(ExchangeRateEntity(currency = "USD", rate = s.usdRate, effectiveEpochDay = todayDay, source = "Initial setup"))

        // Share edition: no bills are preloaded. Personal edition: the owner's compulsory payments.
        if (BuildConfig.PERSONAL) {
            val monthStart = YearMonth.from(today).atDay(1).toEpochDay()
            fun c(name: String, cur: String, amt: Long, day: Int, cat: String) = CommitmentEntity(
                name = name, currency = cur, amount = amt, dueDay = day, startEpochDay = monthStart,
                categoryId = cats[cat]?.id, accountId = bank, loanAccountId = loanId,
            ).let { if (cat == "Loan repayments") it else it.copy(loanAccountId = null) }
            dao.upsertCommitment(c("Internet", "LKR", Money.major(7_500), 5, "Internet"))
            dao.upsertCommitment(c("ChatGPT subscription", "USD", Money.major(20), 10, "Software subscriptions"))
            dao.upsertCommitment(c("Claude AI subscription", "USD", Money.major(20), 10, "Software subscriptions"))
            dao.upsertCommitment(c("Google Drive", "LKR", Money.major(250), 15, "Software subscriptions"))
            dao.upsertCommitment(c("Loan repayment", "LKR", Money.major(22_000), 25, "Loan repayments"))
            listOf(3_000_000L, 5_000_000L, 10_000_000L).forEach {
                dao.upsertGoal(GoalEntity(name = "LKR ${it / 1_000_000} million", target = Money.major(it), monthlySavingAssumption = Money.major(50_000)))
            }
        }

        dao.upsertMonthBudget(MonthBudgetEntity(YearMonth.from(today).toString(), s.budget, s.emergencyReserve))

        // Investments are tracked separately from accounts: never duplicated in savings balances.
        if (s.fdPrincipal > 0 && s.fdDays > 0) {
        val fdId = dao.upsertInvestment(InvestmentEntity(
            name = "Fixed deposit – ${s.fdDays} days", bank = s.fdBank, type = InvType.FIXED_DEPOSIT,
            principal = s.fdPrincipal, startEpochDay = s.fdStart.toEpochDay(), durationDays = s.fdDays,
            rate = s.fdRate, payout = Payout.AT_MATURITY, whtPct = s.fdWht,
            renewalInstruction = "Decide at maturity",
        ))
        dao.insertInterestRate(InterestRateEntity(investmentId = fdId, effectiveEpochDay = s.fdStart.toEpochDay(), rate = s.fdRate))
        }
        if (s.mmOpening > 0) {
        val mmId = dao.upsertInvestment(InvestmentEntity(
            name = "Money market account", bank = s.fdBank, type = InvType.MONEY_MARKET,
            startEpochDay = todayDay, rate = s.mmRate, minimumBalance = s.mmMinimum,
        ))
        dao.insertFlow(InvestmentFlowEntity(investmentId = mmId, type = FlowType.DEPOSIT, amount = s.mmOpening, epochDay = todayDay, note = "Opening balance"))
        dao.insertInterestRate(InterestRateEntity(investmentId = mmId, effectiveEpochDay = todayDay, rate = s.mmRate))
        }

        val verified = LocalDate.of(2026, 11, 27).toEpochDay()
        val min = Money.major(500_000)
        listOf(100L to ("11.00" to "11.45"), 200L to ("10.50" to "10.75"), 300L to ("11.00" to "11.11"),
            400L to ("10.50" to "10.45"), 500L to ("10.50" to "10.31")).forEach { (d, r) ->
            dao.upsertPreset(FdPresetEntity(label = "$d days (special)", days = d, rate = Money.parseRate(r.first)!!,
                aer = Money.parseRate(r.second), verifiedEpochDay = verified, minDeposit = min, special = true))
        }
        listOf(1, 2, 3, 4, 6, 12, 24, 36, 48, 60).forEach { m ->
            dao.upsertPreset(FdPresetEntity(label = "$m month${if (m > 1) "s" else ""}", days = m * 30L,
                rate = 0, verifiedEpochDay = verified, minDeposit = 0, special = false))
        }

        putSetting(AppSettings.K.DEFAULT_BUDGET, s.budget.toString())
        putSetting(AppSettings.K.DEFAULT_RESERVE, s.emergencyReserve.toString())
        putSetting(AppSettings.K.DEFAULT_ACCOUNT, bank.toString())
        putSetting(AppSettings.K.SETUP_DONE, "true")
        ensureMonthInternal(YearMonth.from(today))
        ensureMonthInternal(YearMonth.from(today).plusMonths(1))
        Unit
    }

    // ------------------------------------------------------------------ months & commitments

    suspend fun ensureMonth(ym: YearMonth): MonthBudgetEntity = writeLock.withLock { ensureMonthInternal(ym) }

    /** Creates the month's budget period (copying defaults) and expected commitment occurrences. */
    private suspend fun ensureMonthInternal(ym: YearMonth): MonthBudgetEntity {
        val existing = dao.monthBudget(ym.toString())
        val s = settings()
        val budget = existing ?: MonthBudgetEntity(ym.toString(), s.defaultBudget, s.defaultReserve).also { dao.upsertMonthBudget(it) }
        for (c in dao.commitments().filter { it.active }) {
            val plan = installmentPlan(s, c.id)
            for (d in dueDatesIn(c, ym)) {
                if (plan == null) { dao.insertOccurrence(newOccurrence(c, d, s)); continue }
                val idx = ChronoUnit.MONTHS.between(YearMonth.from(LocalDate.ofEpochDay(c.startEpochDay)), ym)
                if (idx < 0 || idx >= plan.months) continue
                val amount = if (idx == plan.months - 1L) plan.total - c.amount * (plan.months - 1) else c.amount
                dao.insertOccurrence(OccurrenceEntity(commitmentId = c.id, dueEpochDay = d.toEpochDay(), currency = "LKR",
                    expectedOriginal = amount, fxRate = Money.RATE_SCALE, expectedAmount = amount))
            }
        }
        return budget
    }

    private suspend fun newOccurrence(c: CommitmentEntity, d: LocalDate, s: AppSettings): OccurrenceEntity {
        val rate = if (c.currency == "LKR") Money.RATE_SCALE else (dao.latestRate(c.currency)?.rate ?: Money.RATE_SCALE)
        val lkr = if (c.currency == "LKR") c.amount else Money.convertWithFees(c.amount, rate, s.fxFeePct, s.cardMarkupPct)
        return OccurrenceEntity(commitmentId = c.id, dueEpochDay = d.toEpochDay(), currency = c.currency,
            expectedOriginal = c.amount, fxRate = rate, expectedAmount = lkr)
    }

    fun dueDatesIn(c: CommitmentEntity, ym: YearMonth): List<LocalDate> {
        val start = LocalDate.ofEpochDay(c.startEpochDay)
        val first = ym.atDay(1); val last = ym.atEndOfMonth()
        if (last.isBefore(start.withDayOfMonth(1))) return emptyList()
        fun dayIn(m: YearMonth) = m.atDay(minOf(c.dueDay, m.lengthOfMonth()))
        val startYm = YearMonth.from(start)
        val monthsBetween = ChronoUnit.MONTHS.between(startYm, ym)
        return when (c.frequency) {
            Frequency.MONTHLY -> listOf(dayIn(ym))
            Frequency.QUARTERLY -> if (monthsBetween % 3 == 0L) listOf(dayIn(ym)) else emptyList()
            Frequency.ANNUALLY -> if (monthsBetween % 12 == 0L) listOf(dayIn(ym)) else emptyList()
            else -> {
                val step = if (c.frequency == Frequency.WEEKLY) 7L else maxOf(1, c.customDays).toLong()
                val out = mutableListOf<LocalDate>()
                val offset = ChronoUnit.DAYS.between(start, first)
                var d = if (offset <= 0) start else start.plusDays(((offset + step - 1) / step) * step)
                while (!d.isAfter(last)) { if (!d.isBefore(first)) out += d; d = d.plusDays(step) }
                out
            }
        }
    }

    /** Saves a commitment. Changes apply to future unpaid occurrences only; history is preserved. */
    suspend fun saveCommitment(c: CommitmentEntity) = writeLock.withLock {
        val id = if (c.id == 0L) dao.upsertCommitment(c) else { dao.upsertCommitment(c); c.id }
        val today = Dates.today()
        dao.deleteFutureUnpaid(id, today.toEpochDay())
        ensureMonthInternal(YearMonth.from(today))
        ensureMonthInternal(YearMonth.from(today).plusMonths(1))
    }

    suspend fun deleteCommitment(id: Long) = writeLock.withLock {
        dao.deleteFutureUnpaid(id, Long.MIN_VALUE)
        val c = dao.commitment(id) ?: return@withLock
        // Keep paid history by deactivating instead of deleting when payments exist.
        if (dao.occurrencesFor(id).any { it.status == OccStatus.PAID }) dao.upsertCommitment(c.copy(active = false))
        else dao.deleteCommitment(id)
    }

    suspend fun updateOccurrenceEstimate(o: OccurrenceEntity, newAmount: Long) = writeLock.withLock {
        dao.updateOccurrence(o.copy(expectedAmount = newAmount))
    }

    suspend fun skipOccurrence(o: OccurrenceEntity) = writeLock.withLock {
        dao.updateOccurrence(o.copy(status = if (o.status == OccStatus.SKIPPED) OccStatus.UNPAID else OccStatus.SKIPPED))
    }

    /** Confirms a payment: creates exactly one linked expense transaction. */
    suspend fun payOccurrence(o: OccurrenceEntity, actual: Long, accountId: Long?, date: LocalDate, note: String): Long {
        val before = computeDashboard(Dates.today())
        val id = writeLock.withLock {
            val c = dao.commitment(o.commitmentId)
            val txnId = dao.insertTxn(TxnEntity(
                type = TxnType.EXPENSE, amount = actual, currency = o.currency, originalAmount = o.expectedOriginal,
                fxRate = o.fxRate, dateTime = Dates.millisOf(date), epochDay = date.toEpochDay(), accountId = accountId,
                toAccountId = c?.loanAccountId, principalPart = if (c?.loanAccountId != null) actual else null,
                categoryId = c?.categoryId, merchant = c?.name ?: "Commitment", notes = note, isEssential = true,
                occurrenceId = o.id,
            ))
            dao.updateOccurrence(o.copy(status = OccStatus.PAID, actualAmount = actual, paidTxnId = txnId, paidAt = System.currentTimeMillis()))
            val plan = installmentPlan(settings(), o.commitmentId)
            if (c != null && plan != null && dao.occurrencesFor(c.id).count { it.status == OccStatus.PAID } >= plan.months) {
                dao.upsertCommitment(c.copy(active = false))
            }
            txnId
        }
        evaluateAlerts(before)
        return id
    }

    // ------------------------------------------------------------------ transactions

    suspend fun saveTxn(t: TxnEntity): Long {
        val before = computeDashboard(Dates.today())
        val id = writeLock.withLock {
            if (t.id == 0L) dao.insertTxn(t) else {
                dao.updateTxn(t)
                // Keep a linked commitment occurrence in sync with the edited actual amount.
                dao.occurrenceByTxn(t.id)?.let { dao.updateOccurrence(it.copy(actualAmount = t.amount)) }
                t.id
            }
        }
        evaluateAlerts(before)
        return id
    }

    suspend fun deleteTxn(id: Long) {
        val before = computeDashboard(Dates.today())
        writeLock.withLock {
            dao.occurrenceByTxn(id)?.let {
                dao.updateOccurrence(it.copy(status = OccStatus.UNPAID, actualAmount = null, paidTxnId = null, paidAt = null))
            }
            dao.deleteTxn(id)
        }
        evaluateAlerts(before)
    }

    suspend fun duplicateTxn(id: Long): Long? {
        val t = dao.txn(id) ?: return null
        val now = System.currentTimeMillis()
        return saveTxn(t.copy(id = 0, dateTime = now, epochDay = Dates.epochDay(now), occurrenceId = null,
            linkedTxnId = null, importRef = null, createdAt = now))
    }

    /** Money into an investment from an account: an asset transfer, never an expense. */
    suspend fun fundInvestment(invId: Long, accountId: Long, amount: Long, date: LocalDate) = writeLock.withLock {
        val inv = dao.investment(invId)
        dao.insertTxn(TxnEntity(type = TxnType.INVEST_OUT, amount = amount, dateTime = Dates.millisOf(date),
            epochDay = date.toEpochDay(), accountId = accountId, investmentId = invId, merchant = inv?.name ?: "Investment"))
        dao.insertFlow(InvestmentFlowEntity(investmentId = invId, type = FlowType.DEPOSIT, amount = amount, epochDay = date.toEpochDay(), note = "From account"))
        if (inv != null && inv.type == InvType.FIXED_DEPOSIT && inv.principal == 0L) dao.upsertInvestment(inv.copy(principal = amount))
    }

    suspend fun withdrawInvestment(invId: Long, accountId: Long, amount: Long, date: LocalDate) = writeLock.withLock {
        val inv = dao.investment(invId)
        dao.insertTxn(TxnEntity(type = TxnType.INVEST_IN, amount = amount, dateTime = Dates.millisOf(date),
            epochDay = date.toEpochDay(), accountId = accountId, investmentId = invId, merchant = inv?.name ?: "Investment"))
        dao.insertFlow(InvestmentFlowEntity(investmentId = invId, type = FlowType.WITHDRAWAL, amount = amount, epochDay = date.toEpochDay(), note = "To account"))
    }

    /** Records interest actually credited by the bank. */
    suspend fun creditInterest(invId: Long, gross: Long, tax: Long, date: LocalDate, toAccountId: Long?) = writeLock.withLock {
        val inv = dao.investment(invId) ?: return@withLock
        val net = gross - tax
        if (inv.type == InvType.MONEY_MARKET || toAccountId == null) {
            dao.insertFlow(InvestmentFlowEntity(investmentId = invId, type = FlowType.INTEREST, amount = gross, epochDay = date.toEpochDay(), note = "Interest credited"))
            if (tax > 0) dao.insertFlow(InvestmentFlowEntity(investmentId = invId, type = FlowType.TAX, amount = tax, epochDay = date.toEpochDay(), note = "Withholding tax"))
        } else {
            val catName = if (inv.type == InvType.FIXED_DEPOSIT) "Fixed deposit interest" else "Money market interest"
            val cat = dao.categories().firstOrNull { it.kind == CategoryKind.INCOME && it.name == catName }
            dao.insertTxn(TxnEntity(type = TxnType.INCOME, amount = net, grossAmount = gross, feeAmount = tax,
                dateTime = Dates.millisOf(date), epochDay = date.toEpochDay(), accountId = toAccountId,
                categoryId = cat?.id, investmentId = invId, merchant = inv.name))
        }
        dao.upsertInvestment(inv.copy(actualInterestReceived = (inv.actualInterestReceived ?: 0L) + net))
    }

    /** Tracking only: closes/renews an FD record. No real money is moved. */
    suspend fun matureFd(inv: InvestmentEntity, action: String, accountId: Long?, interestNet: Long, penalty: Long, date: LocalDate) {
        val principalBack = inv.principal - penalty
        when (action) {
            "WITHDRAW", "CLOSE_EARLY" -> {
                if (accountId != null) {
                    withdrawInvestment(inv.id, accountId, principalBack, date)
                    if (interestNet > 0) creditInterest(inv.id, interestNet, 0, date, accountId)
                }
                writeLock.withLock {
                    if (penalty > 0) dao.insertFlow(InvestmentFlowEntity(investmentId = inv.id, type = FlowType.PENALTY, amount = penalty, epochDay = date.toEpochDay(), note = "Early withdrawal penalty"))
                    val latest = dao.investment(inv.id) ?: inv
                    dao.upsertInvestment(latest.copy(status = if (action == "CLOSE_EARLY") InvStatus.CLOSED else InvStatus.MATURED))
                }
            }
            "RENEW_PRINCIPAL", "RENEW_ALL" -> {
                if (action == "RENEW_PRINCIPAL" && interestNet > 0 && accountId != null) creditInterest(inv.id, interestNet, 0, date, accountId)
                writeLock.withLock {
                    val newPrincipal = if (action == "RENEW_ALL") inv.principal + interestNet else inv.principal
                    val latest = dao.investment(inv.id) ?: inv
                    dao.upsertInvestment(latest.copy(status = InvStatus.RENEWED))
                    val newId = dao.upsertInvestment(inv.copy(id = 0, principal = newPrincipal, startEpochDay = date.toEpochDay(),
                        status = InvStatus.ACTIVE, actualInterestReceived = null, actualMaturityAmount = null,
                        name = inv.name.substringBefore(" (renewed").plus(" (renewed ${Dates.fmt(date)})")))
                    dao.insertInterestRate(InterestRateEntity(investmentId = newId, effectiveEpochDay = date.toEpochDay(), rate = inv.rate))
                }
            }
        }
    }

    suspend fun addRate(currency: String, rate: Long, date: LocalDate, source: String) = writeLock.withLock {
        dao.insertRate(ExchangeRateEntity(currency = currency.uppercase(), rate = rate, effectiveEpochDay = date.toEpochDay(), source = source))
        // Future unpaid foreign-currency commitments pick up the new rate; paid history keeps its own.
        val s = settings()
        val today = Dates.today().toEpochDay()
        for (c in dao.commitments().filter { it.currency.equals(currency, true) }) {
            for (o in dao.occurrencesFor(c.id).filter { it.status == OccStatus.UNPAID && it.dueEpochDay >= today }) {
                dao.updateOccurrence(o.copy(fxRate = rate, expectedAmount = Money.convertWithFees(o.expectedOriginal, rate, s.fxFeePct, s.cardMarkupPct)))
            }
        }
    }

    suspend fun saveMonthBudget(b: MonthBudgetEntity, makeDefault: Boolean) = writeLock.withLock {
        dao.upsertMonthBudget(b)
        if (makeDefault) {
            putSetting(AppSettings.K.DEFAULT_BUDGET, b.limitAmount.toString())
            putSetting(AppSettings.K.DEFAULT_RESERVE, b.emergencyReserve.toString())
        }
    }

    // ------------------------------------------------------------------ investments

    fun investmentViews(
        invs: List<InvestmentEntity>, flows: List<InvestmentFlowEntity>, rates: List<InterestRateEntity>, today: LocalDate,
    ): List<InvestmentView> = invs.map { inv ->
        val f = flows.filter { it.investmentId == inv.id }
        val r = rates.filter { it.investmentId == inv.id }
        val currentRate = r.lastOrNull { it.effectiveEpochDay <= today.toEpochDay() }?.rate ?: inv.rate
        val credited = f.filter { it.type == FlowType.INTEREST }.sumOf { it.amount } - f.filter { it.type == FlowType.TAX }.sumOf { it.amount }
        if (inv.type == InvType.FIXED_DEPOSIT) {
            val start = LocalDate.ofEpochDay(inv.startEpochDay)
            val res = InterestMath.deposit(inv.principal, inv.rate, start, inv.durationDays, inv.whtPct,
                runCatching { Compounding.valueOf(inv.compounding) }.getOrDefault(Compounding.NONE),
                inv.payout == Payout.MONTHLY, inv.dayBasis)
            val elapsed = ChronoUnit.DAYS.between(start, today).coerceIn(0, inv.durationDays)
            val accrued = InterestMath.simpleInterest(inv.principal, inv.rate, elapsed, inv.dayBasis)
            InvestmentView(
                inv = inv, currentValue = if (inv.status == InvStatus.ACTIVE) inv.principal else 0, currentRate = inv.rate,
                maturityDate = res.maturityDate, daysLeft = ChronoUnit.DAYS.between(today, res.maturityDate).coerceAtLeast(0),
                progressPct = if (inv.durationDays == 0L) 0f else elapsed.toFloat() / inv.durationDays,
                expectedGross = res.grossInterest, expectedNet = res.netInterest,
                expectedMaturity = inv.actualMaturityAmount ?: res.maturityValue, accruedToDate = accrued,
                mmDailyEstimate = 0, mmMonthEstimate = 0, mmAnnualEstimate = 0, interestCredited = inv.actualInterestReceived ?: credited,
                belowMinimum = false, flows = f, rates = r,
            )
        } else {
            val changes = f.map { fl ->
                val sign = if (fl.type == FlowType.DEPOSIT || fl.type == FlowType.INTEREST) 1 else -1
                LocalDate.ofEpochDay(fl.epochDay) to sign * fl.amount
            }
            val rateChanges = r.map { LocalDate.ofEpochDay(it.effectiveEpochDay) to it.rate }.ifEmpty { listOf(LocalDate.ofEpochDay(inv.startEpochDay) to inv.rate) }
            val balance = changes.filter { !it.first.isAfter(today) }.sumOf { it.second }
            val ym = YearMonth.from(today)
            val monthDaily = InterestMath.moneyMarketDaily(changes, rateChanges, inv.minimumBalance, inv.zeroBelowMinimum,
                ym.atDay(1), ym.atEndOfMonth(), inv.dayBasis)
            val todayDaily = monthDaily[today]?.let { InterestMath.sumRounded(listOf(it)) } ?: 0L
            val eligible = if (balance < inv.minimumBalance && inv.zeroBelowMinimum) 0L else balance
            InvestmentView(
                inv = inv, currentValue = if (inv.status == InvStatus.CLOSED) 0 else balance, currentRate = currentRate,
                maturityDate = null, daysLeft = null, progressPct = 0f, expectedGross = 0, expectedNet = 0, expectedMaturity = balance,
                accruedToDate = 0, mmDailyEstimate = todayDaily, mmMonthEstimate = InterestMath.sumRounded(monthDaily.values),
                mmAnnualEstimate = InterestMath.simpleInterest(eligible, currentRate, 365, inv.dayBasis),
                interestCredited = credited, belowMinimum = balance < inv.minimumBalance, flows = f, rates = r,
            )
        }
    }

    // ------------------------------------------------------------------ dashboard

    suspend fun computeDashboard(today: LocalDate): Dashboard {
        val ym = YearMonth.from(today)
        val budget = ensureMonth(ym)
        if (dao.monthBudget(ym.plusMonths(1).toString()) == null) ensureMonth(ym.plusMonths(1))
        val s = settings()
        val todayDay = today.toEpochDay()
        val monthFrom = ym.atDay(1).toEpochDay(); val monthTo = ym.atEndOfMonth().toEpochDay()

        val all = dao.allTxns()
        val entries = all.map { it.toEntry() }
        val month = entries.filter { it.epochDay in monthFrom..monthTo }
        val before = month.filter { it.epochDay < todayDay }
        val todayE = month.filter { it.epochDay == todayDay }
        val upToToday = month.filter { it.epochDay <= todayDay }

        val occ = dao.occurrencesBetween(monthFrom, monthTo)
        val planned = occ.sumOf { when (it.status) { OccStatus.PAID -> it.actualAmount ?: it.expectedAmount; OccStatus.UNPAID -> it.expectedAmount; else -> 0L } }
        val unpaid = occ.filter { it.status == OccStatus.UNPAID }.sumOf { it.expectedAmount }

        val input = BudgetInput(
            date = today, monthlyBudget = budget.limitAmount, plannedCompulsory = planned, unpaidCompulsoryNow = unpaid,
            compulsoryPaidToday = Ledger.spending(todayE) { it.isCompulsory },
            compulsoryPaidMonth = Ledger.spending(upToToday) { it.isCompulsory },
            emergencyReserve = budget.emergencyReserve,
            spentBeforeToday = Ledger.spending(before), spentToday = Ledger.spending(todayE),
            emergencyBeforeToday = Ledger.spending(before) { it.isEmergency },
            emergencyToday = Ledger.spending(todayE) { it.isEmergency },
        )
        val r = BudgetMath.compute(input)
        val th = s.thresholds

        // Calendar and daily compliance (emergency-only overspending not penalised).
        val calendar = LinkedHashMap<Int, com.infinitydesigners.finance.core.AlertLevel>()
        var within = 0; var counted = 0
        for (d in 1..today.dayOfMonth) {
            val day = ym.atDay(d).toEpochDay()
            val dayE = month.filter { it.epochDay == day && !it.isCompulsory }
            val total = Ledger.spending(dayE)
            val normal = Ledger.spending(dayE) { !it.isEmergency }
            calendar[d] = th.level(Money.ratioPct(total, r.strictDaily))
            if (day < todayDay) { counted++; if (normal <= r.strictDaily) within++ }
        }

        // Balances and wealth.
        val accounts = dao.accounts()
        val bal = Ledger.balances(accounts.associate { it.id to it.openingBalance }, entries)
        val views = accounts.map { AccountView(it, bal[it.id] ?: 0L) }
        val invViews = investmentViews(dao.investments(), dao.flows(), dao.interestRates(), today)
        val activeInv = invViews.filter { it.isActive }
        val mm = activeInv.filter { !it.isFd }.sumOf { it.currentValue }
        val locked = activeInv.filter { it.isFd }.sumOf { it.currentValue }
        val liquidAccounts = views.filter { !it.account.archived && !AccountType.isLiability(it.account.type) && it.account.type != AccountType.LENT }.sumOf { it.balance }
        val liabilities = views.filter { AccountType.isLiability(it.account.type) }.sumOf { maxOf(0, -it.balance) } +
            views.filter { !AccountType.isLiability(it.account.type) }.sumOf { maxOf(0, -it.balance) }
        val installments = installmentViews(s, today)
        val assets = views.sumOf { maxOf(0, it.balance) } + mm + locked
        val estReturns = activeInv.filter { it.isFd }.sumOf { it.expectedNet } + activeInv.filter { !it.isFd }.sumOf { it.mmMonthEstimate }

        val income = month.filter { it.type == TxnType.INCOME && it.epochDay <= todayDay }.sumOf { it.amount }
        val expense = Ledger.spending(upToToday)

        val allOcc = dao.occurrencesBetween(todayDay - 60, todayDay + 45)
        val commitments = dao.commitments().associateBy { it.id }
        val upcoming = allOcc.filter { it.status == OccStatus.UNPAID }.map {
            UpcomingPayment(it, commitments[it.commitmentId], it.dueEpochDay < todayDay)
        }
        val overdue = upcoming.count { it.overdue }

        // 3-month figures for health score and averages.
        val from3 = ym.minusMonths(3).atDay(1).toEpochDay(); val to3 = ym.minusMonths(1).atEndOfMonth().toEpochDay()
        val last3 = entries.filter { it.epochDay in from3..to3 }
        val firstDay = entries.minOfOrNull { it.epochDay }
        val monthsWithData = if (firstDay == null) 0 else
            ChronoUnit.MONTHS.between(YearMonth.from(LocalDate.ofEpochDay(firstDay)), ym).coerceIn(0, 3)
        val avgMonthly = if (monthsWithData > 0) Ledger.spending(last3) / monthsWithData else maxOf(r.projectedMonthEnd, budget.limitAmount)
        val income3 = Ledger.income(last3) + income
        val expense3 = Ledger.spending(last3) + expense
        val health = HealthScore.compute(HealthInput(budget.limitAmount, r.projectedMonthEnd, within, counted, overdue,
            income3, expense3, liquidAccounts + mm, avgMonthly))

        val dash = Dashboard(
            date = today, budget = budget, r = r, adaptiveMode = s.adaptiveMode,
            level = th.level(Money.ratioPct(r.todayCounted, if (s.adaptiveMode) r.adaptiveDaily else r.strictDaily)),
            monthLevel = th.level(r.monthPct),
            plannedCompulsory = planned, outstandingCompulsory = unpaid, paidCompulsory = planned - unpaid,
            incomeMonth = income, expenseMonth = expense, cashFlowMonth = income - expense,
            liquidFunds = liquidAccounts + mm, moneyMarketTotal = mm, lockedInvestments = locked,
            totalInvestments = mm + locked, estimatedReturns = estReturns, totalAssets = assets, totalLiabilities = liabilities + installments.sumOf { it.remaining },
            accounts = views, investments = invViews, upcoming = upcoming, overdueCount = overdue, calendar = calendar,
            daysWithinBudget = within, daysCounted = counted, health = health, healthScore = HealthScore.total(health), installments = installments,
            insights = emptyList(), avgMonthlyExpense = avgMonthly,
            normalSpentMonth = Ledger.spending(upToToday) { !it.isEmergency },
        )
        val cats = dao.categories().associateBy { it.id }
        return dash.copy(insights = Insights.generate(dash, entries, cats, today))
    }

    // ------------------------------------------------------------------ alerts

    private suspend fun evaluateAlerts(before: Dashboard) {
        val s = settings()
        val after = computeDashboard(Dates.today())
        val day = after.date.toEpochDay()

        if (s.dailyAlerts) {
            val key = "daily_level_$day"
            val notified = s.raw(key)?.let { runCatching { AlertLevel.valueOf(it) }.getOrNull() } ?: AlertLevel.GREEN
            val lvl = after.level
            if (lvl.ordinal > notified.ordinal) {
                val pct = Money.pctString(Money.ratioPct(after.r.todayCounted, after.allowance))
                val (title, msg) = when (lvl) {
                    AlertLevel.YELLOW -> "Half of today's allowance used" to "You have used $pct of today's spending allowance."
                    AlertLevel.ORANGE -> "75% of today's allowance used" to "You have used $pct of today's spending allowance. Review your remaining purchases."
                    AlertLevel.RED -> "Approaching daily limit" to "Warning: You are approaching your daily spending limit. Only ${Money.format(after.remainingToday)} remains."
                    AlertLevel.CRITICAL -> if (after.deficitToday > 0)
                        "Daily budget exceeded" to "You have exceeded today's budget by ${Money.format(after.deficitToday)}. Your remaining monthly allowance has been reduced to ${Money.format(after.r.monthRemaining)}."
                    else "DAILY BUDGET LIMIT REACHED" to "DAILY BUDGET LIMIT REACHED. Avoid unnecessary spending today."
                    else -> "" to ""
                }
                if (title.isNotEmpty()) log(Channels.DAILY_BUDGET, lvl, title, msg, push = lvl.ordinal >= AlertLevel.ORANGE.ordinal)
                if (lvl == AlertLevel.CRITICAL && s.vibrate) runCatching { Notifier.vibrate(context) }
            }
            if (lvl != notified) putSetting(key, lvl.name)
        }

        if (s.monthlyAlerts) {
            val key = "month_level_${YearMonth.from(after.date)}"
            val notified = s.raw(key)?.let { runCatching { AlertLevel.valueOf(it) }.getOrNull() } ?: AlertLevel.GREEN
            val lvl = after.monthLevel
            if (lvl.ordinal > notified.ordinal && lvl.ordinal >= AlertLevel.ORANGE.ordinal) {
                val pct = Money.pctString(after.r.monthPct)
                val msg = if (after.r.monthDeficit > 0)
                    "Monthly budget exceeded by ${Money.format(after.r.monthDeficit)} (including reserved compulsory payments)."
                else "You have committed $pct of this month's budget with ${after.r.daysRemainingInclToday} days remaining. ${Money.format(after.r.monthRemaining)} left."
                log(Channels.MONTHLY_BUDGET, lvl, "Monthly budget: $pct used", msg, push = true)
            }
            if (lvl != notified) putSetting(key, lvl.name)
        }

        if (before.budget.emergencyReserve > 0 && before.r.reserveRemaining > 0 && after.r.reserveRemaining == 0L) {
            log(Channels.MONTHLY_BUDGET, AlertLevel.RED, "Emergency reserve exhausted",
                "This month's emergency reserve is fully used. Further emergency expenses now reduce your overall budget.", push = true)
        }
    }

    suspend fun log(channel: String, level: AlertLevel, title: String, msg: String, push: Boolean) {
        dao.insertAlert(AlertLogEntity(channel = channel, level = level.name, title = title, message = msg))
        if (push) Notifier.show(context, channel, (title.hashCode() and 0x0fffffff) + channel.hashCode() % 1000, title, msg)
    }

    // ------------------------------------------------------------------ installment plans

    private fun instKey(cid: Long) = "inst_$cid"

    fun installmentPlan(s: AppSettings, cid: Long): InstallmentPlan? =
        s.raw(instKey(cid))?.split("|")?.takeIf { it.size == 2 }?.let { p ->
            val t = p[0].toLongOrNull(); val m = p[1].toIntOrNull()
            if (t != null && m != null && m > 0) InstallmentPlan(t, m) else null
        }

    /**
     * A card purchase paid in equal monthly installments. Each month's installment counts in that month's
     * budget (when marked paid) and is charged to the card; the unpaid rest shows as a liability.
     */
    suspend fun createInstallmentPlan(name: String, total: Long, months: Int, firstDue: LocalDate, cardAccountId: Long?, categoryId: Long?) {
        writeLock.withLock {
            val monthly = Money.divide(total, months.toLong())
            val id = dao.upsertCommitment(CommitmentEntity(
                name = name.trim(), currency = "LKR", amount = monthly, dueDay = firstDue.dayOfMonth,
                startEpochDay = firstDue.withDayOfMonth(1).toEpochDay(), categoryId = categoryId, accountId = cardAccountId,
                reminderDays = "3,1",
            ))
            putSetting(instKey(id), "$total|$months")
            val today = Dates.today()
            ensureMonthInternal(YearMonth.from(today))
            ensureMonthInternal(YearMonth.from(today).plusMonths(1))
            // Back-fill earlier months if the plan started in the past.
            var ym = YearMonth.from(firstDue)
            while (ym.isBefore(YearMonth.from(today))) { ensureMonthInternal(ym); ym = ym.plusMonths(1) }
        }
    }

    suspend fun installmentViews(s: AppSettings, today: LocalDate): List<InstallmentView> =
        dao.commitments().mapNotNull { c ->
            val plan = installmentPlan(s, c.id) ?: return@mapNotNull null
            val occ = dao.occurrencesFor(c.id)
            val paid = occ.filter { it.status == OccStatus.PAID }
            InstallmentView(c, plan.total, plan.months, paid.size, paid.sumOf { it.actualAmount ?: it.expectedAmount },
                occ.filter { it.status == OccStatus.UNPAID }.minByOrNull { it.dueEpochDay })
        }

    // ------------------------------------------------------------------ lending

    fun dueKey(lentId: Long) = "lend_due_$lentId"

    /** Lending moves money to a "Money lent" account for that person. It is never counted as spending. */
    suspend fun lend(person: String, existingId: Long?, amount: Long, fromAccountId: Long, date: LocalDate, due: LocalDate?, note: String) = writeLock.withLock {
        val lentId = existingId ?: dao.upsertAccount(AccountEntity(name = person.trim(), type = AccountType.LENT, sortOrder = 50))
        dao.insertTxn(TxnEntity(type = TxnType.TRANSFER, amount = amount, dateTime = Dates.millisOf(date), epochDay = date.toEpochDay(),
            accountId = fromAccountId, toAccountId = lentId, merchant = "Lent to ${person.trim()}", notes = note))
        if (due != null) putSetting(dueKey(lentId), due.toEpochDay().toString())
        Unit
    }

    suspend fun setLendDue(lentId: Long, due: LocalDate?) = putSetting(dueKey(lentId), due?.toEpochDay()?.toString() ?: "")

    suspend fun receiveRepayment(lentId: Long, person: String, amount: Long, toAccountId: Long, date: LocalDate, note: String) = writeLock.withLock {
        dao.insertTxn(TxnEntity(type = TxnType.TRANSFER, amount = amount, dateTime = Dates.millisOf(date), epochDay = date.toEpochDay(),
            accountId = lentId, toAccountId = toAccountId, merchant = "Repaid by $person", notes = note))
        Unit
    }

    /** Money that will not come back is a real loss, so it becomes an expense. */
    suspend fun writeOffLoan(lentId: Long, person: String, amount: Long, date: LocalDate) = writeLock.withLock {
        val other = dao.categories().firstOrNull { it.kind == CategoryKind.EXPENSE && it.name == "Other" }
        dao.insertTxn(TxnEntity(type = TxnType.EXPENSE, amount = amount, dateTime = Dates.millisOf(date), epochDay = date.toEpochDay(),
            accountId = lentId, categoryId = other?.id, merchant = "Written off: $person", notes = "Loan to $person not recovered"))
        Unit
    }

    // ------------------------------------------------------------------ helpers used by screens

    suspend fun entriesBetween(from: LocalDate, to: LocalDate): List<TxnEntity> = dao.txnsBetween(from.toEpochDay(), to.toEpochDay())

    suspend fun snapshotNetWorth(d: Dashboard) {
        dao.upsertSnapshot(NetWorthSnapshotEntity(d.date.toEpochDay(), d.totalAssets, d.totalLiabilities))
    }

    fun ledgerEntries(txns: List<TxnEntity>): List<LedgerEntry> = txns.map { it.toEntry() }
}
