package opsjp.roamfund.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test fun comparesVersionsByNumberNotText() {
        assertTrue(isNewer("v1.10.0", "1.9.0"))
        assertTrue(isNewer("1.0.1", "1.0.0"))
        assertTrue(isNewer("2.0.0", "1.99.99"))
        assertFalse(isNewer("v1.0.0", "1.0.0"))
        assertFalse(isNewer("1.0.0", "1.1.0"))
    }

    @Test fun readsTagAndPageFromGitHub() {
        val r = parseRelease("""{"tag_name":"v1.1.0","html_url":"https://github.com/jinopl/roamfund/releases/tag/v1.1.0","assets":[]}""")
        assertEquals(Release("1.1.0", "https://github.com/jinopl/roamfund/releases/tag/v1.1.0"), r)
    }
}
