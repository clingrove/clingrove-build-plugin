# clingrove-build-plugin

Gradle plugins that define **how** Clingrove platform libs and services are built.
Each repo applies one plugin id instead of copying build rules.

| Plugin id | For | Setup |
| --- | --- | --- |
| `com.clingrove.library` | platform libs (`clingrove-platform-*`), published to GitHub Packages | [docs/lib-repo-setup.md](docs/lib-repo-setup.md) |
| `com.clingrove.service` | services (Spring Boot apps), shipped as Docker images, no jar published | [docs/service-repo-setup.md](docs/service-repo-setup.md) |

| Item | Value |
| --- | --- |
| Coordinates | `com.clingrove:clingrove-build-plugin:1.0.0-SNAPSHOT` |
| Java | 21 |
| Build DSL | Gradle, Groovy DSL |
| Published to | Maven Local for local checks; releases go to GitHub Packages via CI on tag (CLG-4, CLG-7) |

## What `com.clingrove.library` configures

| Concern | What a lib gets |
| --- | --- |
| Java | `java-library` plugin, Java 21 toolchain |
| Compile | UTF-8, `-parameters`, `-Xlint:all -Werror` (any compiler warning fails the build) |
| JARs | main, `-sources` and `-javadoc` JARs |
| Javadoc | UTF-8, `-Xdoclint:all,-missing`: broken Javadoc fails, missing comments only warn |
| Tests | JUnit Platform; failed tests logged with full exception output |
| Test dependencies | `junit-bom` (`5.14.4`), `junit-jupiter`, `junit-platform-launcher`; version kept in `LibraryPlugin.JUNIT_VERSION` |
| Coverage | `jacoco`; `jacocoTestReport` (XML + HTML) runs after `test` and on `check`. No threshold enforced yet |
| Publishing | `maven-publish`; one `mavenJava` publication (main, sources, javadoc JARs). POM: name, description (required), url and SCM `https://github.com/clingrove/<name>`, licence Apache-2.0, organization Clingrove |
| SBOM | CycloneDX (`org.cyclonedx.bom`); `cyclonedxDirectBom` writes a JSON SBOM of `runtimeClasspath` (no test deps) on every `build`, published with classifier `cyclonedx` |

Not yet: dependency vulnerability scan (OWASP dependency-check, fail on CVSS ≥ 7.0). Deferred
because dependency-check 13 needs an NVD API key to run.

## What `com.clingrove.service` configures

| Concern | What a service gets |
| --- | --- |
| Java | `java` plugin, Java 21 toolchain |
| Spring Boot | `org.springframework.boot` (4.0.11, the version of the platform libs), build info |
| Repositories | Maven Central, GitHub Packages of the version set and the clingrove libs |
| Versions | `clingrove { train = '...' }` (required): version set `clingrove-platform-dependencies:<train>` plus the Spring Boot BOM, on `implementation` and `testImplementation` |
| Tests | JUnit Platform (launcher included); `jacocoTestReport` (XML + HTML) runs after `test` |
| JAR | `bootJar` writes a layered `build/libs/app.jar`; the plain `jar` is disabled |

## Build

```bash
./gradlew build          # Windows: gradlew.bat build
```

`build` runs `check`, which runs both test suites:

| Suite | Where | What it does |
| --- | --- | --- |
| Unit tests (`test`) | `src/test/java` | Apply the plugin to a `ProjectBuilder` project and check its configuration |
| Functional tests (`functionalTest`) | `src/functionalTest/java` | Run real Gradle builds (Gradle TestKit `GradleRunner`) of a fixture lib and a sample service (with stub clingrove packages) in a temp folder: `app.jar`, missing train, JARs, Java 21 bytecode, JUnit 5, `-Werror`, publishing (POM + SBOM), GitHub Packages opt-in, SBOM content, missing description |

Run only the functional tests:

```bash
./gradlew functionalTest
```

The functional tests download the fixture's dependencies (JUnit, JaCoCo, commons-lang3) on
the first run; the TestKit dir `.gradle/test-kit` is shared between tests and runs, so later
runs reuse those caches.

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

group = 'com.clingrove'
version = '0.0.1-SNAPSHOT'
description = 'What this lib does'   // required: publishing fails without it

repositories {
    mavenCentral()   // the plugin adds JUnit test dependencies but no repositories
}
```

Reports after `./gradlew build`: `build/libs/` (JARs), `build/reports/jacoco/test/html/index.html` (coverage).

## SBOM

Every `./gradlew build` writes the lib's SBOM to
`build/reports/cyclonedx/<name>-<version>-cyclonedx.json`. It lists the runtime dependencies only.
`publishToMavenLocal` publishes it next to the JARs as `<name>-<version>-cyclonedx.json`.

The SBOM is an inventory only (no vulnerability lookup), so it needs no network access or API key.

## Publish a lib

For local checks, publish to Maven Local. Releases go to GitHub Packages from CI when a
tag is pushed (CLG-7). Publishing to GitHub Packages is turned on with the opt-in switch
below (CLG-4).

Local check:

```bash
./gradlew publishToMavenLocal
```

The JAR, `-sources.jar`, `-javadoc.jar`, `-cyclonedx.json` and POM land in
`~/.m2/repository/com/clingrove/<name>/<version>/`. `-SNAPSHOT` versions are fine here.

### GitHub Packages (off by default)

The GitHub Packages repository (`https://maven.pkg.github.com/clingrove/<name>`) is only
added when the build is run with `-Pclingrove.publish.github=true`. Credentials come from
env `GITHUB_ACTOR` / `GITHUB_TOKEN`, or from Gradle properties `gpr.user` / `gpr.key` in
`~/.gradle/gradle.properties` — **never in the repo**:

