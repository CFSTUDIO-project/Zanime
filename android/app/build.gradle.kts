plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** Build-time configuration from a Gradle property or an environment variable. */
fun setting(name: String, fallback: String = ""): String =
    providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }
        ?: fallback

fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val buildNumber = setting("ZANIME_BUILD_NUMBER", "1").toInt()
val keystorePath = setting("ZANIME_KEYSTORE_FILE")

android {
    namespace = "app.zanime"
    // Compose 1.13 needs the Android 37.1 APIs at compile time. This only raises what the
    // code is compiled against. targetSdk and minSdk below decide how the app behaves.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "app.zanime"
        minSdk = 26
        targetSdk = 36
        // Every CI build is a new version: 0.1.<run number>. The number also decides which build is newer.
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"

        // Public values only. Never put a service-role key or any secret here.
        buildConfigField("String", "SUPABASE_URL", quoted(setting("SUPABASE_URL").trimEnd('/')))
        buildConfigField("String", "SUPABASE_ANON_KEY", quoted(setting("SUPABASE_ANON_KEY")))
        buildConfigField(
            "String",
            "SUPPORT_URL",
            quoted(setting("ZANIME_SUPPORT_URL", "https://zanime-support.vercel.app").trimEnd('/')),
        )
    }

    signingConfigs {
        // One stable key signs every CI build, so each build installs over the one before it.
        // CI supplies the key through the environment. Without it (a local build) the release
        // build is signed with Android's debug key so that it still installs.
        if (keystorePath.isNotBlank()) {
            create("zanime") {
                storeFile = file(keystorePath)
                storeType = "pkcs12"
                storePassword = setting("ZANIME_KEYSTORE_PASSWORD")
                keyAlias = setting("ZANIME_KEY_ALIAS", "zanime")
                keyPassword = setting("ZANIME_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 stays off until a minified build has been tried on a phone. The app is small enough without it.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (keystorePath.isNotBlank()) "zanime" else "debug")
        }
    }

    lint {
        // The release build must not stop on lint's own opinions. Tests and the compiler still do.
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        // Compose APIs that are still marked experimental but are what the app is built on.
        // Named as strings so that a marker which has since been removed only warns.
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.animation.ExperimentalSharedTransitionApi",
            "androidx.compose.ui.text.ExperimentalTextApi",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
}

dependencies {
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.browser)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)

    testImplementation(libs.junit)
}
