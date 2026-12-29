plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.maven.publish)
}

android {
    namespace = "io.github.rohitkasanwal2708.stopwatch.noop"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }

    sourceSets {
        // The public config and model: the very files the real library compiles.
        getByName("main").java.srcDir("../library/src/common/java")
        // Uses the whole public API; it must compile here exactly as it does against the real library.
        getByName("test").java.srcDir("../library/src/apiCheck/java")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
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

    testImplementation(libs.junit)
}

mavenPublishing {
    // Uploads to the Central Portal; the release itself is a click there, or publishAndReleaseToMavenCentral.
    publishToMavenCentral()
    // Central wants signed files. Without a key, as for publishToMavenLocal, nothing is signed.
    if (listOf("signing.keyId", "signingInMemoryKey").any { providers.gradleProperty(it).isPresent }) signAllPublications()
}
