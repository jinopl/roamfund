package opsjp.roamfund.data.rates

import java.math.BigDecimal
import java.time.Instant
import opsjp.roamfund.money.convert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RatesTest {
    // Trimmed real response shape from open.er-api.com/v6/latest/INR.
    private val json = """
        {"result":"success","time_last_update_unix":1797638551,"base_code":"INR",
         "rates":{"INR":1,"AED":0.039715,"JPY":1.7495,"KWD":0.003309,"EUR":0.01012,"BAD":0}}
    """

    private val table = parseRateTable(json)

    @Test fun readsBaseAndTime() {
        assertEquals("INR", table.base)
        assertEquals(Instant.ofEpochSecond(1797638551), table.updated)
    }

    @Test fun invertsToValueInBase() {
        // 1 INR = 1.7495 JPY → 1 JPY = 0.571592... INR
        assertEquals(BigDecimal("0.571592"), table.toBase("JPY"))
        assertEquals(BigDecimal("25.1794"), table.toBase("AED"))
        assertEquals(BigDecimal("98.8142"), table.toBase("EUR"))
    }

    @Test fun baseIsOne() {
        assertEquals(BigDecimal.ONE, table.toBase("INR"))
    }

    @Test fun unknownOrZeroIsNull() {
        assertNull(table.toBase("XYZ"))
        assertNull(table.toBase("BAD"))
    }

    @Test fun convertedTotalsMatchHandMaths() {
        // 2,500 JPY ≈ 1,428.98 INR; 10.000 KWD ≈ 3,022.06 INR
        assertEquals(142898L, convert(2500, "JPY", table.toBase("JPY")!!, "INR"))
        assertEquals(302206L, convert(10000, "KWD", table.toBase("KWD")!!, "INR"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun errorResponseIsRejected() {
        parseRateTable("""{"result":"error","error-type":"unsupported-code"}""")
    }
}
