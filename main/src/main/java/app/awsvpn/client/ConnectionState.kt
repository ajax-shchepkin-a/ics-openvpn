/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client

import de.blinkt.openvpn.R
import de.blinkt.openvpn.core.ConnectionStatus
import de.blinkt.openvpn.core.VpnStatus

/**
 * What the screen knows about the connection. [level] comes from the VPN service; [busy] covers the
 * short time between the tap on Connect and the first report of the service.
 * Only one profile is connected at a time.
 */
class ConnectionState {
    var level: ConnectionStatus = ConnectionStatus.LEVEL_NOTCONNECTED
    var busy = false

    /** Profile the user started. */
    var startedUuid: String? = null

    val connecting: Boolean
        get() = level == ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED ||
            level == ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET ||
            level == ConnectionStatus.LEVEL_START

    val waiting: Boolean get() = level == ConnectionStatus.LEVEL_WAITING_FOR_USER_INPUT
    val connected: Boolean get() = level == ConnectionStatus.LEVEL_CONNECTED
    /** The service reports these while a started connection is paused or has no network. */
    private val suspended: Boolean
        get() = level == ConnectionStatus.LEVEL_NONETWORK || level == ConnectionStatus.LEVEL_VPNPAUSED

    val active: Boolean get() = busy || connected || waiting || connecting || suspended

    /** The profile that is connected or connecting, or null when none is. */
    val activeUuid: String? get() = if (active) startedUuid ?: VpnStatus.getLastConnectedVPNProfile() else null

    /** Text of the current state. */
    val label: Int
        get() = when {
            connected -> R.string.home_connected
            waiting -> R.string.home_waiting
            level == ConnectionStatus.LEVEL_AUTH_FAILED -> R.string.home_signin_failed
            busy || connecting -> R.string.home_connecting
            else -> R.string.home_not_connected
        }

    /** Apply a report of the service. */
    fun update(newLevel: ConnectionStatus) {
        level = newLevel
        if (newLevel == ConnectionStatus.LEVEL_AUTH_FAILED || newLevel == ConnectionStatus.LEVEL_NOTCONNECTED) busy = false
    }
}
