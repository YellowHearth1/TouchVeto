import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/**
 * The key of published builds lives outside the repository; docs/SIGNING.md tells how to make it.
 * TOUCHVETO_SIGNING may name another file than the default one.
 */
val signingFile = file(
    providers.environmentVariable("TOUCHVETO_SIGNING").orNull
        ?: "${System.getProperty("user.home")}/.config/touchveto/signing.properties",
)
val signingValues = Properties().apply { if (signingFile.isFile) signingFile.reader().use(::load) }

/** A build for the builder's own phone: ./gradlew :app:assembleRelease -PdebugKey */
val useDebugKey = providers.gradleProperty("debugKey").isPresent

fun signingValue(name: String): String = requireNotNull(signingValues.getProperty(name)) {
    "$signingFile has no $name; see docs/SIGNING.md"
}

android {
    namespace = "org.neocities.yellowhearth1.touchveto"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        // Never change it after the first release: phones would take it for another app.
        applicationId = "org.neocities.yellowhearth1.touchveto"
        // Android 7.0: Compose needs it, and older versions cannot keep the spots where the lock
        // screen can read them after a restart.
        minSdk = 24
        targetSdk = 37
        versionCode = 11
        versionName = "0.0.11"
    }

    // A list of the libraries that is encrypted for Google Play only; nobody else could check it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        if (signingFile.isFile) {
            create("published") {
                storeFile = signingFile.parentFile.resolve(signingValue("storeFile"))
                storePassword = signingValue("storePassword")
                keyAlias = signingValue("keyAlias")
                keyPassword = signingValue("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = if (useDebugKey) signingConfigs.getByName("debug") else signingConfigs.findByName("published")
            if (signingConfig == null) {
                logger.warn("No signing key at $signingFile: the release APK will be unsigned and cannot be installed. See docs/SIGNING.md.")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    lint { warningsAsErrors = false }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
