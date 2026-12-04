/*
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */

// Sign-in logic for AWS Client VPN (SAML over the CRV1 challenge). Plain JVM code without Android
// classes, so it is tested on the development machine in seconds.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(libs.junit)
}
