# Updates and signing

How a new Zanime reaches a phone that already has the app, and why Android accepts it.

## The flow

1. Every push that changes the app builds it on GitHub (`.github/workflows/android.yml`) and,
   on `main`, publishes a release named `v0.1.<run number>` with two files:
   - `zanime.apk`, the signed app;
   - `version.json`, which says which build this is, its SHA-256, its size, the certificate it
     is signed with, and the release notes.
2. The app asks `https://github.com/CFSTUDIO-project/Zanime/releases/latest/download/version.json`
   when it opens (at most once every 15 minutes). If the number is higher than the installed
   build, it shows **Zanime versi baru sudah siap** with the release notes and a **Nanti** button.
3. Tapping **Perbarui sekarang** downloads the APK with a progress bar and checks its SHA-256
   against `version.json`. Then **Pasang** hands it to Android's installer, which asks the person
   to confirm. The first time, Android also asks to allow installs from Zanime.
4. The first time an updated build opens, a **Yang baru** note lists what changed. It is shown
   once for each wording (and on a first install), so a build that only fixes something behind
   the scenes does not interrupt anyone. It is the same text as the release notes
   (`android/app/src/main/assets/whats-new.txt`).

`https://github.com/CFSTUDIO-project/Zanime/releases/latest/download/zanime.apk` always points at
the newest build, for sharing or a first install.

## What protects the update

- The app builds the APK address itself from the validated version name. A damaged or tampered
  `version.json` cannot point it at another host.
- The download is deleted if its SHA-256 differs from `version.json`.
- Android refuses to install over Zanime unless the new APK carries the **same signing
  certificate**. That is what stops a look-alike from replacing the app. If the release was
  signed with a different certificate, the app says so and opens the release page instead of
  failing silently.
- "Later" is remembered per version, so the next build is offered again.

## The signing key

Updates only work if every build is signed with the same key. Nobody can put a secret into this
repository from a phone, so the build makes its own:

- On its first run the workflow creates a PKCS12 key (RSA 4096) and keeps it in the GitHub
  **Actions cache** under `zanime-signing-v1`. Later builds restore it. Pull-request builds never
  receive it; they build with a throw-away debug key and publish nothing.
- The key and its password are never printed, never committed, and `*.p12` / `*.keystore` are
  git-ignored.
- `keep-signing-key.yml` runs twice a week so the cache is not evicted after seven days unused.
- **Trade-off, stated plainly:** the key lives in the repository's Actions cache, not in a vault
  the owner controls. Anyone who can run workflows with write access on this repository could
  sign a build with it. For a personal project that is acceptable; it is not what a company
  would do.

### Making the key durable (optional, recommended once)

The owner can store their own key as repository secrets. If these exist, the build uses them
instead of the cache:

| Secret | Contents |
| --- | --- |
| `ZANIME_KEYSTORE_BASE64` | The PKCS12 keystore file, base64-encoded |
| `ZANIME_KEYSTORE_PASSWORD` | Its password |
| `ZANIME_KEY_ALIAS` | The key alias (defaults to `zanime`) |
| `ZANIME_KEY_PASSWORD` | The key password (defaults to the keystore password) |

Set them under **Settings, Secrets and variables, Actions** on GitHub. Keep an offline copy of
the keystore. Never paste it or its password into a chat.

### If the key is lost

If the cache is lost and no secret exists, the next build makes a new key. Android then refuses
to update the old install over the new one. The app detects the different certificate, tells the
person, and they uninstall and install once. Their saved items that live only on the phone go
with the uninstall.

## What has been checked

- The version file's reading, the address rebuilding and the hash/signature rules have unit tests.
- The workflow verifies, on every build, that the APK's certificate equals the key's
  certificate, and prints the public certificate details.
- Installing over an older build cannot be tested from a server; it is confirmed on a phone.
