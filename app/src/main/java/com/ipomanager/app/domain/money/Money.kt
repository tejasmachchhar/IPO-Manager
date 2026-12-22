package com.ipomanager.app.domain.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Central money arithmetic. All money is BigDecimal, stored/displayed at scale 2
 * with HALF_UP rounding. Never use Float/Double for money.
 */
object Money {
    val ZERO: BigDecimal = BigDecimal("0.00")
    val ONE: BigDecimal = BigDecimal.ONE
    val HUNDRED: BigDecimal = BigDecimal("100")

    fun of(value: String): BigDecimal = BigDecimal(value).setScale(2, RoundingMode.HALF_UP)
    fun of(value: Long): BigDecimal = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
    fun of(value: Int): BigDecimal = BigDecimal.valueOf(value.toLong()).setScale(2, RoundingMode.HALF_UP)

    fun round2(value: BigDecimal): BigDecimal = value.setScale(2, RoundingMode.HALF_UP)

    fun max0(value: BigDecimal): BigDecimal = if (value.signum() < 0) ZERO else round2(value)

    fun multiply(a: BigDecimal, b: BigDecimal): BigDecimal = round2(a.multiply(b))

    fun divide(numerator: BigDecimal, denominator: BigDecimal, scale: Int = 2): BigDecimal =
        numerator.divide(denominator, scale, RoundingMode.HALF_UP)

    fun percentage(numerator: BigDecimal, denominator: BigDecimal): BigDecimal? =
        if (denominator.signum() == 0) null
        else numerator.multiply(HUNDRED).divide(denominator, 2, RoundingMode.HALF_UP)

    fun min(a: BigDecimal, b: BigDecimal): BigDecimal = if (a <= b) a else b
    fun max(a: BigDecimal, b: BigDecimal): BigDecimal = if (a >= b) a else b

    fun isZero(value: BigDecimal): Boolean = value.compareTo(BigDecimal.ZERO) == 0
    fun isPositive(value: BigDecimal): Boolean = value.signum() > 0
    fun isNegative(value: BigDecimal): Boolean = value.signum() < 0

    fun parseOrNull(raw: String?): BigDecimal? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return try {
            BigDecimal(text.replace(",", "")).setScale(2, RoundingMode.HALF_UP)
        } catch (_: NumberFormatException) {
            null
        }
    }

    /** Indian digit grouping, e.g. 1234567.5 -> "12,34,567.50". */
    fun formatIndian(value: BigDecimal, withSymbol: Boolean = false): String {
        val rounded = round2(value)
        val negative = rounded.signum() < 0
        val abs = rounded.abs()
        val plain = abs.toPlainString()
        val dot = plain.indexOf('.')
        val intPart = if (dot >= 0) plain.substring(0, dot) else plain
        val fracPart = if (dot >= 0) plain.substring(dot + 1) else "00"
        val grouped = groupIndian(intPart)
        val body = "$grouped.$fracPart"
        val sign = if (negative) "-" else ""
        return if (withSymbol) "${sign}₹$body" else "$sign$body"
    }

    private fun groupIndian(intPart: String): String {
        if (intPart.length <= 3) return intPart
        val lastThree = intPart.substring(intPart.length - 3)
        val prefix = intPart.substring(0, intPart.length - 3)
        val sb = StringBuilder()
        var index = prefix.length
        while (index > 0) {
            val start = maxOf(0, index - 2)
            if (sb.isNotEmpty()) sb.insert(0, ',')
            sb.insert(0, prefix.substring(start, index))
            index = start
        }
        return "$sb,$lastThree"
    }

    /** Compact format for input helpers (plain, 2 decimals). */
    fun plain(value: BigDecimal): String = round2(value).toPlainString()

    /** Fallback Java formatter kept for locale checks in tests. */
    fun formatLocale(value: BigDecimal, locale: Locale): String {
        val symbols = DecimalFormatSymbols(locale)
        val format = DecimalFormat("#,##,##0.00", symbols)
        return format.format(round2(value))
    }
}
