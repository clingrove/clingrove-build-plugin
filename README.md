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

The plugin is currently a skeleton: `LibraryPlugin` is registered but applies no rules yet.
Upcoming tasks add the Java 21 / JUnit 5 / JAR conventions (CLG-3), publishing (CLG-4) and SBOM (CLG-5).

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
```
