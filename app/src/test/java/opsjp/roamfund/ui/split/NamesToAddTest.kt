package opsjp.roamfund.ui.split

import opsjp.roamfund.data.db.Traveller
import org.junit.Assert.assertEquals
import org.junit.Test

class NamesToAddTest {
    private fun t(name: String) = Traveller(tripId = 1, name = name)

    @Test fun firstTravellerBringsMe() = assertEquals(listOf("Me", "Hyma"), namesToAdd(emptyList(), "Hyma"))

    @Test fun typingMeFirstAddsItOnce() = assertEquals(listOf("me"), namesToAdd(emptyList(), "me"))

    @Test fun laterTravellersComeAlone() = assertEquals(listOf("Arun"), namesToAdd(listOf(t("Me"), t("Hyma")), "Arun"))

    @Test fun meAloneGetsCompanyWithoutASecondMe() = assertEquals(listOf("Hyma"), namesToAdd(listOf(t("Me")), "Hyma"))
}
