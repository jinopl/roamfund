package opsjp.roamfund.money

import java.math.BigDecimal
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    @Test fun minorDigitsFollowIso4217() {
        assertEquals(2, minorDigits("INR"))
        assertEquals(0, minorDigits("JPY"))
        assertEquals(3, minorDigits("KWD"))
    }

    @Test fun zeroDecimalToTwoDecimal() {
        // 1000 JPY at 0.56 INR/JPY = 560.00 INR
        assertEquals(56000, convert(1000, "JPY", BigDecimal("0.56"), "INR"))
    }

    @Test fun twoDecimalToZeroDecimalRoundsHalfUp() {
        // 100.00 INR at 1.786 JPY/INR = 178.6 JPY → 179
        assertEquals(179, convert(10000, "INR", BigDecimal("1.786"), "JPY"))
    }

    @Test fun threeDecimalSourceRoundsHalfUp() {
        // 1.250 KWD at 270.5 INR/KWD = 338.125 INR → 338.13
        assertEquals(33813, convert(1250, "KWD", BigDecimal("270.5"), "INR"))
    }

    @Test fun sameCurrencyAtRateOneIsUnchanged() {
        assertEquals(1234, convert(1234, "INR", BigDecimal.ONE, "INR"))
    }

    @Test fun refundsStayNegative() {
        assertEquals(-56000, convert(-1000, "JPY", BigDecimal("0.56"), "INR"))
    }

    @Test fun parsesUserInput() {
        assertEquals(1250L, parseMinor("12.5", "INR"))
        assertEquals(1250L, parseMinor(" 12.50 ", "INR"))
        assertEquals(1250L, parseMinor("12.500", "INR"))
        assertEquals(123450L, parseMinor("1,234.50", "INR"))
        assertEquals(10000L, parseMinor("100", "INR"))
        assertEquals(1000L, parseMinor("1000", "JPY"))
        assertEquals(-500L, parseMinor("-5", "INR"))
    }

    @Test fun rejectsBadInput() {
        assertNull(parseMinor("", "INR"))
        assertNull(parseMinor("abc", "INR"))
        assertNull(parseMinor("12.505", "INR"))
        assertNull(parseMinor("1000.5", "JPY"))
    }

    @Test fun plainTextRoundTrips() {
        assertEquals("1234.50", toPlain(123450, "INR"))
        assertEquals("1000", toPlain(1000, "JPY"))
        assertEquals(123450L, parseMinor(toPlain(123450, "INR"), "INR"))
    }

    @Test fun formatsWithCurrencyDigits() {
        assertTrue(formatMoney(123450, "INR", Locale.US).contains("1,234.50"))
        assertTrue(formatMoney(1000, "JPY", Locale.US).endsWith("1,000"))
    }
}
