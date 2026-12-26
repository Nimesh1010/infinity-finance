package com.infinitygroup.discipline.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant

/** Estimates for a habit with a daily baseline and a unit cost. Money stays in minor units. */
data class AvoidedEstimate(
    val expected: BigDecimal,
    val recorded: Int,
    val avoided: BigDecimal,
    val savedMinor: Long,
    val annualMinor: Long,
)

object Savings {
    private val DAY = BigDecimal(86_400)

    fun estimate(baselinePerDay: BigDecimal, unitCostMinor: Long, quitAt: Instant, recorded: Int, now: Instant): AvoidedEstimate {
        val seconds = Duration.between(quitAt, now).seconds.coerceAtLeast(0)
        val expected = baselinePerDay.multiply(BigDecimal(seconds)).divide(DAY, 4, RoundingMode.HALF_UP)
        val avoided = (expected - BigDecimal(recorded)).max(BigDecimal.ZERO)
        val cost = BigDecimal(unitCostMinor)
        return AvoidedEstimate(
            expected = expected,
            recorded = recorded,
            avoided = avoided,
            savedMinor = avoided.multiply(cost).setScale(0, RoundingMode.HALF_UP).toLong(),
            annualMinor = baselinePerDay.multiply(BigDecimal(365)).multiply(cost).setScale(0, RoundingMode.HALF_UP).toLong(),
        )
    }
}

object Money {
    /** Parses "1,250.50" to minor units; null when it is not a valid non-negative amount. */
    fun parse(text: String): Long? {
        val value = text.replace(",", "").trim().toBigDecimalOrNull() ?: return null
        if (value.signum() < 0 || value > BigDecimal("1000000000000")) return null
        return value.setScale(2, RoundingMode.HALF_UP).movePointRight(2).toLong()
    }

    fun format(minor: Long, currency: String): String {
        val whole = "%,d".format(java.util.Locale.UK, kotlin.math.abs(minor) / 100)
        val cents = kotlin.math.abs(minor) % 100
        val sign = if (minor < 0) "−" else ""
        return "$sign$currency $whole" + if (cents == 0L) "" else ".%02d".format(java.util.Locale.UK, cents)
    }

    fun plain(minor: Long): String = BigDecimal(minor).movePointLeft(2).stripTrailingZeros().toPlainString()
}
