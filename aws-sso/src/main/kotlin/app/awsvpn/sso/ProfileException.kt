/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */
package app.awsvpn.sso

/** The profile or the server cannot be used. [message] is meant for the user. */
class ProfileException(message: String) : Exception(message)
