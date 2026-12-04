/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.awsvpn.sso.ProfileException
import de.blinkt.openvpn.core.ProfileManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfileStoreTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private val sample = """
        client
        dev tun
        proto udp
        remote cvpn-endpoint-0000.example 443
        auth-user-pass
        auth-federate
        verify-x509-name vpn-server.example name
        <ca>
        -----BEGIN CERTIFICATE-----
        SAMPLE-ONLY-NOT-A-CERTIFICATE
        -----END CERTIFICATE-----
        </ca>
    """.trimIndent() + "\n"

    @Before
    fun clean() {
        ProfileStore.list(ctx).forEach { ProfileStore.delete(ctx, it.uuid) }
    }

    @Test
    fun importedProfileIsListedWithItsNameAndHost() {
        ProfileStore.import(ctx, sample, "Office")
        val entries = ProfileStore.list(ctx)
        assertEquals(listOf("Office"), entries.map { it.name })
        assertEquals("cvpn-endpoint-0000.example", entries.single().host)
    }

    @Test
    fun profileWithoutCertificateNameCheckIsRejected() {
        val text = sample.lines().filterNot { it.startsWith("verify-x509-name") }.joinToString("\n")
        try {
            ProfileStore.import(ctx, text, "No check")
            fail("expected ProfileException")
        } catch (_: ProfileException) {
        }
        assertTrue(ProfileStore.list(ctx).isEmpty())
    }

    @Test
    fun nameCanBeUsedOnlyOnce() {
        ProfileStore.import(ctx, sample, "Office")
        try {
            ProfileStore.import(ctx, sample, "office")
            fail("expected ProfileException")
        } catch (_: ProfileException) {
        }
        assertEquals(1, ProfileStore.list(ctx).size)
    }

    @Test
    fun sixthProfileIsRejected() {
        repeat(ProfileStore.MAX_PROFILES) { ProfileStore.import(ctx, sample, "Profile $it") }
        try {
            ProfileStore.import(ctx, sample, "One more")
            fail("expected ProfileException")
        } catch (_: ProfileException) {
        }
        assertEquals(ProfileStore.MAX_PROFILES, ProfileStore.list(ctx).size)
    }

    @Test
    fun profileSurvivesAProcessThatSawNoProfileList() {
        ProfileStore.import(ctx, sample, "Office")
        // Another process may overwrite the preferences with an older copy that has no list.
        ctx.getSharedPreferences("VPNList", Context.MODE_PRIVATE).edit().clear().commit()
        // A new process starts without any loaded profiles.
        val field = ProfileManager::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
        assertEquals(listOf("Office"), ProfileStore.list(ctx).map { it.name })
    }
}
