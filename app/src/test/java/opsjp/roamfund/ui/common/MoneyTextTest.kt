package opsjp.roamfund.ui.common

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTextTest {
    private fun small(t: androidx.compose.ui.text.AnnotatedString) =
        t.spanStyles.joinToString { t.text.substring(it.start, it.end) }

    @Test fun indianRupees() {
        val t = moneyText(12345050, "INR", Locale.forLanguageTag("en-IN"))
        assertEquals(".50", small(t))
    }

    @Test fun symbolAfterAmount() {
        val t = moneyText(123450, "EUR", Locale.GERMANY)
        assertEquals(",50", small(t))
    }

    @Test fun noDecimalsForYen() {
        val t = moneyText(1234, "JPY", Locale.JAPAN)
        assertEquals("", small(t))
    }
}
