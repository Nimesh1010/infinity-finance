package com.infinitydesigners.finance.core

/**
 * Transaction types and their accounting effect.
 *
 * EXPENSE      account −= amount; counts as spending. If toAccountId is a loan account the
 *              principal portion also reduces the loan liability (loan repayments).
 *              Credit card purchases are EXPENSE on the credit card account.
 * INCOME       account += amount (net received). Never increases the spending limit.
 * TRANSFER     from −= amount, to += amount. Never spending. Used for ATM withdrawals
 *              (bank -> cash wallet), credit card bill payments (bank -> card), own-account moves.
 * REFUND       account += amount; reduces spending. Linked to the original via linkedTxnId.
 * INVEST_OUT   account −= amount; moves money into an investment (FD / money market). Not spending.
 * INVEST_IN    account += amount; money returned from an investment (principal or interest). Not income
 *              for budgeting unless the interest is recorded as INCOME instead.
 */
object TxnType {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
    const val TRANSFER = "TRANSFER"
    const val REFUND = "REFUND"
    const val INVEST_OUT = "INVEST_OUT"
    const val INVEST_IN = "INVEST_IN"
    val ALL = listOf(EXPENSE, INCOME, TRANSFER, REFUND, INVEST_OUT, INVEST_IN)

    fun label(t: String) = when (t) {
        EXPENSE -> "Expense"; INCOME -> "Income"; TRANSFER -> "Transfer"; REFUND -> "Refund"
        INVEST_OUT -> "To investment"; INVEST_IN -> "From investment"; else -> t
    }
}

data class LedgerEntry(
    val id: Long,
    val type: String,
    val amount: Long,
    val accountId: Long?,
    val toAccountId: Long? = null,
    val principalPart: Long? = null,
    val epochDay: Long = 0,
    val isEmergency: Boolean = false,
    val isEssential: Boolean = false,
    val isBusiness: Boolean = false,
    val isCompulsory: Boolean = false,
    val categoryId: Long? = null,
)

object Ledger {

    fun balances(opening: Map<Long, Long>, entries: List<LedgerEntry>): Map<Long, Long> {
        val b = HashMap(opening)
        fun add(id: Long?, v: Long) { if (id != null) b[id] = (b[id] ?: 0L) + v }
        for (e in entries) when (e.type) {
            TxnType.EXPENSE -> {
                add(e.accountId, -e.amount)
                if (e.toAccountId != null) add(e.toAccountId, e.principalPart ?: e.amount)
            }
            TxnType.INCOME, TxnType.REFUND, TxnType.INVEST_IN -> add(e.accountId, e.amount)
            TxnType.TRANSFER -> { add(e.accountId, -e.amount); add(e.toAccountId, e.amount) }
            TxnType.INVEST_OUT -> add(e.accountId, -e.amount)
        }
        return b
    }

    /** Signed spending contribution of one entry: expenses positive, refunds negative, others 0. */
    fun spendingOf(e: LedgerEntry): Long = when (e.type) {
        TxnType.EXPENSE -> e.amount
        TxnType.REFUND -> -e.amount
        else -> 0L
    }

    fun spending(entries: List<LedgerEntry>, filter: (LedgerEntry) -> Boolean = { true }): Long =
        entries.filter(filter).sumOf { spendingOf(it) }

    fun income(entries: List<LedgerEntry>): Long =
        entries.filter { it.type == TxnType.INCOME }.sumOf { it.amount }
}

/** Report filters for emergency / essential views. Never affect balances or the official budget. */
enum class SpendFilter(val label: String) {
    ALL("All expenses"),
    NORMAL("Excluding emergencies"),
    EMERGENCY("Emergencies only"),
    ESSENTIAL("Essential"),
    DISCRETIONARY("Discretionary");

    fun accept(e: LedgerEntry): Boolean = when (this) {
        ALL -> true
        NORMAL -> !e.isEmergency
        EMERGENCY -> e.isEmergency
        ESSENTIAL -> e.isEssential
        DISCRETIONARY -> !e.isEssential
    }
}
