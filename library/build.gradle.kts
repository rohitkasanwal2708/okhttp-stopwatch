plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.maven.publish)
}

android {
    namespace = "io.github.rohitkasanwal2708.stopwatch"
    compileSdk = libs.versions.compileSdk.get().toInt()
    resourcePrefix = "httpstopwatch_"

    defaultConfig {
        // Lower than most apps need; the one newer API (a DNS lookup that skips the cache) checks the version itself.
        minSdk = libs.versions.minSdk.get().toInt()
        consumerProguardFiles("consumer-rules.pro")
    }

    buildFeatures {
        compose = true
    }

    sourceSets {
        // The public config and model: one source, compiled into this library and into the no-op one.
        getByName("main").java.srcDir("src/common/java")
        // Uses the whole public API; the no-op library compiles the same file.
        getByName("test").java.srcDir("src/apiCheck/java")
    }

    testOptions {
        // Plain JVM tests touch a few framework classes (Build.VERSION, Log); defaults instead of "Stub!".
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}


kotlin {
    // Everything public is marked so; nothing becomes part of the API by accident.
    explicitApi()
}

dependencies {
    // The public API takes and returns OkHttp types.
    api(libs.okhttp)

    implementation(libs.core.ktx)
    implementation(libs.coroutines.android)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // Android's org.json is only a stub on the JVM; the tests of the saved calls need the real one.
    testImplementation(libs.json)
}

mavenPublishing {
    // Uploads to the Central Portal; the release itself is a click there, or publishAndReleaseToMavenCentral.
    publishToMavenCentral()
    // Central wants signed files. Without a key, as for publishToMavenLocal, nothing is signed.
    if (listOf("signing.keyId", "signingInMemoryKey").any { providers.gradleProperty(it).isPresent }) signAllPublications()
}
