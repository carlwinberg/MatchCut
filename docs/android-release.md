# Match Cut — Android app release (Google Play)

How the Android app is signed and how to produce the artifacts uploaded to Play.
This is the **app** pipeline; the score backend ships separately — see
[`deployment.md`](deployment.md).

## Signing model — Play App Signing (MCG-171)

We use **Play App Signing**: Google holds the *app signing* key, we hold the
*upload* key. A lost upload key is then recoverable (reset via Play support)
instead of permanently bricking the listing.

- **Upload keystore:** `~/.config/matchcut/matchcut-upload.jks`
  (alias `matchcut-upload`, `CN=Match Cut, O=swordstream, C=IE`, RSA-2048
  SHA256withRSA, valid until 2053). Same `~/.config/matchcut/` convention as the
  runtime DB key.
- **Secrets:** `androidApp/keystore.properties` (`storeFile` / `storePassword` /
  `keyAlias` / `keyPassword`) — **gitignored**, lives outside VCS. The keystore
  and this file are never committed (`.gitignore`: `keystore.properties`, `*.jks`,
  `*.keystore`).
- **Upload-cert SHA-256:**
  `48:3D:56:E6:9C:50:88:61:5B:E8:24:AC:2A:01:DC:E6:20:78:AB:55:9A:FA:01:E9:4A:6F:08:C3:54:91:23:1B`

The keystore was generated (Phase A) with:

```bash
keytool -genkeypair -v -keystore ~/.config/matchcut/matchcut-upload.jks \
  -alias matchcut-upload -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Match Cut, O=swordstream, C=IE"
```

### Owner action items (cannot be automated — do these once)

- [ ] **Back up `matchcut-upload.jks` in ≥2 safe locations** (e.g. password-manager
      attachment + an encrypted offline copy). Record the **store password**, **key
      alias** (`matchcut-upload`) and **key password** in the password manager.
      Mirror the SpectraPSE Developer ID discipline.
- [ ] **Enrol in Play App Signing** when creating the Play app entry (the default
      for new apps). The first AAB uploaded with this upload key registers it.

## Release build (MCG-172)

Config lives in `androidApp/build.gradle.kts`: the `release` build type has
`isMinifyEnabled` + `isShrinkResources` + ProGuard/R8 (`proguard-rules.pro`),
**no `debuggable` flag**, and signs with the upload key when `keystore.properties`
is present (otherwise it builds unsigned, e.g. on CI). `versionCode` / `versionName`
live in `defaultConfig` (currently `1` / `1.0.0`).

```bash
# AAB for Play upload:
./gradlew :androidApp:bundleRelease
#   -> androidApp/build/outputs/bundle/release/androidApp-release.aab

# Signed APK for direct/self-distribution (MCG-175):
./gradlew :androidApp:assembleRelease
#   -> androidApp/build/outputs/apk/release/androidApp-release.apk

# Verify the APK signature:
$ANDROID_HOME/build-tools/<ver>/apksigner verify --print-certs \
  androidApp/build/outputs/apk/release/androidApp-release.apk
```

> R8 note: `proguard-rules.pro` keeps the kotlinx.serialization serializers and
> the protocol/wire models explicitly — an R8-mangled serializer breaks
> submit/leaderboard while offline play still works, so it slips a naive smoke
> test. Smoke-test the **release** build's networked paths after any dependency or
> rule change.

> Signature-scheme note: the release APK verifies under **APK Signature Scheme v2
> only** (apksigner reports v1/v3 = false). That's expected and fine — v2 covers
> every device at our `minSdk 24`; v1 (JAR) signing is only needed below API 24.
> With Play App Signing, Google re-signs the delivered APKs regardless.

## First build verified (MCG-172, 2026-06-26)

The release pipeline was exercised end to end on `versionCode 1` / `versionName
1.0.0`:

- `bundleRelease` + `assembleRelease` succeeded with R8 minify + resource shrink,
  no `debuggable` flag.
- AAB (`androidApp-release.aab`, ~3.7 MB) — `jarsigner -verify` → `jar verified`,
  signer `CN=Match Cut, O=swordstream, C=IE`.
- APK (`androidApp-release.apk`, ~1.9 MB) — `apksigner verify` → v2 scheme, signer
  SHA-256 `483d56e6…91231b`, matching the MCG-171 upload key.

So the AAB is ready to upload to a Play track once the Play app entry exists.

## Developer verification (MCG-175)

Google is extending **developer verification** beyond Play to cover sideloaded apps on
certified Android devices. Status for Match Cut:

- **Org developer is verified** and **package `com.swordstream.matchcut` is registered**
  in the Play Console — both distribution paths are covered ahead of enforcement.
- Play auto-registers apps from already-verified Play Console developers (the Play path
  needs nothing extra). The same package registration is what the rule keys on for the
  **direct-APK / sideload** path, so a sideloaded build from this identity installs on
  certified devices too.
- Enforcement timeline: **September 2026** in Brazil, Indonesia, Singapore, Thailand;
  **2027+** global (Ireland/EU is not in the first wave). We're verified + registered
  regardless of region.
- Escape hatches (not needed here): an "advanced flow" lets power users install
  unverified apps after a one-time risk acknowledgement; ADB installs are unaffected.

See Google's [developer-verification](https://developer.android.com/developer-verification)
page for the authoritative, evolving details.

## Per-release checklist

1. Bump `versionCode` (+1) and `versionName` in `androidApp/build.gradle.kts`.
2. `./gradlew :androidApp:bundleRelease :androidApp:assembleRelease`.
3. Verify the APK signature (above).
4. Upload the **AAB** to a Play track (internal testing first). The **APK** is the
   direct-distribution artifact.
