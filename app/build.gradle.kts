import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "com.llamacorp.equate"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.llamacorp.equate"
        minSdk = 26
        targetSdk = 36
        versionCode = 30100
        versionName = "3.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { viewBinding = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
    testOptions { animationsDisabled = true }
}
kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":core"))
    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.activity:activity-ktx:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-savedstate:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.work:work-runtime-ktx:2.11.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
}

// Keep offline attribution in sync with what Gradle actually resolves, including transitives.
val verifyRuntimeNotices by tasks.registering {
    group = "verification"
    description = "Check that every release dependency is included in the in-app license list."
    val notice = layout.projectDirectory.file("src/main/assets/licenses/runtime-components.txt")
    val release = configurations.named("releaseRuntimeClasspath")
    inputs.file(notice)
    doLast {
        val resolved = release.get().incoming.artifacts.artifacts.mapNotNull {
            (it.id.componentIdentifier as? ModuleComponentIdentifier)?.displayName
        }.toSortedSet()
        val documented = notice.asFile.readLines().filter(String::isNotBlank).toSortedSet()
        check(resolved == documented) {
            "Review third-party licenses. Missing ${resolved - documented}. Removed ${documented - resolved}."
        }
        logger.lifecycle("Verified ${resolved.size} release components against the bundled license inventory.")
    }
}
tasks.named("check") { dependsOn(verifyRuntimeNotices) }
