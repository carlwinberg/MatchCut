# Android signing & release keys

How MatchCut/Splice signs its Android releases, and the discipline for protecting
the signing key. Mirrors the care taken with the SpectraPSE Developer ID identity.

Related Jira: **MCG-69** (signing scaffolding), **MCG-171** (key backup + Play App
Signing), epic **MCG-168** (Android launch — Google Play release).

## The two-key model (Play App Signing)

Google Play App Signing splits signing into two keys:

- **App signing key** — held by Google. Signs the APKs delivered to users. We never
  see it; Google generates and guards it.
- **Upload key** — held by us (this repo's setup). Signs the AAB/APK we upload to the
  Play Console. Google verifies the upload against this key, then re-signs with the
  app signing key.

The win: **a lost or compromised upload key is recoverable** — you ask Google to reset
it and register a new one. Losing the *app signing key* would be fatal, but that one
lives with Google. This is why we enrol in Play App Signing rather than self-managing
the app signing key.

## Our upload key

| Property | Value |
|---|---|
| Alias | `matchcut-upload` |
| Subject | `CN=Match Cut, O=swordstream, C=IE` |
| Algorithm | RSA 2048 / SHA256withRSA |
| Valid until | 2053-10-28 (well past Google's 2033 minimum) |
| Keystore | `~/.config/matchcut/matchcut-upload.jks` (PKCS12) |
| SHA-256 | `48:3D:56:E6:9C:50:88:61:5B:E8:24:AC:2A:01:DC:E6:20:78:AB:55:9A:FA:01:E9:4A:6F:08:C3:54:91:23:1B` |
| SHA-1 | `1A:D3:4E:21:27:EF:3D:DA:1C:D8:6E:DE:29:21:E2:F8:0B:95:62:2B` |
| Public cert | `~/.config/matchcut/upload_certificate.pem` |

Passwords are **not** recorded here. They live in the password manager and in
`androidApp/keystore.properties` (gitignored).

## Build wiring

`androidApp/build.gradle.kts` reads `androidApp/keystore.properties` (gitignored) for
the store path, alias, and passwords. If that file is absent (e.g. CI without the
secret), the release build still succeeds but is left **unsigned** — so a machine
without the key never blocks a build, it just can't produce an uploadable artifact.

`keystore.properties` keys:

```
storeFile=/Users/carlwinberg/.config/matchcut/matchcut-upload.jks
storePassword=…        # in password manager
keyAlias=matchcut-upload
keyPassword=…          # in password manager
```

## Secrets that must never enter git

`.gitignore` already blocks these — keep it that way:

- `keystore.properties`
- `*.jks`, `*.keystore`

## Backup discipline (≥2 safe locations)

The upload key is a long-lived secret. Keep restorable copies in **at least two**
independent places, plus the passwords in the password manager.

An encrypted, restorable bundle is produced with:

```
tar -C ~/.config/matchcut -czf - matchcut-upload.jks upload_certificate.pem \
  | openssl enc -aes-256-cbc -pbkdf2 -salt -out matchcut-keystore-backup-<date>.tar.gz.enc
# (include androidApp/keystore.properties too for a full restore)
```

Restore:

```
openssl enc -d -aes-256-cbc -pbkdf2 -in matchcut-keystore-backup-<date>.tar.gz.enc -out restore.tar.gz
tar xzf restore.tar.gz
```

Backup checklist:

- [ ] Password manager: store `storePassword` / `keyPassword`, the alias, and the
      backup bundle's **decryption passphrase**.
- [ ] Safe location #1 (e.g. password manager file attachment or personal cloud vault):
      the encrypted bundle.
- [ ] Safe location #2 (independent of #1 — e.g. offline/external drive): the encrypted
      bundle.
- [ ] Record the bundle's SHA-256 so a restored copy can be integrity-checked.

## Play App Signing enrolment (at Play app creation)

Done once, when the Play Console app entry is created (tracks with MCG-174 listing and
the org developer account):

1. In Play Console → the app → **Setup → App integrity → App signing**.
2. Choose **let Google generate and manage the app signing key** (default for new apps).
3. Register the **upload key** by uploading `upload_certificate.pem`, OR let the first
   uploaded AAB establish it. Confirm the registered upload-key SHA-256 matches the
   value in the table above.
4. After enrolment, confirm the **app signing key** certificate shown in the console is
   Google-managed (not our upload cert) — that's how you know the split is in effect.

## If the upload key is lost or compromised

Because Play App Signing is enabled: request an **upload key reset** in the Play Console,
generate a new upload key (same `keytool` process), register its certificate, and start
signing uploads with it. The app signing key — and therefore the app's identity to
users — is unaffected.
