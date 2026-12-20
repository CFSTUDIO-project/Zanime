# Implementation status

Written to be read as it is: what exists, how far it has been checked, and what is not built.
"Built" means the GitHub workflow compiled it and its unit tests passed. "Confirmed on a phone"
means a person installed the APK and used it. Nothing is called finished on the strength of
"it compiles".

## In the first test build the owner installed

The owner used this build on a phone. Their feedback was that titles opened on a website outside
the app and that there was no login; nothing else was reported against these.

- Browse and search anime and manga (AniList), title pages, genres, trending and seasonal lists.
- Local library and history, kept on the phone.
- Age filter, settings, language (English and Indonesian), first-run intro.
- Pepper&Carrot reader and the classic animation player (open-licensed content).

## Built and unit-tested, not yet confirmed on a phone

New with the in-app watching, reading and listening work.

- **Zanime's own browser window** for official pages. Only https, stays on the same site, shows a
  banner before leaving it, refuses certificate errors and device permissions, and can clear its
  site data from Settings.
- **Trailers and YouTube/Dailymotion videos** in their official embedded players, including
  YouTube playlists on a title's official links.
- **Free to watch from official channels**: the latest uploads of six licensed YouTube channels,
  on the home page and on a page of their own.
- **Spotify** through its official embed: paste a link, share one to Zanime, save favourites on
  the phone, open the same item in the Spotify app.
- **Updates**: release notes on first open of a new version, an update notice, download with
  progress, SHA-256 and signer checks, hand-off to Android's installer.
  See [UPDATES_AND_SIGNING.md](UPDATES_AND_SIGNING.md).

The unit tests cover the logic that does not need a phone: Spotify and YouTube link reading, the
embed pages, which addresses the browser window may open, how arguments travel between screens,
the update file rules and the channel feed reading. They do not cover how a page looks, how a
WebView or embedded player behaves, or the installer. Those need a phone.

Known limits that are by design, not bugs:

- Titles that exist only on a paid service open that service's official page. Whether you can
  watch there depends on your account.
- Spotify without an account usually plays a short preview. Zanime cannot search Spotify
  because that needs credentials the app must not hold.
- Playback stops when you leave the screen. There is no background playback.
- R8 shrinking is off and lint is skipped on release builds so far. The APK is larger than it
  needs to be.

## Written, not connected or not tested

- **Login with Google through Supabase** (sign-in, syncing the library, role lookup). The code
  is there. It stays off until a Supabase project is configured, because the project address and
  public key are empty in the build. The app then runs in local mode.
- **Database schema and access rules** (`supabase/`): drafted locally with tests, not applied to
  any project and not in this repository yet.
- **Reports from the title page.** The dialog exists. Sending needs the backend above.

## Not built

- The support website (`web/support/` only holds its icons for now).
- Follows, comments, direct messages, notifications.
- The admin dashboard, appeals, evidence uploads and email reports.
- Spotify search, background playback, downloads.

## Open decisions for the owner

- **Signing key custody.** The release key lives in the GitHub Actions cache. A durable copy as
  repository secrets is recommended; see [UPDATES_AND_SIGNING.md](UPDATES_AND_SIGNING.md).
- **Support address.** `SUPPORT_URL` in the build defaults to `https://zanime-support.vercel.app`.
  That name has not been claimed or checked, and nothing is deployed there. Do not rely on it
  until the site exists.
- **AniList.** Its terms ask for a contact before a public release. Write to the address on their
  site before sharing the app widely.
