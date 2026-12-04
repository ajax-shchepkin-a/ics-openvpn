/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client.data

import android.content.Context
import de.blinkt.openvpn.R
import de.blinkt.openvpn.VpnProfile
import de.blinkt.openvpn.core.ConfigParser
import de.blinkt.openvpn.core.ProfileManager
import app.awsvpn.sso.AwsProtocol
import app.awsvpn.sso.OvpnImporter
import app.awsvpn.sso.ProfileException
import app.awsvpn.sso.ServerResolver
import java.io.IOException
import java.io.StringReader

/**
 * Keeps up to five AWS profiles of the app. It holds only public data: the CA certificate, the server
 * name and the fixed login `N/A` / `ACS::35001` that AWS expects before the browser sign-in.
 */
object ProfileStore {
    private const val PREFS = "aws_vpn"
    private const val KEY_UUIDS = "uuids"

    const val MAX_PROFILES = 5

    /** A saved profile as shown in the list. */
    data class Entry(val uuid: String, val name: String, val host: String)

    /** Saved profiles in the order they were imported. */
    fun list(ctx: Context): List<Entry> {
        val p = prefs(ctx)
        val all = uuids(ctx)
        val entries = all.mapNotNull { id ->
            val prof = ProfileManager.get(ctx, id) ?: return@mapNotNull null
            Entry(id, prof.mName ?: "VPN", p.getString("host_$id", "") ?: "")
        }
        // Forget profiles that cannot be loaded, so they do not count against the limit.
        if (entries.size != all.size) saveUuids(ctx, entries.map { it.uuid })
        return entries
    }

    private fun uuids(ctx: Context): List<String> =
        (prefs(ctx).getString(KEY_UUIDS, "") ?: "").split(',').filter { it.isNotEmpty() }

    private fun saveUuids(ctx: Context, ids: List<String>) {
        prefs(ctx).edit().putString(KEY_UUIDS, ids.joinToString(",")).apply()
    }

    /** Remove one saved profile. Nothing else is stored, so this leaves no data of the login. */
    fun delete(ctx: Context, uuid: String) {
        val manager = ProfileManager.getInstance(ctx)
        ProfileManager.get(ctx, uuid)?.let { manager.removeProfile(ctx, it) }
        manager.saveProfileList(ctx)
        saveUuids(ctx, uuids(ctx) - uuid)
        prefs(ctx).edit().remove("host_$uuid").apply()
    }

    /** True when another profile already has this name (letters in any case count as the same). */
    fun nameTaken(ctx: Context, name: String, exceptUuid: String? = null): Boolean =
        list(ctx).any { it.uuid != exceptUuid && it.name.equals(cleanName(name, ""), ignoreCase = true) }

    /** Throws [ProfileException] when the name is already used by another profile. */
    fun rename(ctx: Context, uuid: String, name: String) {
        val profile = ProfileManager.get(ctx, uuid) ?: return
        if (nameTaken(ctx, name, uuid)) throw ProfileException(ctx.getString(R.string.profiles_name_taken))
        profile.mName = cleanName(name, profile.mName ?: "VPN")
        ProfileManager.saveProfile(ctx, profile)
    }

    private fun cleanName(name: String, fallback: String) =
        name.trim().replace(Regex("\\s+"), " ").take(40).ifEmpty { fallback }

    /**
     * Import an .ovpn text under [name] (the file name by default). Throws [ProfileException],
     * for example when [MAX_PROFILES] profiles are already saved.
     */
    fun import(ctx: Context, ovpnText: String, name: String) {
        if (list(ctx).size >= MAX_PROFILES) {
            throw ProfileException(ctx.getString(R.string.profiles_max, MAX_PROFILES))
        }
        if (nameTaken(ctx, name)) throw ProfileException(ctx.getString(R.string.profiles_name_taken))
        val imported = OvpnImporter.parse(ovpnText)
        if (imported.verifyX509Name.isNullOrEmpty()) {
            // We connect to an address found by DNS, so the certificate name must be checked.
            throw ProfileException(ctx.getString(R.string.profiles_no_name_check))
        }
        val parser = ConfigParser()
        val profile: VpnProfile = try {
            parser.parseConfig(StringReader(imported.config + "remote ${imported.host} ${imported.port} ${imported.proto}\n"))
            parser.convertProfile()
        } catch (e: IOException) {
            throw ProfileException(ctx.getString(R.string.profiles_unreadable))
        } catch (e: ConfigParser.ConfigParseError) {
            throw ProfileException(ctx.getString(R.string.profiles_error, e.message))
        }
        profile.mName = cleanName(name, "VPN")
        // Login for the first connection. This is not a secret: AWS only asks for the port.
        profile.mAuthenticationType = VpnProfile.TYPE_USERPASS
        profile.mUsername = AwsProtocol.FIRST_USER
        profile.mPassword = AwsProtocol.FIRST_PASSWORD
        // Everything that is not in the tunnel must keep working normally (no blocking of IPv6).
        profile.mBlockUnusedAddressFamilies = false
        profile.mUseCustomConfig = true
        profile.mCustomConfigOptions = (profile.mCustomConfigOptions ?: "") + "\nauth-nocache\n"

        val manager = ProfileManager.getInstance(ctx)
        manager.addProfile(profile)
        ProfileManager.saveProfile(ctx, profile)
        manager.saveProfileList(ctx)
        saveUuids(ctx, uuids(ctx) + profile.uuidString)
        prefs(ctx).edit().putString("host_${profile.uuidString}", imported.host).apply()
    }

    /**
     * Find the server address once and put it into the profile, so both connections of one login
     * use the same server. Must not run on the main thread. Throws [ProfileException].
     */
    fun prepareConnection(ctx: Context, uuid: String): VpnProfile {
        val host = prefs(ctx).getString("host_$uuid", null)
        val profile = ProfileManager.get(ctx, uuid)
        if (profile == null || host == null) throw ProfileException(ctx.getString(R.string.profiles_import_first))
        profile.mConnections[0].mServerName = ServerResolver.resolve(host)
        ProfileManager.saveProfile(ctx, profile)
        return profile
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
