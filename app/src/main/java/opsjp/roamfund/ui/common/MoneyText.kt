package opsjp.roamfund.ui.common

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import java.text.DecimalFormatSymbols
import java.util.Locale
import opsjp.roamfund.money.formatMoney
import opsjp.roamfund.money.minorDigits

/** [formatMoney] with the decimal part drawn smaller: ₹1,234.50 with ".50" at 70%. */
fun moneyText(amountMinor: Long, currency: String, locale: Locale = Locale.getDefault()): AnnotatedString {
    val text = formatMoney(amountMinor, currency, locale)
    val digits = minorDigits(currency)
    val at = text.lastIndexOf(DecimalFormatSymbols.getInstance(locale).monetaryDecimalSeparator)
    if (digits <= 0 || at < 0) return AnnotatedString(text)
    val stop = (at + 1 + digits).coerceAtMost(text.length)
    return buildAnnotatedString {
        append(text.substring(0, at))
        withStyle(SpanStyle(fontSize = 0.7.em)) { append(text.substring(at, stop)) }
        append(text.substring(stop))
    }
}
