/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.client

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.OpenableColumns
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.Toast
import app.awsvpn.client.data.LogFiles
import app.awsvpn.client.data.ProfileStore
import app.awsvpn.client.sso.SignInReminder
import app.awsvpn.client.ui.ActionsSheet
import app.awsvpn.client.ui.Dialogs
import app.awsvpn.client.ui.HomeActions
import app.awsvpn.client.ui.HomePage
import app.awsvpn.client.ui.Insets
import app.awsvpn.client.ui.Palette
import app.awsvpn.client.ui.ProfilesActions
import app.awsvpn.client.ui.ProfilesPage
import app.awsvpn.client.ui.SheetActions
import app.awsvpn.client.ui.ThemeMode
import app.awsvpn.client.ui.ThemeSettings
import app.awsvpn.client.ui.Views
import app.awsvpn.client.ui.strictPrivateDns
import app.awsvpn.client.update.AppVersion
import app.awsvpn.client.update.UpdateScheduler
import app.awsvpn.client.update.UpdateSettings
import app.awsvpn.client.update.UpdateServerException
import app.awsvpn.client.update.UpdateSource
import app.awsvpn.sso.OvpnImporter
import app.awsvpn.updates.UpdateCheck
import app.awsvpn.updates.UpdateResult
import app.awsvpn.sso.ProfileException
import de.blinkt.openvpn.R
import de.blinkt.openvpn.core.ConnectionStatus
import de.blinkt.openvpn.core.IOpenVPNServiceInternal
import de.blinkt.openvpn.core.OpenVPNService
import de.blinkt.openvpn.core.ProfileManager
import de.blinkt.openvpn.core.VPNLaunchHelper
import de.blinkt.openvpn.core.VpnStatus
import kotlin.concurrent.thread

/**
 * The only screen. It has two pages, drawn like the AWS VPN Client: the home page (status line and
 * one card per profile, "Other actions" at the bottom) and the Profiles page (Add, Rename, Delete).
 * Only one profile can be connected at a time.
 */
class MainScreen : Activity(), VpnStatus.StateListener, HomeActions, ProfilesActions, SheetActions, DebugHooks.Host {
    private enum class Page { HOME, PROFILES }

    private lateinit var host: FrameLayout
    private lateinit var themeSettings: ThemeSettings
    private val state = ConnectionState()
    private var page = Page.HOME
    private var selectedUuid: String? = null
    private var insets = Insets(0, 0)
    private var service: IOpenVPNServiceInternal? = null
    private var pendingConnectUuid: String? = null
    private var backCallback: Any? = null
    private var lastKey: String? = null

