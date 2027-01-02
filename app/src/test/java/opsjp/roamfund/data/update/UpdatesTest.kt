package opsjp.roamfund.data.update

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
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

    private val apk = """{"name":"roamfund-1.1.0.apk","browser_download_url":"https://x/a.apk","digest":"sha256:ab12"}"""
    private val checksum = """{"name":"roamfund-1.1.0.apk.sha256","browser_download_url":"https://x/s","digest":"sha256:ff"}"""

    @Test fun findsTheApkInTheRelease() {
        assertEquals(Release("1.1.0", "https://x/a.apk", "ab12"), parseRelease("""{"tag_name":"v1.1.0","assets":[$checksum,$apk]}"""))
        assertThrows(IllegalArgumentException::class.java) { parseRelease("""{"tag_name":"v1.1.0","assets":[$checksum]}""") }
    }

    @Test fun readsWhatsNew() {
        val body = "## What's new\\r\\n\\r\\n- First\\r\\n  goes on\\r\\n- Second - with a dash\\r\\n\\r\\nInstall: download it"
        assertEquals(listOf("First goes on", "Second - with a dash"), parseRelease("""{"tag_name":"v1.1.0","assets":[$apk],"body":"$body"}""").notes)
        assertEquals(emptyList<String>(), parseRelease("""{"tag_name":"v1.1.0","assets":[$apk],"body":null}""").notes)
    }

    @Test fun keepsOnlyADownloadWithTheRightChecksum() {
        val target = File.createTempFile("update", ".apk")
        val abc = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        val percents = mutableListOf<Int>()
        saveChecked("abc".byteInputStream(), 3, target, abc) { percents += it }
        assertEquals("abc", target.readText())
        assertEquals(listOf(100), percents)
        assertThrows(IOException::class.java) { saveChecked("ab".byteInputStream(), 3, target, abc) {} } // cut short
        assertFalse(target.exists())
    }
}
