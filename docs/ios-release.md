# Match Cut — iOS release build (App Store)

How the iOS app is built and exported as a signed, uploadable `.ipa`. This is the
**app** pipeline — signing setup lives in [`ios-signing.md`](ios-signing.md);
the score backend ships separately, see [`deployment.md`](deployment.md).

## Pipeline choice: plain `xcodebuild`, not fastlane or Xcode Cloud

MCG-221 framed this as a choice between Xcode Cloud and fastlane. Went with
neither: producing a signed `.ipa` is exactly two `xcodebuild` invocations
(archive, then export), already proven out during MCG-219's signing work. Xcode
Cloud means standing up a whole separate Apple-hosted CI service and connecting
it to a repo; fastlane means a Ruby/gem dependency wrapping the same two
commands. Both are real options if this ever needs automated App Store Connect
uploads or CI integration (the existing `.github/workflows/build.yml` `ios` job
already runs on macOS, and per its own comment is a **10×-billed runner** — worth
being deliberate about adding more to it) — revisit then, not speculatively now.

## Version

Single source of truth in `iosApp/project.yml` (`settings.base`), mirroring the
Android side's `versionCode`/`versionName` (`androidApp/build.gradle.kts`):

```yaml
MARKETING_VERSION: "1.0"       # CFBundleShortVersionString
CURRENT_PROJECT_VERSION: "1"   # CFBundleVersion
```

`iosApp/Info.plist`'s `CFBundleShortVersionString`/`CFBundleVersion` reference
`$(MARKETING_VERSION)`/`$(CURRENT_PROJECT_VERSION)` rather than hardcoding
values, so a version bump is a one-place edit + `xcodegen generate`.

## Building the release archive + exporting the `.ipa`

```bash
cd iosApp
xcodebuild -project iosApp.xcodeproj -scheme iosApp -configuration Release \
  -destination 'generic/platform=iOS' \
  -archivePath build/MatchCut.xcarchive \
  -derivedDataPath build/DerivedData \
  archive

xcodebuild -exportArchive \
  -archivePath build/MatchCut.xcarchive \
  -exportPath build/export \
  -exportOptionsPlist ExportOptions.plist
#   -> build/export/MatchCut.ipa
```

No physical device needed — `generic/platform=iOS` is Xcode's generic device
destination, same as MCG-218/219.

`ExportOptions.plist` pins `method: app-store-connect`, manual signing, and the
exact certificate + provisioning profile from `ios-signing.md` (`Apple
Distribution`, `MatchCut App Store`) — it doesn't rely on Xcode re-resolving
anything at export time.

### Verify the exported `.ipa`

```bash
UNZIP_DIR=$(mktemp -d)
unzip -q build/export/MatchCut.ipa -d "$UNZIP_DIR"
codesign --verify --deep --strict --verbose=2 "$UNZIP_DIR/Payload/MatchCut.app"
codesign -dv --verbose=4 "$UNZIP_DIR/Payload/MatchCut.app"   # inspect the signing chain
```

## First build verified (MCG-221, 2026-07-27)

The release pipeline was exercised end to end on `MARKETING_VERSION 1.0` /
`CURRENT_PROJECT_VERSION 1`:

- Archive + export both succeeded; produced `MatchCut.ipa` (~18.7 MB).
- `codesign --verify --deep --strict` on the extracted `.app`: **valid on disk**,
  **satisfies its Designated Requirement**.
- Signing chain: `Apple Distribution: Winberg Consulting Limited (573834BDH6)` →
  `Apple Worldwide Developer Relations Certification Authority` → `Apple Root CA`.
- `DistributionSummary.plist` confirms: certificate SHA-1
  `C7FE4B1432F4CCFB8AA4247CF6B66963B1ECE227` (expires 27/07/2027), provisioning
  profile `MatchCut App Store` (UUID `2cc2037d-49fe-48b2-8581-c46d9556cb65`,
  expires 27/07/2027), bundle ID `com.swordstream.matchcut`, team `573834BDH6`.

Uploading to App Store Connect (needing the ASC API key) is covered separately
below, under MCG-222.

## App icon: real asset needed for upload, not just Simulator (MCG-222 finding)

`iosApp/iosApp/Assets.xcassets/AppIcon.appiconset` (from MCG-218) declared a
`1024x1024` universal slot but no actual image — harmless for Simulator builds
(MCG-218/220), but App Store Connect's upload validation rejects it outright:
`Missing Info.plist value ... CFBundleIconName` + `Missing required icon file
... 120x120`.

Placeholder fix: flattened (alpha removed — the App Store slot must be fully
opaque) and upscaled the existing `docs/store/playstore-icon-512.png` (Play
listing icon, MCG-174) to `1024x1024`, saved as
`AppIcon.appiconset/icon-1024.png`, referenced by filename in `Contents.json`.
Xcode's asset catalog compiler auto-generates every other required size
(60x60@2x, 76x76@2x~ipad, etc.) and injects `CFBundleIconName` into the built
Info.plist from that single source — confirmed in the archived `.app`.

This is a **placeholder**, reusing an existing brand asset rather than
designing anything new. MCG-223 (App Store Connect listing prep) owns the real
icon polish — revisit there rather than treating this as final.

## TestFlight upload (MCG-222)

Upload with `altool` (bundled with Xcode), authenticating via the ASC API key
from `ios-signing.md`:

```bash
xcrun altool --upload-package build/export/MatchCut.ipa \
  --type ios \
  --apple-id 6795196027 \
  --bundle-id com.swordstream.matchcut \
  --bundle-short-version-string 1.0 \
  --bundle-version 1 \
  --api-key CHP7V4HA93 --api-issuer 491a48ed-36df-4b2f-9a79-e77760c2a0a7
```

`altool` looks for `AuthKey_<key-id>.p8` in `~/.appstoreconnect/private_keys/`
(Apple's standard search path) — kept a copy there alongside the canonical one
in `~/.config/matchcut/`.

### App Store Connect app record (created 2026-07-27)

No app record existed yet — separate from the Developer Portal App ID
(bundle ID reservation) from MCG-219. Created via **Apps → Add Apps**:

| Property | Value |
|---|---|
| App ID | `6795196027` |
| Name | Match Cut |
| Company Name | Winberg Consulting Limited |
| Primary Language | English (U.K.) |
| Bundle ID | `com.swordstream.matchcut` |
| SKU | `matchcut-ios` |

### Internal testing

Created an **Internal Testers** TestFlight group with "Enable automatic
distribution" on (new Xcode-uploaded builds reach the group without a manual
"Add Build" step), and added Carl Winberg (Account Holder — the only eligible
App Store Connect user on this team) as the tester. Internal testers need no
Beta App Review, unlike external TestFlight testers.

### First upload verified (MCG-222, 2026-07-27)

`altool --upload-package` on `1.0 (1)`: **UPLOAD SUCCEEDED with no errors**
(Delivery UUID `bb7d4ff0-2de3-4378-8cc0-d0afbfa698e5`). Build showed
"Processing" in App Store Connect immediately after — Apple's processing
typically takes 15–60 minutes before a build is installable via TestFlight;
the tester gets notified automatically once it's ready.
