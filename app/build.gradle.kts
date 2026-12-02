plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.shubhamsinha2009.cartube"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.shubhamsinha2009.cartube"
        minSdk = 29
        targetSdk = 35
        versionCode = 13
        versionName = "1.7"
    }
    buildTypes {
        release {
            // ponytail: signed with the debug key so it installs over the debug build (same signature, keeps
            // login and settings); a dedicated keystore is needed before publishing anywhere.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // Lists the values-* languages for Android 13+'s per-app language setting (Settings > Apps > CarTube > Language);
    // the default language is in res/resources.properties.
    androidResources { generateLocaleConfig = true }
}

// APK named cartube-<version>-<buildType>.apk
base.archivesName = "cartube-" + android.defaultConfig.versionName

// One line per passed test: the spec checks are proven by these lines.
tasks.withType<Test>().configureEach {
    testLogging { events("passed", "failed", "skipped") }
}

dependencies {
    implementation("androidx.car.app:app:1.4.0")
    // Document-start script (ad data stripped before the page reads it).
    implementation("androidx.webkit:webkit:1.12.1")
    testImplementation("junit:junit:4.13.2")
    // android.jar's org.json is a throwing stub on the JVM; the real one runs the feed parser in tests.
    testImplementation("org.json:json:20240303")
}
