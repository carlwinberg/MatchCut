# iOS signing & release keys

How MatchCut/Splice signs its iOS builds, and the discipline for protecting the
signing identity. Mirrors the care taken with the Android upload key
([android-signing.md](android-signing.md)) and the SpectraPSE Developer ID identity.

Related Jira: **MCG-218** (Xcode project scaffold), **MCG-219** (this doc — cert +
provisioning profile), epic **MCG-215** (iOS launch).

## Current state (as of MCG-219)

The Distribution certificate and App Store provisioning profile now exist and are
installed on this Mac. Release builds sign successfully — verified with a real
`xcodebuild archive` that produced a validly-signed `.xcarchive`
(`codesign --verify --deep --strict` passes, chain is Apple Distribution → Apple
Worldwide Developer Relations CA → Apple Root CA).

| Property | Value |
|---|---|
| Team | Winberg Consulting Limited (`573834BDH6`) |
| Certificate | `Apple Distribution: Winberg Consulting Limited (573834BDH6)` |
| Bundle ID | `com.swordstream.matchcut` (registered as an explicit App ID) |
| Provisioning profile | `MatchCut App Store` (App Store distribution) |

Basis for the team: same legal entity as the Match Cut Play Store publisher
(MCG-174) and the SpectraPSE Developer ID identity — reusing the existing Apple
Developer Program membership rather than enrolling a second one (MCG-216/217,
already resolved: org account already exists, confirmed Admin/Account Holder).

## Why Release signing is Manual, not Automatic

