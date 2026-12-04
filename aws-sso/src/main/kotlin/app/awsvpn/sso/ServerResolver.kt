/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

import java.net.Inet4Address
import java.net.InetAddress
import java.security.SecureRandom

/**
 * Finds the address of an AWS Client VPN endpoint.
 *
 * A random prefix (12 bytes in hex) is put before the name, otherwise DNS may return an old cached
 * address. The address is looked up once and used for both connections of one login. The lookup
 * goes through the system resolver, so Private DNS settings of the phone apply.
 */
object ServerResolver {
    /** Random prefix of [AwsProtocol.DNS_PREFIX_BYTES] bytes in hex, a valid DNS label. */
    fun randomPrefix(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(AwsProtocol.DNS_PREFIX_BYTES)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Returns the first IPv4 address of `<prefix>.<host>`. Must not run on the main thread.
     * @throws ProfileException when the name cannot be resolved (the message is for the user).
     */
    fun resolve(
        host: String,
        prefix: String = randomPrefix(),
        lookup: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    ): String {
        val addresses = try {
            lookup("$prefix.$host")
        } catch (e: java.io.IOException) {
            throw ProfileException("Could not find the server. Check your internet connection.")
        }
        val ipv4 = addresses.firstOrNull { it is Inet4Address }
            ?: throw ProfileException("The server has no IPv4 address.")
        return ipv4.hostAddress ?: throw ProfileException("Could not find the server.")
    }
}
