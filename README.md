# Zanime

An Android app for keeping up with anime, manga, manhwa and manhua. You can watch, read and
listen without leaving the app, using only sources that their owners put out for the public.

## Get the app

On your Android phone, open the newest build:

**<https://github.com/CFSTUDIO-project/Zanime/releases/latest/download/zanime.apk>**

Open the downloaded file and, if Android asks, allow installs from your browser or file manager.

**Updating:** you do not download again. When a new version is published, Zanime shows
"Zanime versi baru sudah siap" the next time it opens. Tap **Perbarui sekarang**, then **Pasang**.
The first time a new version opens, a short "Yang baru" note says what changed.

**If you had a test build from before (`zanime-debug.apk`):** uninstall it once. It was signed
with a different key, so Android will not install this one over it. After that, updates install
over the app normally. Library items kept only on the phone are removed with the uninstall.

## What it does today

- **Find:** search and browse anime and manga with covers, scores, genres and trailers
  (data from [AniList](https://anilist.co)).
- **Watch:** trailers; the latest episodes from official YouTube channels (Muse Indonesia,
  Ani-One Indonesia, Muse Asia and others); official YouTube playlists linked from a title;
  classic public-domain animation. All play inside Zanime.
- **Read:** the webcomic Pepper&Carrot (CC BY 4.0) in a built-in reader; the official pages of
  licensed titles open inside Zanime's own browser window.
- **Listen:** paste a Spotify link, or share one to Zanime, and play it in Zanime. Without a
  Spotify account it usually plays a short preview.
- **Keep:** a library and history on the phone, an age filter, English and Indonesian.
- **Stay current:** update notices and in-app download.

What is not built yet, and what has and has not been checked on a phone, is listed honestly in
[`docs/IMPLEMENTATION_STATUS.md`](docs/IMPLEMENTATION_STATUS.md). Login with Google and the support
website are next.

## Content

Zanime does not host, scrape or restream copyrighted anime or manga, and it does not bypass any
paywall or login. If a title has no official source it can play, it says so. The full rules, and
how a source gets added, are in [`docs/CONTENT_PROVIDER_POLICY.md`](docs/CONTENT_PROVIDER_POLICY.md).

## How it is built and released

Every push that changes the app is built on GitHub. Builds from `main` are signed and published
as a release (`zanime.apk` and `version.json`); the app reads that file to know about updates.
How the signing key is kept, and what to do about it, is in
[`docs/UPDATES_AND_SIGNING.md`](docs/UPDATES_AND_SIGNING.md). No keystore or secret is committed.

To build on a computer: JDK 21 and the Android SDK, then `cd android && ./gradlew assembleDebug`.

## What is in this repository

| Folder | Contents |
| --- | --- |
| `android/` | The app (Kotlin, Jetpack Compose) and its unit tests |
| `web/support/` | Icons for the support website. The site itself is not built yet |
| `tools/` | Scripts used by CI, to draw the brand assets and to check public sources |
| `docs/` | Content policy, updates and signing, implementation status, font licences |
| `.github/workflows/` | Build and release, source probe, signing-key keep-alive |

## Credits

Catalog data from [AniList](https://anilist.co). *Pepper&Carrot* by David Revoy,
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Classic films from
[Wikimedia Commons](https://commons.wikimedia.org). Videos play in YouTube's and Dailymotion's
embedded players and music in Spotify's, under their own terms. Fonts: Anton and DM Sans
(SIL OFL; see `docs/licenses/`).
