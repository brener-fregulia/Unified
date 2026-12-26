// Unified Protocol (Library): plain Java, no Minecraft, Fabric, Paper or Kotlin on any classpath (Q-SC2).
plugins {
    `java-library`
}

version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "unified.protocol")
    }
}

tasks.test {
    useJUnitPlatform()
}
