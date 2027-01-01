import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
}

// Release signing credentials live in keystore.properties (git-ignored) next to the keystore.
// Falls back to the debug key when the file is absent so a clean checkout still builds.
val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

android {
    namespace = "com.example.universalremote"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.universalremote"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (keystoreProperties.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
            signingConfig = if (keystoreProperties.isNotEmpty()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.okhttp)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    // android.jar ships stub org.json classes that throw in plain JVM unit
    // tests; the real implementation lets the Samsung/LG event parsers be tested.
    testImplementation(libs.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

ktlint {
    version.set("1.5.0")
    android.set(true)
    ignoreFailures.set(false)
    filter {
        // Generated/templated build dirs are never source we want formatted.
        exclude { it.file.path.contains("${File.separator}build${File.separator}") }
    }
}

// ktlint-gradle 13.1 with AGP 9 only registers the .kts script check, so the CLI is invoked
// directly for the Android source sets to make sure app/src is actually linted.
val ktlintCli: Configuration = configurations.create("ktlintCli")

dependencies {
    ktlintCli("com.pinterest.ktlint:ktlint-cli:1.5.0")
}

tasks.register<JavaExec>("ktlintSourceCheck") {
    group = "verification"
    description = "Runs the ktlint CLI over all Kotlin sources in app/src."
    dependsOn(configurations.getByName("ktlintCli"))
    classpath(configurations.getByName("ktlintCli"))
    mainClass.set("com.pinterest.ktlint.Main")
    args(
        "--relative",
        "src/main/**/*.kt",
        "src/test/**/*.kt",
        "src/androidTest/**/*.kt"
    )
}

tasks.register<JavaExec>("ktlintSourceFormat") {
    group = "formatting"
    description = "Auto-formats all Kotlin sources in app/src with the ktlint CLI."
    dependsOn(configurations.getByName("ktlintCli"))
    classpath(configurations.getByName("ktlintCli"))
    mainClass.set("com.pinterest.ktlint.Main")
    args(
        "--relative",
        "-F",
        "src/main/**/*.kt",
        "src/test/**/*.kt",
        "src/androidTest/**/*.kt"
    )
}

tasks.named("check") {
    dependsOn("ktlintSourceCheck")
}
