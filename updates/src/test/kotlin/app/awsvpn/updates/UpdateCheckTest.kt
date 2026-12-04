/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckTest {
    private val sha = "a".repeat(64)
    private fun file(version: String = "1.1.0", url: String = "https://example.org/app.apk", digest: String = sha, extra: String = "") =
        """{"version": "$version", "url": "$url", "sha256": "$digest"$extra}"""

    @Test
    fun comparesVersionsByNumber() {
        assertTrue(UpdateCheck.isNewer("1.10.0", "1.9.0"))
        assertTrue(UpdateCheck.isNewer("2.0", "1.9.9"))
        assertFalse(UpdateCheck.isNewer("1.0.0", "1.0"))
        assertFalse(UpdateCheck.isNewer("1.0.0", "1.0.1"))
        assertFalse(UpdateCheck.isNewer("1.0.0", "1.0.0-o2"))
    }

    @Test
    fun reportsAvailableUpdate() {
        val result = UpdateCheck.evaluate(file(extra = ""","notes": "Fixes\nsign-in""""), "1.0.0")
        val manifest = (result as UpdateResult.Available).manifest
        assertEquals("1.1.0", manifest.version)
        assertEquals("Fixes\nsign-in", manifest.notes)
    }

    @Test
    fun reportsUpToDate() {
        assertEquals(UpdateResult.UpToDate, UpdateCheck.evaluate(file(version = "1.0.0"), "1.0.0"))
        assertEquals(UpdateResult.UpToDate, UpdateCheck.evaluate(file(version = "0.9.0"), "1.0.0"))
    }

    @Test
    fun announcesEachVersionOnce() {
        val available = UpdateCheck.evaluate(file(), "1.0.0")
        assertEquals("1.1.0", UpdateCheck.shouldNotify(available, null, true)?.version)
        assertNull(UpdateCheck.shouldNotify(available, "1.1.0", true))
        assertEquals("1.1.0", UpdateCheck.shouldNotify(available, "1.0.5", true)?.version)
        assertNull(UpdateCheck.shouldNotify(available, null, false))
        assertNull(UpdateCheck.shouldNotify(UpdateResult.UpToDate, null, true))
    }

    @Test
    fun rejectsBadFiles() {
        assertNull(UpdateManifest.parse("not json"))
        assertNull(UpdateManifest.parse(file(url = "http://example.org/app.apk")))
        assertNull(UpdateManifest.parse(file(digest = "abc")))
        assertNull(UpdateManifest.parse(file(version = "latest")))
        assertNull(UpdateManifest.parse(file() + " ".repeat(UpdateManifest.MAX_SIZE)))
        assertEquals(UpdateResult.Invalid, UpdateCheck.evaluate("{}", "1.0.0"))
    }
}