```properties
# ~/.gradle/gradle.properties (your home folder, not the project)
gpr.user=<your GitHub user>
gpr.key=<token with write:packages only>
```

```bash
./gradlew publish -Pclingrove.publish.github=true
```

If the property is set but no credentials are found, the build fails with a clear message.

## CI and releasing the plugin

Two GitHub Actions workflows (Java 21 Temurin, Gradle wrapper only):

| Workflow | Runs on | What it does |
| --- | --- | --- |
| `ci` (`.github/workflows/ci.yml`) | every PR, every push to `main` | `./gradlew check` (unit + functional tests); uploads test reports when it fails. Permission: `contents: read` |
| `release` (`.github/workflows/release.yml`) | push of a tag `v*.*.*` (not the moving `v1`) | checks the tag is `v<major>.<minor>.<patch>`, then `./gradlew check publish -PreleaseVersion=<version>`. Only this job has `packages: write` |

`-PreleaseVersion` replaces the default `1.0.0-SNAPSHOT`. `publish` sends the plugin JAR
and the plugin marker artifact to
`https://maven.pkg.github.com/clingrove/clingrove-build-plugin`, using the workflow's own
`GITHUB_TOKEN`; no secret is stored in the repo.

### Releasing

1. Merge the change to `main` (the `ci` check must be green).
2. Tag `main` and push the tag:

   ```bash
   git checkout main && git pull
   git tag v1.0.0 && git push origin v1.0.0
   ```

3. When `release` is green, GitHub → clingrove → Packages lists `com.clingrove.library`
   (plugin marker) and `clingrove-build-plugin` `1.0.0`.

### Consume a release from GitHub Packages

GitHub Packages needs a token even for reads. Put a token with `read:packages` in
`~/.gradle/gradle.properties` (`gpr.user`, `gpr.key`), or set `GITHUB_ACTOR` / `GITHUB_TOKEN`
(as in CI). Then in the lib:

```groovy
// settings.gradle
pluginManagement {
    repositories {
        maven {
            url 'https://maven.pkg.github.com/clingrove/clingrove-build-plugin'
            credentials {
                username = providers.gradleProperty('gpr.user').orElse(providers.environmentVariable('GITHUB_ACTOR')).get()
                password = providers.gradleProperty('gpr.key').orElse(providers.environmentVariable('GITHUB_TOKEN')).get()
            }
        }
        gradlePluginPortal()
    }
}
```

```groovy
// build.gradle
plugins {
    id 'com.clingrove.library' version '1.0.0'
}
```

## Reusable workflows for lib repos

Lib repos (`clingrove-platform-*`) do not copy CI. They call two reusable workflows from this
repo, and each lib's own workflow file is about five lines:

| Workflow | Lib calls it on | What it runs |
| --- | --- | --- |
| `.github/workflows/lib-ci.yml` | PRs and pushes to `main` | `./gradlew check` with read access to GitHub Packages; Docker available for Testcontainers |
| `.github/workflows/lib-release.yml` | tags `v*` | tag must be `v<x.y.z>` and match the build's version, then `./gradlew check publish -Pversion=<x.y.z> -Pclingrove.publish.github=true` |

Copy-paste files and the one-time GitHub settings for a lib repo: [docs/lib-repo-setup.md](docs/lib-repo-setup.md).

### Reusable workflows for service repos

| Workflow | Service calls it on | What it runs |
| --- | --- | --- |
| `.github/workflows/service-ci.yml` | PRs and pushes to `main` | `./gradlew check`, `./gradlew bootJar`, `docker build` (no push), hadolint |
| `.github/workflows/service-release.yml` | tags `v*` | tag must be `v<x.y.z>`; check, bootJar, image build, SBOM, scan (fails on critical), then push to `ghcr.io/clingrove/<repository name>` (`<x.y.z>` and `sha-<short>`) |

Copy-paste files for a service repo: [docs/service-repo-setup.md](docs/service-repo-setup.md).

### The `v1` tag

Lib and service repos reference the workflows as `...@v1`. `v1` is a lightweight tag that moves to the
latest compatible release commit of this repo. After merging a workflow change and tagging the
release (for example `v1.1.0`), move it:

```bash
git checkout main && git pull
git tag -f v1 && git push -f origin v1
```

The service workflows (CLG-121) are the same: until `v1` is moved to their merge commit, services
cannot call `service-ci.yml@v1` / `service-release.yml@v1`.

Only move `v1` for changes that keep lib repos working unchanged. A breaking change to the
workflows gets a new major tag (`v2`), and lib repos switch to it on purpose.

### Repository access (one-time)

The repos are private, so lib repos can only call these workflows after:
`clingrove-build-plugin` → Settings → Actions → General → Access →
**Accessible from repositories in the 'clingrove' organization**.

Lib CI also needs the repository secrets `GPR_READ_USER` / `GPR_READ_TOKEN` on each lib repo (a classic PAT with only
`read:packages`), passed by each lib with `secrets: inherit`: Maven packages are
repository-scoped, so a lib's `GITHUB_TOKEN` cannot read this plugin. See
[docs/lib-repo-setup.md](docs/lib-repo-setup.md), part d.
