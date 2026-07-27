# iOS signing & release keys

How MatchCut/Splice will sign its iOS builds, and the discipline for protecting the
signing identity. Mirrors the care taken with the Android upload key
([android-signing.md](android-signing.md)) and the SpectraPSE Developer ID identity.

Related Jira: **MCG-218** (Xcode project scaffold), **MCG-219** (this doc — cert +
provisioning profile), epic **MCG-215** (iOS launch).

## Current state (as of MCG-219)

**No Apple Distribution certificate or provisioning profile exists yet.** The only
signing identity in this Mac's keychain is the macOS **Developer ID Application**
identity used for SpectraPSE (Team `573834BDH6`) — that's a different certificate
type, for notarized macOS distribution outside the App Store. iOS App Store
distribution needs its own **Apple Distribution** certificate, which does not exist.

No Apple ID is signed into Xcode on this machine either (`IDEProvisioningTeams` is
unset). Minting the certificate requires an interactive, 2FA-gated sign-in that can't
be scripted — the steps below are a one-time manual task.

## Team

| Property | Value |
|---|---|
| Team | Winberg Consulting Limited |
| Team ID | `573834BDH6` |
| Basis | Same legal entity as the Match Cut Play Store publisher (MCG-174) and the SpectraPSE Developer ID identity — reusing the existing Apple Developer Program membership rather than enrolling a second one (MCG-216/217, already resolved: org account already exists). |

`iosApp/project.yml` is pinned to `CODE_SIGN_STYLE: Automatic` and
`DEVELOPMENT_TEAM: 573834BDH6` so `xcodegen generate` won't wipe the team selection —
but automatic signing still needs a signed-in account to actually mint anything.

## One-time setup (do this once, interactively)

1. **Xcode → Settings → Accounts → +** → sign in with the Apple ID that has access to
   the Winberg Consulting Limited team.
2. Open `iosApp/iosApp.xcodeproj`, select the **iosApp** target →
   **Signing & Capabilities**. Confirm "Automatically manage signing" is checked and
   the team resolves to **Winberg Consulting Limited**.
3. **Create the Distribution certificate explicitly, before archiving.** With no
   Apple Distribution certificate ever having existed for this team, letting
   Archive try to bootstrap one from a cold start doesn't work reliably — Xcode's
   automatic-signing resolver locks onto "development" purpose and refuses to
   reconcile it with a Distribution request (confirmed: `xcodebuild archive
   -allowProvisioningUpdates` first asked for a device-scoped Development profile,
   then hit "iosApp is automatically signed for development, but a conflicting
   code signing identity Apple Distribution has been manually specified" once
   Distribution was forced — no amount of build-setting tweaking fixed it).
   Do this instead:
   - Xcode → Settings → Accounts → select the **Winberg Consulting Limited** team
     → **Manage Certificates…** → **+** → **Apple Distribution**.
   - Confirm it landed: `security find-identity -v -p codesigning` should now
     show an `Apple Distribution: Winberg Consulting Limited` entry alongside the
     existing Developer ID one.
4. No physical iPhone needed. In the scheme's destination dropdown, choose
   **Any iOS Device (arm64)** (a generic destination, not a Simulator), then
   **Product → Archive**. With the certificate now in place, this should mint the
   App Store provisioning profile and succeed. (A Simulator destination does *not*
   trigger any of this — Simulator builds never need a signing identity, which is
   why MCG-218's build verification never needed this step.)
5. Verify locally:
   ```
   security find-identity -v -p codesigning   # should now show an "Apple Distribution: …" entry
   ls ~/Library/MobileDevice/Provisioning\ Profiles/
   ```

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

## Backup discipline (once the certificate exists)

Treat the Distribution certificate's private key with the same care as the Android
upload key — losing it (with no backup) means Xcode has to mint a new one, which
invalidates existing provisioning profiles built against the old one.

- [ ] Export the certificate + private key as a `.p12` from Keychain Access
      (right-click the "Apple Distribution: Winberg Consulting Limited" identity →
      Export → set a strong export password).
- [ ] Back up the `.p12` in **≥2 safe locations**, same pattern as
      `android-signing.md`'s encrypted-bundle backup.
- [ ] Store the export password and the ASC API key (`.p8` + Key ID + Issuer ID) in
      the password manager.
- [ ] Record the certificate's SHA-256 (`security find-identity -v -p codesigning`)
      here once it exists, so a restored copy can be integrity-checked.

## If the certificate is lost or revoked

Unlike Android's two-key model, Apple has no equivalent "upload key" split — the
Distribution certificate *is* the app's signing identity. If it's lost or revoked:
revoke it in the Developer Portal, generate a new one (repeat the one-time setup
above), and re-generate the App Store provisioning profile. Existing installs on
users' devices are unaffected (App Store re-signs with Apple's own certificate for
distribution); only your ability to build new uploadable/TestFlight builds until the
new cert + profile exist is what breaks.
