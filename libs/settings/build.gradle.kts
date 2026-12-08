plugins {
    base
}

// Unified Settings (Library): only the shared version (gradle.properties) lives here; the code is in :common,
// :fabric and :neoforge (README.md). `./gradlew :libs:settings:build` builds and tests all three.
tasks.named("build") {
    dependsOn(":libs:settings:common:build", ":libs:settings:fabric:build", ":libs:settings:neoforge:build")
}
