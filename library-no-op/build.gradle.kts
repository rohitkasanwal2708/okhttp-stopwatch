plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    `maven-publish`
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

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

dependencies {
    // The public API takes and returns OkHttp types.
    api(libs.okhttp)

    testImplementation(libs.junit)
}

publishing {
    publications {
        register<MavenPublication>("release") {
            artifactId = "okhttp-stopwatch-no-op"
            afterEvaluate { from(components["release"]) }
        }
    }
}
