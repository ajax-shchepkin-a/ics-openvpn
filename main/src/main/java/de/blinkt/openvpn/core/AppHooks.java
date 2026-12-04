/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */

package de.blinkt.openvpn.core;

import de.blinkt.openvpn.VpnProfile;

/**
 * The points where the host app takes part in the connection. The VPN code calls these static
 * methods and does not know the app behind them. Without registered hooks every call does nothing.
 */
public final class AppHooks {
    private AppHooks() {
    }

    /**
     * A sign-in step between a refused connection and the next one, for servers that answer the
     * first connection with a challenge (for example a browser sign-in).
     */
    public interface ExternalAuth {
        /**
         * Offer the server message of a failed authentication.
         *
         * @return true when the host took over. The service then stays alive until the host calls
         * {@link OpenVPNService#externalAuthFinished}.
         */
        boolean begin(OpenVPNService service, VpnProfile profile, String serverMessage);

        /** True from {@link #begin} until the sign-in has ended. */
        boolean isActive();

        /** Stop a running sign-in. Returns true when there is one. */
        boolean cancel();

        /** Called by the service when it has handled the end of the sign-in. */
        void end();
    }

    /** Cleans text before it reaches a log, so that no secret is written. */
    public interface TextFilter {
        String filter(String text);
    }

    private static volatile ExternalAuth externalAuth;
    private static volatile TextFilter textFilter;

    public static void setExternalAuth(ExternalAuth auth) {
        externalAuth = auth;
    }

    public static void setTextFilter(TextFilter filter) {
        textFilter = filter;
    }

    static boolean beginExternalAuth(OpenVPNService service, VpnProfile profile, String serverMessage) {
        ExternalAuth auth = externalAuth;
        return auth != null && auth.begin(service, profile, serverMessage);
    }

    static boolean externalAuthActive() {
        ExternalAuth auth = externalAuth;
        return auth != null && auth.isActive();
    }

    static boolean cancelExternalAuth() {
        ExternalAuth auth = externalAuth;
        return auth != null && auth.cancel();
    }

    static void endExternalAuth() {
        ExternalAuth auth = externalAuth;
        if (auth != null) {
            auth.end();
        }
    }

    /** Applies the registered filter; returns the text unchanged when there is none. */
    public static String filterText(String text) {
        TextFilter filter = textFilter;
        return filter == null ? text : filter.filter(text);
    }
}
