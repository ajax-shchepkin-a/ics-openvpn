import java.util.Properties

/*
 * Copyright (c) 2012-2016 Arne Schwabe
 * Distributed under the GNU GPL v2 with additional terms. For full terms see the file doc/LICENSE.txt
 */

plugins {
    alias(libs.plugins.android.application)
}

// Address and period of the update check, from android/update.properties.
val updateProps = Properties().apply {
    val f = file("../../update.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val updateManifestUrl: String = (updateProps.getProperty("manifest_url") ?: "").trim()
val updateIntervalHours: Int = updateProps.getProperty("check_interval_hours")?.trim()?.toIntOrNull()?.takeIf { it >= 1 }
    ?: 12.also { logger.warn("update.properties: check_interval_hours is missing or below 1, using 12") }

// Build number: the number of commits of the repository that holds this one as a submodule (or of this repository).
val buildNumber: Int = run {
    fun git(vararg args: String): String = providers.exec {
        commandLine("git", "-C", rootDir.absolutePath, *args)
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()
    val top = git("rev-parse", "--show-superproject-working-tree").ifEmpty { rootDir.absolutePath }
    providers.exec {
        commandLine("git", "-C", top, "rev-list", "--count", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim().toIntOrNull() ?: 1
}

// Release builds carry the two phone ABIs. The emulator smoke test builds x86_64 with -Pawsvpn.abis=x86_64.
val abis: List<String> = (project.findProperty("awsvpn.abis") as String? ?: "arm64-v8a,armeabi-v7a").split(',')

fun obtainTestBuildType(): String {
    var result = "debug";

    if (project.hasProperty("testBuildType")) {
        result = project.property("testBuildType").toString()
    }
    return result
}

android {
    buildFeatures {
        aidl = true
        buildConfig = true
    }
    namespace = "de.blinkt.openvpn"
    compileSdk = 37
    //compileSdkPreview = "UpsideDownCake"

    // Also update runcoverity.sh
    ndkVersion = "30.0.14904198"

    defaultConfig {
        applicationId = "app.awsvpn.client"
        minSdk = 23
        targetSdk = 37
        //targetSdkPreview = "UpsideDownCake"
        versionCode = buildNumber
        versionName = "1.0.1"
        ndk {
            abiFilters += abis
        }
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"${updateManifestUrl.replace("\"", "")}\"")
        buildConfigField("int", "UPDATE_INTERVAL_HOURS", "$updateIntervalHours")
        externalNativeBuild {
            cmake {
                //arguments+= "-DCMAKE_VERBOSE_MAKEFILE=1"
            }
        }
    }

    androidResources {
        // The app has English texts only.
        localeFilters += listOf("en")
    }

    externalNativeBuild {
        cmake {
            path = File("${projectDir}/src/main/cpp/CMakeLists.txt")
        }
    }

    sourceSets {
        getByName("main") {
            assets.directories.add("build/ovpnassets")
        }

    }

    signingConfigs {
        create("release") {
            // Values come from Gradle properties (for example a file passed by tools/build-release.sh).
            val keystoreFile: String? = project.findProperty("keystoreFile")?.toString()
            storeFile = keystoreFile?.let { file(it) }
            storePassword = project.findProperty("keystorePassword")?.toString()
            keyPassword = project.findProperty("keystoreAliasPassword")?.toString()
            keyAlias = project.findProperty("keystoreAlias")?.toString()
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    lint {
        enable += setOf(
            "BackButton",
            "EasterEgg",
            "StopShip",
            "IconExpectedSize",
            "GradleDynamicVersion",
            "NewerVersionAvailable"
        )
        checkOnly += setOf("ImpliedQuantity", "MissingQuantity")
        disable += setOf("MissingTranslation", "UnsafeNativeCodeLocation")
    }


    buildTypes {
        getByName("release") {
            if (project.hasProperty("keystoreFile")) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                logger.warn("keystoreFile is not set: the release build is signed with the debug key")
                signingConfig = signingConfigs.getByName("debug")
            }

            optimization {
                enable = true
                keepRules {
                    files.add(getDefaultProguardFile("proguard-android-optimize.txt"))
                    files.add(file("proguard-rules.pro"))
                }
            }
            isShrinkResources = true
        }
        getByName("debug")
        {
            optimization {
                enable = false
            }
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    testBuildType = obtainTestBuildType()

    compileOptions {
        targetCompatibility = JavaVersion.VERSION_17
        sourceCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(project(":aws-sso"))
    implementation(project(":updates"))
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.core.ktx)
    // Encrypts the saved profiles.
    implementation(libs.androidx.security.crypto)
    implementation(libs.kotlin)

    testImplementation(libs.androidx.test.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin)
    testImplementation(libs.mockito.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.json)
}

// Upstream code uses deprecated APIs; keep the build output free of those notes.
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-XDsuppressNotes")
}
