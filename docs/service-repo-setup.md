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
    id 'com.clingrove.service' version '1.1.1'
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

## c. `.github/workflows/ci.yml`

```yaml
name: ci
on:
  pull_request:
  push:
    branches: [main]
permissions:
  contents: read
  packages: read
jobs:
  ci:
    uses: clingrove/clingrove-build-plugin/.github/workflows/service-ci.yml@v1
    secrets: inherit   # passes GPR_READ_USER / GPR_READ_TOKEN
```

Runs `./gradlew check`, `./gradlew bootJar`, `docker build` (no push) and hadolint. The repo needs
a `Dockerfile` at its root that copies `build/libs/app.jar` (the service template has one).

## d. `.github/workflows/release.yml`

```yaml
name: release
on:
  push:
    tags: ['v*']
permissions:
  contents: read
jobs:
  release:
    permissions:
      contents: read
      packages: write
    uses: clingrove/clingrove-build-plugin/.github/workflows/service-release.yml@v1
    secrets: inherit   # passes GPR_READ_USER / GPR_READ_TOKEN
```

To release: merge to `main`, then `git tag v0.1.0 && git push origin v0.1.0`. The image is
`ghcr.io/clingrove/<repository name>`, tags `0.1.0` and `sha-<short>`; the SBOM is an artifact of
the run. A critical vulnerability in the image fails the release before anything is pushed.

Both callers need the `GPR_READ_USER` / `GPR_READ_TOKEN` repository secrets and the workflow
access setting: [lib-repo-setup.md](lib-repo-setup.md), part d (same for services). The push
itself uses the repo's own `GITHUB_TOKEN`.

## e. Bump the train

1. Pick the train in the `clingrove-platform-dependencies` README, "Trains".
2. Change the one line `train = '...'` in `build.gradle`.
3. Run `./gradlew build` and open a PR. `./gradlew dependencies --configuration runtimeClasspath`
   shows the resulting versions.

The train does not change Spring Boot: its version comes with the build plugin, so bump
`id 'com.clingrove.service' version '...'` for that.
