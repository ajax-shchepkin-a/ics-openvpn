/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.sso

import app.awsvpn.sso.Crv1Challenge
import app.awsvpn.sso.SamlListener
import app.awsvpn.sso.SsoFlow
import de.blinkt.openvpn.VpnProfile
import de.blinkt.openvpn.core.AppHooks
import de.blinkt.openvpn.core.OpenVPNService
import de.blinkt.openvpn.core.PasswordCache

/**
 * Connects the sign-in logic ([SsoFlow]) to the VPN service. It is registered as the external
 * authentication of the service (see [AppHooks]): it starts when the server answers the first
 * connection with a challenge and hands the new password to the service when the user has signed in.
 * While it is active the service is kept running, because the core process has already ended.
 */
object SsoSession : AppHooks.ExternalAuth {
    @Volatile
    private var active = false

    @Volatile
    private var flow: SsoFlow? = null

    override fun isActive(): Boolean = active

    override fun end() {
        active = false
    }

    /** True when the user ended the sign-in with Disconnect. */
    @Volatile
    private var cancelledByUser = false

    override fun cancel(): Boolean {
        val current = flow ?: return false
        cancelledByUser = true
        current.cancel()
        return true
    }

    override fun begin(service: OpenVPNService, profile: VpnProfile, serverMessage: String): Boolean {
        val challenge = Crv1Challenge.parse(serverMessage) ?: return false
        synchronized(this) {
            if (active) {
                challenge.wipe()
                return false
            }
            active = true
        }
        cancelledByUser = false
        // The port is opened before the browser starts, so the response cannot arrive early.
        val signIn = SsoFlow(SamlListener(), AndroidBrowser(service), VpnStatusLog)
        if (!signIn.begin()) {
            challenge.wipe()
            active = false
            return false
        }
        flow = signIn
        Thread({ run(service, profile, challenge, signIn) }, "SsoSession").start()
        return true
    }

    private fun run(service: OpenVPNService, profile: VpnProfile, challenge: Crv1Challenge, signIn: SsoFlow) {
        var ok = false
        try {
            val password = signIn.awaitPassword(challenge)
            if (password != null) {
                // The core reads this once and the cache clears it (see VpnProfile.getPasswordAuth).
                PasswordCache.setCachedPassword(profile.uuidString, PasswordCache.AUTHPASSWORD, password)
                ok = true
            }
        } finally {
            flow = null
            // A sign-in that ran out of time can be started again with one tap.
            if (!ok && !cancelledByUser) SignInReminder.show(service, profile.uuidString)
            try {
                service.externalAuthFinished(profile, ok)
            } catch (e: RuntimeException) {
                // The service ends the session itself; when the call fails, end it here.
                synchronized(this) { active = false }
                throw e
            }
        }
    }
}
