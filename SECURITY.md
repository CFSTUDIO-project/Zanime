# Security

## Reporting a problem

Please do not post details of a vulnerability in a public issue.

- Use **Security, Report a vulnerability** on the repository page if it is offered there.
- If it is not, open an issue that says only that you have a security report, and a way to be
  reached will be arranged. Leave out the details until then.

Reports about content (a title that should not be shown, a copyright concern) are not security
reports. See `docs/CONTENT_PROVIDER_POLICY.md`.

## What the app does to protect people

- **Nothing private is shipped.** The app holds no service key, no client secret and no
  password. The only values in a build are public ones. Keystores and credentials are never
  committed; `*.p12`, `*.jks` and `*.keystore` are git-ignored.
- **Zanime's browser window** opens https pages only, stays on the same site (anything else
  needs a tap and opens outside the app), rejects certificate errors, denies camera, microphone
  and location, keeps file access off, and can clear its site data from Settings.
- **Updates** are fetched from this repository's own releases. The download address is rebuilt
  from a validated version name, the file's SHA-256 must match, and Android installs it only if
  it is signed with the same certificate as the installed app.
- **Spotify audio** is never downloaded, extracted, cached or re-hosted.
- **No advertising SDK**, no sale of user information, and no collection of device identifiers,
  contacts or other invasive fingerprints.
- A failed or missing network answer never erases what a person saved on their phone.

## What is not covered yet

Accounts, roles and the report system are not connected to a backend in this build, so there is
nothing server-side to attack yet. When they are, the rules are: row-level security on every
table, roles assigned only on the server, the reporter's identity never shown to the reported
user, and no automatic bans from report counts. See `docs/IMPLEMENTATION_STATUS.md`.
