package com.infinitydesigners.finance.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * All monetary values are stored as Long minor units (cents).
 * Rates (exchange rates, interest rates, percentages) are stored as Long scaled by [RATE_SCALE].
 *   LKR 1,831.29        -> 183129
 *   337 LKR per USD     -> 3_370_000
 *   11.25 % per annum   -> 112_500
 * No floating point is ever used for money.
 */
object Money {
    const val RATE_SCALE = 10_000L
    val ZONE: ZoneId = ZoneId.of("Asia/Colombo")

    fun major(amount: Long): Long = amount * 100

    /** "1,250.5" -> 125050. Returns null for invalid input. */
    fun parse(text: String): Long? {
        val clean = text.replace(",", "").replace("Rs.", "").replace("LKR", "").trim()
        if (clean.isEmpty()) return null
        return try {
            BigDecimal(clean).setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
        } catch (e: Exception) {
            null
        }
    }

    /** "337" -> 3370000, "11.25" -> 112500 */
    fun parseRate(text: String): Long? {
        val clean = text.replace(",", "").replace("%", "").trim()
        if (clean.isEmpty()) return null
        return try {
            BigDecimal(clean).multiply(BigDecimal(RATE_SCALE)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (e: Exception) {
            null
        }
    }

    fun rateToString(scaled: Long): String =
        BigDecimal(scaled).divide(BigDecimal(RATE_SCALE)).stripTrailingZeros().toPlainString()

    /** Converts foreign minor units to LKR minor units: orig × rate. */
    fun convert(originalMinor: Long, rateScaled: Long): Long =
        BigDecimal(originalMinor).multiply(BigDecimal(rateScaled))
            .divide(BigDecimal(RATE_SCALE), 0, RoundingMode.HALF_UP).toLong()

    /** Applies a percentage (scaled) to an amount: amount × pct / 100. */
    fun percentOf(amountMinor: Long, pctScaled: Long): Long =
        BigDecimal(amountMinor).multiply(BigDecimal(pctScaled))
            .divide(BigDecimal(RATE_SCALE * 100), 0, RoundingMode.HALF_UP).toLong()

    /** Foreign amount converted plus FX fee and card markup. */
    fun convertWithFees(originalMinor: Long, rateScaled: Long, feePctScaled: Long, markupPctScaled: Long): Long {
        val base = convert(originalMinor, rateScaled)
        return base + percentOf(base, feePctScaled) + percentOf(base, markupPctScaled)
    }

    fun divide(amountMinor: Long, by: Long): Long =
        if (by == 0L) 0L else BigDecimal(amountMinor).divide(BigDecimal(by), 0, RoundingMode.HALF_UP).toLong()

    /** Percentage with two decimals as a scaled value (e.g. 75.5% -> 755000). */
    fun ratioPct(part: Long, whole: Long): Long =
        if (whole <= 0L) (if (part > 0) 100 * RATE_SCALE else 0L)
        else BigDecimal(part).multiply(BigDecimal(100 * RATE_SCALE))
            .divide(BigDecimal(whole), 0, RoundingMode.HALF_UP).toLong()

    private val symbols = DecimalFormatSymbols(Locale.US)

    fun format(minor: Long, prefix: String = "Rs. ", decimals: Boolean = true, hidden: Boolean = false): String {
        if (hidden) return prefix + "••••••"
        val bd = BigDecimal(minor).movePointLeft(2)
        val df = DecimalFormat(if (decimals) "#,##0.00" else "#,##0", symbols)
        df.roundingMode = RoundingMode.HALF_UP
        return (if (minor < 0) "-" else "") + prefix + df.format(bd.abs())
    }

    fun formatCurrency(minor: Long, currency: String, hidden: Boolean = false): String =
        format(minor, if (currency == "LKR") "Rs. " else "$currency ", true, hidden)

    fun plain(minor: Long): String = BigDecimal(minor).movePointLeft(2).toPlainString()

    fun pctString(pctScaled: Long): String =
        BigDecimal(pctScaled).divide(BigDecimal(RATE_SCALE), 1, RoundingMode.HALF_UP).toPlainString() + "%"
}

object Dates {
    val DISPLAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    val DISPLAY_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    val SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)

    fun today(): LocalDate = LocalDate.now(Money.ZONE)
    fun nowMillis(): Long = System.currentTimeMillis()
    fun toLocalDateTime(millis: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), Money.ZONE)
    fun epochDay(millis: Long): Long = toLocalDateTime(millis).toLocalDate().toEpochDay()
    fun millisOf(date: LocalDate, hour: Int = 12, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(Money.ZONE).toInstant().toEpochMilli()
    fun fmt(date: LocalDate): String = date.format(DISPLAY)
    fun fmtDay(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(DISPLAY)
    fun fmtMillis(millis: Long): String = toLocalDateTime(millis).format(DISPLAY_TIME)
}
