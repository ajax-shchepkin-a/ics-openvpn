/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.sso

import app.awsvpn.sso.FlowLog
import de.blinkt.openvpn.core.VpnStatus

/** Writes the messages of the sign-in to the log that the user can share. */
object VpnStatusLog : FlowLog {
    override fun info(message: String) = VpnStatus.logInfo(message)
    override fun error(message: String) = VpnStatus.logError(message)
}
