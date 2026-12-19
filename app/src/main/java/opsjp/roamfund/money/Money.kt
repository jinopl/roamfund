package opsjp.roamfund.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

// Amounts are Longs in the currency's smallest unit: 12.50 INR is 1250, 1000 JPY is 1000.

/** Digits after the decimal point for an ISO 4217 code: INR 2, JPY 0, KWD 3. */
fun minorDigits(currency: String): Int =
    Currency.getInstance(currency).defaultFractionDigits.coerceAtLeast(0)

/**
 * Converts [amountMinor] of [from] into minor units of [to].
 * [rate] is what one unit of [from] is worth in [to] (1 JPY = 0.56 INR → 0.56).
 * Rounds half-up to the smallest unit of [to].
 */
fun convert(amountMinor: Long, from: String, rate: BigDecimal, to: String): Long =
    BigDecimal.valueOf(amountMinor, minorDigits(from))
        .multiply(rate)
        .setScale(minorDigits(to), RoundingMode.HALF_UP)
        .unscaledValue()
        .longValueExact()

/** Parses user input like "1,234.5" into minor units. Null if blank, not a number, or more decimals than [currency] allows. */
fun parseMinor(text: String, currency: String): Long? {
    val value = text.trim().replace(",", "").toBigDecimalOrNull()?.stripTrailingZeros() ?: return null
    val digits = minorDigits(currency)
    if (value.scale() > digits) return null
    return value.setScale(digits).unscaledValue().longValueExact()
}

/** For prefilling an input field: 123450 INR → "1234.50". */
fun toPlain(amountMinor: Long, currency: String): String =
    BigDecimal.valueOf(amountMinor, minorDigits(currency)).toPlainString()

/** For display: 123450 INR → "₹1,234.50". */
fun formatMoney(amountMinor: Long, currency: String, locale: Locale = Locale.getDefault()): String {
    val digits = minorDigits(currency)
    val format = NumberFormat.getCurrencyInstance(locale).apply {
        this.currency = Currency.getInstance(currency)
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }
    return format.format(BigDecimal.valueOf(amountMinor, digits))
}
