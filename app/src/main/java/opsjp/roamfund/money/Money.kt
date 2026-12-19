package opsjp.roamfund.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency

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
