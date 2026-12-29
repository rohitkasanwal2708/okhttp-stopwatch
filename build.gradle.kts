plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.maven.publish) apply false
    alias(libs.plugins.api.validator)
}

// The public API of both libraries is written to their api/ folders. `apiCheck`, part of `check`,
// fails when the code no longer matches; `apiDump` writes the files again after a wanted change.
apiValidation {
    ignoredProjects += "sample"
    // Room writes Java classes there; nothing in it is for apps.
    ignoredPackages += "io.github.rohitkasanwal2708.stopwatch.internal"
}
