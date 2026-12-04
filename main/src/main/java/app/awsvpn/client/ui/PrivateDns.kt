/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings

/**
 * True when the phone uses Private DNS with its own server name. Then every name is asked
 * from that server and internal sites do not open, even with the VPN on.
 */
fun strictPrivateDns(context: Context, vpnConnected: Boolean): Boolean {
    if (Settings.Global.getString(context.contentResolver, "private_dns_mode") == "hostname") return true
    if (!vpnConnected) return false
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val net = cm.activeNetwork ?: return false
    if (cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) != true) return false
    val props = cm.getLinkProperties(net) ?: return false
    return props.isPrivateDnsActive && !props.privateDnsServerName.isNullOrEmpty()
}