`iosApp/project.yml` pins **Debug** to `CODE_SIGN_STYLE: Automatic` (fine — it's
never actually exercised by this repo's builds; Simulator runs never need signing)
but pins **Release** to `CODE_SIGN_STYLE: Manual` with an explicit
`CODE_SIGN_IDENTITY` and `PROVISIONING_PROFILE_SPECIFIER: "MatchCut App Store"`.

This isn't the default/recommended xcodegen setup — it's the result of Automatic
signing reliably failing to bootstrap Release/Archive signing here, through every
variant tried:

- Automatic + no Distribution cert at all → `xcodebuild archive
  -allowProvisioningUpdates` asked for a **device-scoped Development profile**
  ("Your team has no devices from which to generate a provisioning profile") —
  wrong profile *type* for an Archive, which should need Distribution.
- Automatic + Distribution cert created, `CODE_SIGN_IDENTITY: "Apple Distribution"`
  forced on Release → `"iosApp is automatically signed for development, but a
  conflicting code signing identity Apple Distribution has been manually
  specified"` — Xcode's automatic resolver had already locked onto "development"
  for the whole target and rejected the override.
- Automatic + cert **and** a matching App Store provisioning profile manually
  created and installed (`~/Library/MobileDevice/Provisioning Profiles/`) → same
  "team has no devices" / Development-profile error as the very first attempt,
  completely unaffected by the profile's existence.

Switching Release to **Manual**, pointing directly at the cert + profile that
already exist, worked immediately and produced a correctly-signed archive. If a
future Xcode/xcodebuild update makes Automatic signing behave correctly here, it's
fine to revisit — but don't re-attempt it without a reason; this was not a quick
dead end, it was thoroughly tried.

If the provisioning profile is ever regenerated (e.g. after the App ID gains a new
capability), its name may change — update `PROVISIONING_PROFILE_SPECIFIER` in
`iosApp/project.yml` to match, then `xcodegen generate`.

## One-time setup (already done on this Mac — for a new machine/teammate)

1. **Xcode → Settings → Accounts → +** → sign in with the Apple ID that has access
   to the Winberg Consulting Limited team (must show as Admin/Account Holder or
   similar to manage certificates).
2. **Create the Distribution certificate**: Xcode → Settings → Accounts → select
   the team → **Manage Certificates…** → **+** → **Apple Distribution**.
3. **Register the App ID and create the profile directly on the Developer Portal**
   (not via Xcode's Archive auto-create — see above for why):
   - [developer.apple.com/account/resources/identifiers/list](https://developer.apple.com/account/resources/identifiers/list)
     → **+** → **App IDs** → **App** → Bundle ID **Explicit**:
     `com.swordstream.matchcut` → Register.
   - **Profiles** → **+** → **App Store** (distribution) → select the App ID and
     the Apple Distribution certificate → name it `MatchCut App Store` →
     **Generate** → **Download**.
4. **Install the profile.** Double-clicking the downloaded `.mobileprovision`
   *should* install it automatically — but confirm it actually landed:
   ```
   ls ~/Library/MobileDevice/Provisioning\ Profiles/
   ```
   If that directory doesn't exist or is empty, double-click didn't register.
   Install it manually instead:
   ```
   mkdir -p ~/Library/MobileDevice/Provisioning\ Profiles/
   UUID=$(security cms -D -i ~/Downloads/MatchCut_App_Store.mobileprovision | plutil -extract UUID raw -)
   cp ~/Downloads/MatchCut_App_Store.mobileprovision \
     ~/Library/MobileDevice/Provisioning\ Profiles/"$UUID".mobileprovision
   ```
5. Verify locally:
   ```
   security find-identity -v -p codesigning   # "Apple Distribution: Winberg Consulting Limited"
   ls ~/Library/MobileDevice/Provisioning\ Profiles/
   ```
6. **Archive** (Product → Archive, destination **Any iOS Device (arm64)** — no
   physical hardware needed) should now succeed, since `project.yml` already
   points Release at this exact cert + profile via Manual signing.

## CI: App Store Connect API key

Interactive sign-in doesn't help CI. For unattended builds/uploads (fastlane, Xcode
Cloud, or a future GitHub Actions job), create a **Team Key**:

1. [appstoreconnect.apple.com](https://appstoreconnect.apple.com) → **Users and
   Access → Integrations → App Store Connect API** → **Team Keys** → **Generate API
   Key**. Role: **App Manager** is enough for uploads; avoid Admin unless something
   later needs it.
2. Download the `.p8` **once** — Apple does not let you re-download it.
3. Record the key in your local secrets store at mint time (never in this repo):
   - `ASC_KEY_ID`
   - `ASC_ISSUER_ID`
   - `ASC_PRIVATE_KEY` (the `.p8` contents)

## Backup discipline

Treat the Distribution certificate's private key with the same care as the Android
upload key — losing it (with no backup) means generating a new one, which
invalidates the existing provisioning profile (a new profile has to be created
against the new certificate).

- [ ] Export the certificate + private key as a `.p12` from Keychain Access
      (right-click **Apple Distribution: Winberg Consulting Limited** → Export →
      set a strong export password).
- [ ] Back up the `.p12` in **≥2 safe locations**, same pattern as
      `android-signing.md`'s encrypted-bundle backup.
- [ ] Also back up the `MatchCut App Store` `.mobileprovision` file — cheap to
      regenerate from the portal, but saves a round-trip.
- [ ] Store the export password and the ASC API key (`.p8` + Key ID + Issuer ID) in
      the password manager.
- [ ] Record the certificate's SHA-256 here once exported, so a restored copy can
      be integrity-checked.

## If the certificate is lost or revoked

Unlike Android's two-key model, Apple has no equivalent "upload key" split — the
Distribution certificate *is* the app's signing identity. If it's lost or revoked:
revoke it in the Developer Portal, generate a new one (Manage Certificates → + →
Apple Distribution), create a new App Store provisioning profile against it, and
update `PROVISIONING_PROFILE_SPECIFIER` in `iosApp/project.yml` if the new
profile's name differs. Existing installs on users' devices are unaffected (App
Store re-signs with Apple's own certificate for distribution); only your ability to
build new uploadable/TestFlight builds until the new cert + profile exist is what
breaks.
