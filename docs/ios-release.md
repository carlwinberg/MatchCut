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

Not yet done: an actual upload to App Store Connect. That needs the ASC API key
(`ios-signing.md`'s CI section) or an interactive Transporter/Xcode Organizer
upload — separate from producing the artifact itself, which is what this ticket
covers.
