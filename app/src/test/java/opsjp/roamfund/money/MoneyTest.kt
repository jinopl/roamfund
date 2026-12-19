package opsjp.roamfund.money

import java.math.BigDecimal
import org.junit.Assert.assertEquals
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
}
