plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appVersion = "1.17.0"
val appVersionCode = 10029

android {
    namespace = "com.polemarxos.phonevitals"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.polemarxos.phonevitals"
        minSdk = 29
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/release.jks")
            storePassword = "phonevitals"
            keyAlias = "phonevitals"
            keyPassword = "phonevitals"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

base.archivesName.set("PhoneVitals-$appVersion")

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.09.00")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.2")
    implementation("androidx.core:core-ktx:1.16.0")
    testImplementation("junit:junit:4.13.2")
    // Store screenshots and the layout check: only loaded with -Pscreenshots
    if (project.hasProperty("screenshots")) {
        testImplementation("org.robolectric:robolectric:4.18.1")
        testImplementation("io.github.takahirom.roborazzi:roborazzi:1.81.0")
        testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.81.0")
        testImplementation("androidx.compose.ui:ui-test-junit4")
        debugImplementation("androidx.compose.ui:ui-test-manifest")
    }
}

// Screens.kt (src/screens) needs the screenshot libraries: compile it only when they are there.
if (project.hasProperty("screenshots")) {
    android.sourceSets.getByName("test").kotlin.srcDir("src/screens/java")
}

// Rendering the real screens with Robolectric is slow: only with -Pscreenshots.
tasks.withType<Test>().configureEach {
    if (!project.hasProperty("screenshots")) exclude("**/Screens*") else systemProperty("roborazzi.test.record", "true")
    systemProperty("screenshots.dir", rootProject.file("store/screenshots").absolutePath)
}
