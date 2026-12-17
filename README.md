# Zanime

An Android app for keeping up with anime, manga, manhwa and manhua, with a support website for
reporting problems.

Full documentation is in [`docs/`](docs/).

## Get the app

Each push builds a test APK. Open the [latest test build](https://github.com/CFSTUDIO-project/Zanime/releases/tag/debug-latest)
on your Android phone and download `zanime-debug.apk`.

## What is in this repository

| Folder | Contents |
| --- | --- |
| `android/` | The app (Kotlin, Jetpack Compose) |
| `web/support/` | Zanime Support: reports, appeals and help |
| `supabase/` | Database tables, access rules and their tests |
| `tools/` | Scripts used by CI and to draw the brand assets |
| `docs/` | Decisions, architecture, security and phone-only setup |

## Content

Zanime does not host or restream copyrighted anime or manga. Catalog details come from AniList
and every title links to official services. What can be watched or read inside the app is openly
licensed: the webcomic Pepper&Carrot by David Revoy (CC BY 4.0) and public-domain animation from
Wikimedia Commons. See [`docs/CONTENT_PROVIDER_POLICY.md`](docs/CONTENT_PROVIDER_POLICY.md).