    /** Counts start requests; a disconnect makes a running preparation obsolete. */
    @Volatile private var connectAttempt = 0

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            service = IOpenVPNServiceInternal.Stub.asInterface(binder)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
        }
    }

    private val night get() = themeSettings.isNight(resources.configuration)
    private fun views() = Views(this, Palette(night), insets)
    private fun dialogs() = Dialogs(this, views())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeSettings = ThemeSettings(this)
        window.setBackgroundDrawable(ColorDrawable(Palette(night).bg))
        host = FrameLayout(this)
        host.setOnApplyWindowInsetsListener { _, windowInsets ->
            val next = if (Build.VERSION.SDK_INT >= 30) {
                val i = windowInsets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                Insets(i.top, i.bottom)
            } else {
                @Suppress("DEPRECATION") Insets(windowInsets.systemWindowInsetTop, windowInsets.systemWindowInsetBottom)
            }
            if (next != insets) {
                insets = next
                render()
            }
            windowInsets
        }
        setContentView(host)
        if (Build.VERSION.SDK_INT >= 30) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (night) 0 else light, light)
        }
        render()
        DebugHooks.handle(this, intent)
        reconnectFrom(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        DebugHooks.handle(this, intent)
        reconnectFrom(intent)
    }

    /** The reminder after a sign-in that ran out of time starts the connection again. */
    private fun reconnectFrom(intent: Intent?) {
        val uuid = intent?.getStringExtra(SignInReminder.EXTRA_RECONNECT) ?: return
        intent.removeExtra(SignInReminder.EXTRA_RECONNECT)
        if (ProfileStore.list(this).any { it.uuid == uuid }) connect(uuid)
    }

    override fun onResume() {
        super.onResume()
        VpnStatus.addStateListener(this)
        bindService(Intent(this, OpenVPNService::class.java).setAction(OpenVPNService.START_SERVICE), connection, BIND_AUTO_CREATE)
        render()
    }

    override fun onPause() {
        super.onPause()
        VpnStatus.removeStateListener(this)
        unbindService(connection)
    }

    // --- pages and back ---

    private fun goTo(target: Page) {
        page = target
        if (Build.VERSION.SDK_INT >= 33) {
            val dispatcher = onBackInvokedDispatcher
            (backCallback as? android.window.OnBackInvokedCallback)?.let { dispatcher.unregisterOnBackInvokedCallback(it) }
            backCallback = null
            if (target == Page.PROFILES) {
                val cb = android.window.OnBackInvokedCallback { goTo(Page.HOME) }
                dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
                backCallback = cb
            }
        }
        render()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (page == Page.PROFILES) goTo(Page.HOME) else @Suppress("DEPRECATION") super.onBackPressed()
    }

    /** Redraw only when something that is shown has changed, so the screen does not flicker. */
    private fun render() {
        val entries = ProfileStore.list(this)
        val privateDns = strictPrivateDns(this, state.connected)
        val key = listOf(
            page, selectedUuid, insets, state.level, state.busy, state.startedUuid, VpnStatus.getLastConnectedVPNProfile(),
            themeSettings.mode, night, privateDns, entries,
        ).joinToString("|")
        if (key == lastKey && host.childCount > 0) return
        lastKey = key
        if (selectedUuid !in entries.map { it.uuid }) selectedUuid = null
        val v = views()
        val content = when (page) {
            Page.HOME -> HomePage(v, state, entries, privateDns, this).build()
            Page.PROFILES -> ProfilesPage(v, entries, selectedUuid, state.activeUuid, this).build()
        }
        host.removeAllViews()
        host.addView(content, FrameLayout.LayoutParams(-1, -1))
    }

    override fun updateState(stateName: String?, logmessage: String?, localizedResId: Int, level: ConnectionStatus, intent: Intent?) {
        runOnUiThread {
            state.update(level)
            render()
        }
    }

    override fun setConnectedVPN(uuid: String?) {}

    // --- HomeActions ---

    override fun connect(uuid: String) {
        pendingConnectUuid = uuid
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            // Ask now, before the sign-in: the sign-in response is short-lived.
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS)
            return
        }
        askVpnPermissionThenConnect()
    }

    private fun askVpnPermissionThenConnect() {
        val prepare = VpnService.prepare(this)
        if (prepare != null) startActivityForResult(prepare, REQ_VPN) else startConnection()
    }

    private fun startConnection() {
        val uuid = pendingConnectUuid ?: return
        state.startedUuid = uuid
        state.busy = true
        render()
        val attempt = ++connectAttempt
        thread(name = "connect") {
            try {
                val profile = ProfileStore.prepareConnection(applicationContext, uuid)
                // Disconnect during the preparation cancels the attempt.
                if (attempt == connectAttempt) VPNLaunchHelper.startOpenVpn(profile, applicationContext, "connect", true)
            } catch (e: Exception) {
                runOnUiThread {
                    state.busy = false
                    state.startedUuid = null
                    render()
                    val text = if (e is ProfileException) e.message else null
                    toast(text ?: getString(R.string.error_generic))
                }
            }
        }
    }

    override fun disconnect() {
        connectAttempt++
        state.busy = false
        try {
            service?.stopVPN(false)
        } catch (_: Exception) {
        }
        ProfileManager.setConnectedVpnProfileDisconnected(this)
        render()
    }

    override fun openProfiles() = goTo(Page.PROFILES)

    override fun openActions() {
        ActionsSheet(views(), ProfileStore.list(this).size, themeSettings.mode, UpdateSettings(this).autoCheck, this).show()
    }

    // --- ProfilesActions ---

    override fun back() = goTo(Page.HOME)

    override fun select(uuid: String) {
        selectedUuid = uuid
        render()
    }

    override fun add() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        startActivityForResult(intent, REQ_PICK)
    }

    override fun rename(entry: ProfileStore.Entry) {
        val d = dialogs()
        d.askName(getString(R.string.dialog_rename_title), entry.name, d.nameCheck(entry.uuid)) { name ->
            ProfileStore.rename(this, entry.uuid, name)
            render()
        }
    }

    override fun delete(entry: ProfileStore.Entry) {
        dialogs().confirmDelete(entry) {
            ProfileStore.delete(this, entry.uuid)
            selectedUuid = null
            toast(getString(R.string.profiles_deleted))
            render()
        }
    }

    // --- SheetActions ---

    override fun shareLogs() {
        val saved = try {
            LogFiles.save(this)
        } catch (e: java.io.IOException) {
            toast(getString(R.string.logs_save_failed))
            return
        }
        val files = LogFiles.list(this)
        if (files.size <= 1) {
            startActivity(LogFiles.shareIntent(this, saved))
        } else {
            dialogs().pickLog(files) { startActivity(LogFiles.shareIntent(this, it)) }
        }
    }

    override fun setAutoUpdates(enabled: Boolean) {
        UpdateSettings(this).autoCheck = enabled
        UpdateScheduler.schedule(this)
    }

    override fun checkUpdates() {
        val d = dialogs()
        if (!UpdateSource.configured) return d.message(getString(R.string.update_not_configured))
        toast(getString(R.string.update_checking))
        val installed = AppVersion.name(this)
        val shown = AppVersion.shown(this)
        thread(name = "update-check") {
            var failure = R.string.update_failed
            val result = try {
                UpdateCheck.evaluate(UpdateSource.fetch(), installed)
            } catch (e: UpdateServerException) {
                failure = R.string.update_unavailable
                null
            } catch (e: java.io.IOException) {
                null
            }
            runOnUiThread {
                when (result) {
                    null -> d.message(getString(failure))
                    UpdateResult.Invalid -> d.message(getString(R.string.update_invalid))
                    UpdateResult.UpToDate -> d.message(getString(R.string.update_latest, shown))
                    is UpdateResult.Available -> d.updateAvailable(result.manifest, shown) { url ->
                        try {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (e: android.content.ActivityNotFoundException) {
                            toast(getString(R.string.sso_no_browser))
                        }
                    }
                }
            }
        }
    }

    override fun pickTheme() {
        dialogs().pickTheme(themeSettings.mode) {
            themeSettings.mode = it
            recreate()
        }
    }

    override fun showAbout() = dialogs().about()

    // --- importing ---

    /** Ask for the profile name (the file name by default), then import. */
    private fun importFrom(text: String, defaultName: String) {
        val d = dialogs()
        d.askName(getString(R.string.dialog_name_title), uniqueName(defaultName), d.nameCheck()) { name ->
            try {
                ProfileStore.import(this, text, name)
                toast(getString(R.string.profiles_imported))
            } catch (e: ProfileException) {
                toast(e.message ?: getString(R.string.error_generic))
            }
            render()
        }
    }

    /** The file name, with " 2", " 3" and so on added when another profile already has it. */
    private fun uniqueName(base: String): String {
        if (!ProfileStore.nameTaken(this, base)) return base
        var i = 2
        while (ProfileStore.nameTaken(this, "$base $i")) i++
        return "$base $i"
    }

    private fun displayName(uri: Uri): String {
        val raw = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "VPN"
        return raw.substringBeforeLast('.', raw)
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_VPN -> if (resultCode == RESULT_OK) startConnection() else toast(getString(R.string.vpn_permission_needed))
            REQ_PICK -> data?.data?.let { uri ->
                val name = displayName(uri)
                // Read at most one byte more than the limit, so a file of unknown size cannot fill the memory.
                val bytes = contentResolver.openInputStream(uri)?.use { it.readNBytes(OvpnImporter.MAX_SIZE + 1) }
                if (bytes == null || bytes.size > OvpnImporter.MAX_SIZE) {
                    toast(getString(R.string.profiles_too_large))
                } else {
                    importFrom(bytes.toString(Charsets.UTF_8), name)
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // The VPN works without the notification, so continue in any case.
        if (requestCode == REQ_NOTIFICATIONS) askVpnPermissionThenConnect()
    }

    // --- DebugHooks.Host ---

    override fun importProfile(text: String, name: String) {
        try {
            ProfileStore.import(this, text, name)
        } catch (e: ProfileException) {
            toast(e.message ?: getString(R.string.error_generic))
        }
        render()
    }

    override fun applyTheme(mode: ThemeMode) {
        themeSettings.mode = mode
        recreate()
    }

    override fun showProfiles() = goTo(Page.PROFILES)

    override fun connectFirst() {
        ProfileStore.list(this).firstOrNull()?.let { connect(it.uuid) }
    }

    private companion object {
        const val REQ_VPN = 1
        const val REQ_PICK = 2
        const val REQ_NOTIFICATIONS = 3
    }
}
