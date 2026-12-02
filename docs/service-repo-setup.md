# Service repo setup

How a Clingrove service (a Spring Boot application) uses `com.clingrove.service`.
Services ship Docker images; no service publishes a jar to GitHub Packages.

## a. `settings.gradle`

GitHub Packages needs a token even for reads. On a laptop put `gpr.user` / `gpr.key` (a token with
`read:packages`) in `~/.gradle/gradle.properties`, never in the repo; otherwise env
`GITHUB_ACTOR` / `GITHUB_TOKEN` is used (see [lib-repo-setup.md](lib-repo-setup.md), part d, for CI).

```groovy
pluginManagement {
    repositories {
        maven {
            url = 'https://maven.pkg.github.com/clingrove/clingrove-build-plugin'
            credentials {
                username = providers.gradleProperty('gpr.user').orElse(providers.environmentVariable('GITHUB_ACTOR')).get()
                password = providers.gradleProperty('gpr.key').orElse(providers.environmentVariable('GITHUB_TOKEN')).get()
            }
        }
        gradlePluginPortal()
    }
}

rootProject.name = 'clingrove-<name>'
```

The plugin itself adds the dependency repositories to the project: Maven Central and the GitHub
Packages of the version set and the clingrove libs, with the same credentials. So there is no
`dependencyResolutionManagement` block: Gradle ignores its repositories when the project has its
own, and `FAIL_ON_PROJECT_REPOS` would fail the build.

## b. `build.gradle`

```groovy
plugins {
    id 'com.clingrove.service' version '1.1.0'
}

group = 'com.clingrove'
description = '<one line: what this service does>'

clingrove {
    train = '2026.1.3'   // required: release train
}

dependencies {
    // No versions: clingrove libs come from the train, the rest from the Spring Boot BOM.
    implementation 'org.springframework.boot:spring-boot-starter-webmvc'
    implementation 'com.clingrove:clingrove-platform-core'

    testImplementation 'org.springframework.boot:spring-boot-starter-test'
}
```

Without a train the build fails with "clingrove.train is required". Do not add
`id 'org.springframework.boot'` or the Spring Boot BOM: the plugin does both.

`./gradlew build` runs the tests, writes `build/reports/jacoco/test/html/index.html` and the
layered jar `build/libs/app.jar`.

## c. Bump the train

1. Pick the train in the `clingrove-platform-dependencies` README, "Trains".
2. Change the one line `train = '...'` in `build.gradle`.
3. Run `./gradlew build` and open a PR. `./gradlew dependencies --configuration runtimeClasspath`
   shows the resulting versions.

The train does not change Spring Boot: its version comes with the build plugin, so bump
`id 'com.clingrove.service' version '...'` for that.
