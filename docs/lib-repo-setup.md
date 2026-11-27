# Lib repo setup

How a Clingrove lib repo (`clingrove-platform-*`) uses the build plugin and the shared CI.
Copy the files below into the lib repo, then do the one-time GitHub settings.

The shared workflows live in this repo:

| Workflow | Called from | What it does |
| --- | --- | --- |
| [`lib-ci.yml`](../.github/workflows/lib-ci.yml) | the lib's `ci.yml` (PRs, pushes to `main`) | `./gradlew check`; uploads test and JaCoCo reports when it fails. Docker is available, so Testcontainers tests work |
| [`lib-release.yml`](../.github/workflows/lib-release.yml) | the lib's `release.yml` (tags `v*`) | checks the tag is `v<x.y.z>`, checks the build resolves exactly that version, then `./gradlew check publish -Pversion=<x.y.z> -Pclingrove.publish.github=true` |

Lib repos reference them by the tag `@v1` (see the README, "Reusable workflows for lib repos").

## a. `settings.gradle`

GitHub Packages needs a token even for reads. In CI the workflows write `gpr.user` / `gpr.key`
from the org secrets `GPR_READ_USER` / `GPR_READ_TOKEN` (see part d); on a laptop put `gpr.user` / `gpr.key` (a token with `read:packages`) in
`~/.gradle/gradle.properties`, never in the repo.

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

// Credentials for GitHub Packages: gpr.user/gpr.key on a laptop, GITHUB_ACTOR/GITHUB_TOKEN in CI.
def gprUser = providers.gradleProperty('gpr.user').orElse(providers.environmentVariable('GITHUB_ACTOR'))
def gprKey = providers.gradleProperty('gpr.key').orElse(providers.environmentVariable('GITHUB_TOKEN'))

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        // One block per clingrove lib this lib depends on (delete the block if it depends on none).
        maven {
            url = 'https://maven.pkg.github.com/clingrove/clingrove-platform-core'
            credentials {
                username = gprUser.get()
                password = gprKey.get()
            }
        }
    }
}

rootProject.name = 'clingrove-platform-<name>'
```

`pluginManagement {}` must be the first block in `settings.gradle` and is evaluated before
the rest of the file, so it cannot use `gprUser` / `gprKey` and spells the providers out.

`build.gradle`:

```groovy
plugins {
    id 'com.clingrove.library' version '1.0.0'
}

group = 'com.clingrove'
description = '<one line: what this lib is for>'
// No release version here: releases get it from the tag via -Pversion.
// For local builds, put a SNAPSHOT default in gradle.properties: version=0.1.0-SNAPSHOT
```

Do **not** set `version = '...'` in `build.gradle`. A value set there overrides `-Pversion`,
and `lib-release` then fails with "Tag vX.Y.Z expects version X.Y.Z but the build resolves ...".
A default in `gradle.properties` is fine, because `-Pversion` overrides it.

## b. `.github/workflows/ci.yml`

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
    uses: clingrove/clingrove-build-plugin/.github/workflows/lib-ci.yml@v1
    secrets: inherit   # passes GPR_READ_USER / GPR_READ_TOKEN (part d)
```

## c. `.github/workflows/release.yml`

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
    uses: clingrove/clingrove-build-plugin/.github/workflows/lib-release.yml@v1
    secrets: inherit   # passes GPR_READ_USER / GPR_READ_TOKEN (part d)
```

The caller sets the permissions: a called workflow can never get more than its caller job grants.
To release: merge to `main`, then `git tag v0.1.0 && git push origin v0.1.0`.

## d. One-time GitHub settings (manual, not code)

1. **Let lib repos call the shared workflows** (needed because the repos are private), once:
   `clingrove-build-plugin` → Settings → Actions → General → Access →
   **Accessible from repositories in the 'clingrove' organization**.
2. **Give CI a token that can read packages from other repos.** Maven packages on GitHub
   Packages are *repository-scoped*: they have no "Manage Actions access" setting (that exists
   only for the Container, npm, NuGet and RubyGems registries), and a workflow's `GITHUB_TOKEN`
   can only read packages published from its own repo. So a lib's CI cannot read the build
   plugin or another lib with `GITHUB_TOKEN`. Once for the org:
   - Create a **personal access token (classic)** with only the `read:packages` scope, from an
     account (ideally a bot/machine user) with read access to the clingrove repos.
   - Add two **repository secrets** to each lib repo (repo → Settings → Secrets and variables →
     Actions → New repository secret): `GPR_READ_USER` (that account's login) and
     `GPR_READ_TOKEN` (the token). The org is on GitHub Free, where organization secrets are not
     available to private repos; with a paid plan, one org secret pair can replace them.
     Set them in the web UI or with `gh secret set ... -R clingrove/<repo>` in your own terminal
     (paste the token at the prompt). An empty value shows up in CI as
     `GPR_READ_TOKEN:` with nothing after it, plus the fallback warning.
   - Each lib's `ci.yml` / `release.yml` passes them with `secrets: inherit` (parts b and c).
     `lib-ci` / `lib-release` write them to `gpr.user` / `gpr.key`; publishing still uses the
     lib repo's own `GITHUB_TOKEN`.
3. **Rotate** the token before it expires (or use no expiry for the bot account); a lapsed token
   breaks every lib's CI at once.

Without step 2, `lib-ci` fails to resolve the plugin or the lib with a 403 or
"Could not resolve" error from `maven.pkg.github.com`.
