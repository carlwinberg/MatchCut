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

## CI: App Store Connect API key (done — 2026-07-27)

Interactive sign-in doesn't help CI. For unattended builds/uploads (fastlane, Xcode
Cloud, or a future GitHub Actions job), created a **Team Key**:

| Property | Value |
|---|---|
| Name | `MatchCut CI` |
| Key ID | `CHP7V4HA93` |
| Role | App Manager (enough for uploads; avoided Admin) |
| Issuer ID | shared per-team, in the central secrets store |
| `.p8` | `~/.config/matchcut/AuthKey_CHP7V4HA93.p8` (mode 600), SHA-256 recorded in the central secrets store alongside it |

Recorded at mint time in the central secrets `.env` (never in this repo):
`ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_PRIVATE_KEY_B64` (the `.p8` contents,
base64-encoded since the file is PEM/multi-line — decode with
`echo "$ASC_PRIVATE_KEY_B64" | base64 -d > AuthKey_<ASC_KEY_ID>.p8`). Round-trip
verified: the decoded copy is byte-identical to the file on disk.

Apple allows exactly one download of a Team Key's `.p8` — if this one is ever
lost, revoke it in App Store Connect and generate a new one; there's no recovery
path for a lost key, only replacement.

## Backup discipline

Treat the Distribution certificate's private key with the same care as the Android
upload key — losing it (with no backup) means generating a new one, which
invalidates the existing provisioning profile (a new profile has to be created
against the new certificate).

| Property | Value |
|---|---|
| Certificate | `matchcut-apple-distribution.p12` — `~/.config/matchcut/` (own export password; **not** the keychain's own passphrase) |
| Certificate SHA-256 | `B3:3F:5B:54:15:5A:4C:3A:6A:48:28:86:45:49:DD:B4:F1:02:8E:D6:C0:D3:B0:A1:DA:0C:7C:F4:08:64:1B:C0` |
| Provisioning profile | `MatchCut_App_Store.mobileprovision` — `~/.config/matchcut/` (also installed at `~/Library/MobileDevice/Provisioning Profiles/`) |
| Encrypted backup bundle | `matchcut-ios-signing-backup-20260727.tar.gz.enc` — `~/.config/matchcut/` (contains both of the above; own passphrase, separate from the `.p12`'s own export password) |
| Bundle SHA-256 | `510ff126a9a3e6ca992607a68f5dbed86de042bbefb394f6bb988de660536db6` |

The `.p12` was built by exporting *all* keychain identities (macOS `security
export` has no per-identity filter), then isolating just the Apple Distribution
cert+key pair — matched by RSA modulus, not assumed ordering — into a fresh
single-identity `.p12`. The intermediate multi-identity export (which briefly
contained the unrelated SpectraPSE Developer ID key and a personal Apple
Development key) was securely deleted.

Progress:

- [x] Exported the certificate + private key as a single-identity `.p12`.
- [x] Built an encrypted backup bundle (`.p12` + provisioning profile together) —
      this is safe location #1 (this Mac, `~/.config/matchcut/`, same directory as
      the Android upload key).
- [x] Copied the encrypted bundle to safe location #2, independent of this Mac.
- [x] Stored the `.p12`'s own export password and the backup bundle's decryption
      passphrase in the password manager; the plaintext password files they were
      generated into have been securely deleted.
- [ ] Store the ASC API key (`.p8` + Key ID + Issuer ID) in the password manager
      once it's minted (see the CI section above) — separate, not-yet-done item.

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
