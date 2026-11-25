# clingrove-build-plugin

Gradle plugin that defines **how** every Clingrove platform lib is built and published.
Each lib applies one plugin id, `com.clingrove.library`, instead of copying build rules.

| Item | Value |
| --- | --- |
| Plugin id | `com.clingrove.library` |
| Coordinates | `com.clingrove:clingrove-build-plugin:1.0.0-SNAPSHOT` |
| Java | 21 |
| Build DSL | Gradle, Groovy DSL |
| Published to | Maven Local only (for now) |

## What the plugin configures

| Concern | What a lib gets |
| --- | --- |
| Java | `java-library` plugin, Java 21 toolchain |
| Compile | UTF-8, `-parameters`, `-Xlint:all -Werror` (any compiler warning fails the build) |
| JARs | main, `-sources` and `-javadoc` JARs |
| Javadoc | UTF-8, `-Xdoclint:all,-missing`: broken Javadoc fails, missing comments only warn |
| Tests | JUnit Platform; failed tests logged with full exception output |
| Test dependencies | `junit-bom` (`5.14.4`), `junit-jupiter`, `junit-platform-launcher`; version kept in `LibraryPlugin.JUNIT_VERSION` |
| Coverage | `jacoco`; `jacocoTestReport` (XML + HTML) runs after `test` and on `check`. No threshold enforced yet |

Not yet: publishing (CLG-4), SBOM (CLG-5).

## Build

```bash
./gradlew build          # Windows: gradlew.bat build
```

## Install locally

```bash
./gradlew publishToMavenLocal
```

This installs the plugin and its marker artifact
(`com.clingrove.library:com.clingrove.library.gradle.plugin`) into `~/.m2/repository`.

## Use it in a lib

`settings.gradle`:

```groovy
pluginManagement {
    repositories {
        mavenLocal()
        gradlePluginPortal()
    }
}
```

`build.gradle`:

```groovy
plugins {
    id 'com.clingrove.library' version '1.0.0-SNAPSHOT'
}

repositories {
    mavenCentral()   // the plugin adds JUnit test dependencies but no repositories
}
```

Reports after `./gradlew build`: `build/libs/` (JARs), `build/reports/jacoco/test/html/index.html` (coverage).
