# Match Cut — app

[![build](https://github.com/swordstream/MatchCut/actions/workflows/build.yml/badge.svg)](https://github.com/swordstream/MatchCut/actions/workflows/build.yml)
[![server](https://github.com/swordstream/MatchCut/actions/workflows/server.yml/badge.svg)](https://github.com/swordstream/MatchCut/actions/workflows/server.yml)

Kotlin Multiplatform + Compose Multiplatform app for [Match Cut](https://matchcutgame.app),
the artisan weekly film quiz. Android-first; iOS is stubbed from day one but does **not**
ship in v1.

> Source of truth: the [Match Cut — Design](https://winberg.atlassian.net/wiki/spaces/SD/pages/33128450/Match+Cut+Design)
> Confluence page. Where this repo and that page conflict, the page wins.

## Module layout

```
settings.gradle.kts          root project; includes :shared and :androidApp
gradle/libs.versions.toml     version catalog — Kotlin / Compose MP / AGP pinned here
shared/                       the shared module (namespace com.swordstream.matchcut.shared)
  src/commonMain/             platform-agnostic Compose UI + (later) engine, models, data
  src/androidMain/            Android-specific actuals (added as needed)
  src/iosMain/                iOS UIViewController entrypoint + iOS actuals (Darwin, native driver)
androidApp/                   Android application (applicationId com.swordstream.matchcut)
  src/main/                   MainActivity hosting the shared App()
server/                       Ktor backend service (JVM) — health endpoint skeleton (MCG-24)
docs/adr/                     architecture decision records
```

The backend lives **in this repo** (monorepo) as `:server`, so client and server can share
kotlinx.serialization wire models at compile time — see
[ADR 0001](docs/adr/0001-backend-repo-location.md). Full service + EU infra is MCG-9.

The `shared` module's `commonMain` is the single home for UI and logic; platform
entrypoints stay thin:
- **Android** `Activity` hosting `App()` — MCG-20.
- **iOS** `UIViewController` hosting `App()` — MCG-21 (stubbed, not shipped v1).

Later epics slot into `shared`: local data & quiz engine (MCG-5), pack sync (MCG-4),
play & reveal UI (MCG-6).

## Stack (decided — do not re-litigate)

Kotlin Multiplatform, Compose Multiplatform, SQLDelight, Ktor (client + service), Koin,
kotlinx.serialization. Wired at skeleton level (MCG-22) under `shared/src/.../data` and
`.../di`: a Koin module, a `@Serializable` model + JSON, a no-op Ktor client (OkHttp on
Android), and a SQLDelight DB (`MatchCut.sq` → `MatchCutDb`, Android driver). Platform
actuals for iOS land with MCG-21.

## Build

Requires JDK 17 and the Android SDK (`local.properties` → `sdk.dir`).

```sh
./gradlew :shared:assembleDebug      # compile the shared module (common + android)
./gradlew :androidApp:assembleDebug  # build the Android debug APK
```

## Status (build-out against MCG-1)

| Story  | Scope                                              | State |
| ------ | -------------------------------------------------- | ----- |
| MCG-19 | KMP + Compose MP skeleton, shared commonMain UI    | done  |
| MCG-20 | Android app target (Activity entrypoint)           | done  |
| MCG-21 | iOS target + iosMain stubbed (verified in CI)      | done  |
| MCG-22 | Decided-stack wiring (Koin/SQLDelight/Ktor/serial) | done  |
| MCG-23 | App CI (Android build; iosMain compile in MCG-21)  | done  |
| MCG-24 | Backend service skeleton + repo decision (monorepo)| done  |
| MCG-25 | Backend CI (path-filtered server.yml)              | done  |

## Licence

Copyright © 2026 Carl Winberg. The code is under the [MIT licence](LICENSE), except:

- **Quiz questions**, including the test pack in `server/src/test/resources/packs/`:
  [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/), as in
  [matchcut-content](https://github.com/carlwinberg/matchcut-content).
- **Fonts** (Fraunces, Inter, Newsreader): SIL Open Font License 1.1, texts in
  `shared/src/commonMain/composeResources/files/licenses/`.
- **Gradle wrapper** (`gradlew`, `gradlew.bat`, `gradle/wrapper/`): Apache 2.0.
