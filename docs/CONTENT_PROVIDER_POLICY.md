# Content provider policy

Zanime shows anime, manga, manhwa and manhua inside the app without ever taking the work from
its owner. This page says what is allowed in, what is not, and how a new source gets added.

## The rule

Zanime plays or shows something only when the owner of that thing put it there for the public
and the way Zanime reaches it is one the owner's own terms allow: their embedded player, their
official website, or a licence that permits reuse. If no such source exists for a title, Zanime
says so. It never invents a provider and never pretends a title has episodes or chapters.

## What is in the app today

| What you see | Where it comes from | How it reaches the screen |
| --- | --- | --- |
| Titles, covers, scores, genres, trailers | [AniList](https://anilist.co) public API (free, non-commercial use) | Read over HTTPS, shown with credit |
| Trailers | The trailer AniList lists for a title (YouTube or Dailymotion) | The host's own embedded player |
| "Free to watch from official channels" | Six YouTube channels run by the companies that license the shows (Muse Indonesia, Ani-One Indonesia, Muse Asia, Ani-One India, Ani-One Philippines, GUNDAM CHANNEL INTL) | YouTube's public feed lists the latest uploads; each plays in YouTube's own embedded player |
| Official streaming and reading pages | The links AniList lists for a title | Opened inside Zanime's own browser window. Zanime reads nothing from the page and may need you to sign in to that service |
| YouTube playlists on those links | Same links, when they point at a public YouTube playlist | YouTube's own embedded player |
| Classic animation | [Wikimedia Commons](https://commons.wikimedia.org) public-domain and openly licensed films | Streamed from `upload.wikimedia.org` by the in-app player |
| Pepper&Carrot | The webcomic by David Revoy, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | Pages read from the author's public source files, credited in the reader |
| Music | Spotify links you paste or share to Zanime | Spotify's official embedded player. Without a Spotify account it usually plays a short preview |

The ids of the six official channels were read from YouTube itself by `tools/probe_sources.py`
(run from the *Probe sources* workflow), together with each channel's name and handle. To check
them again, run that workflow and compare its log with `OfficialChannels.kt`.

## What is never done

- No scraping of streaming or reading sites, and no page, stream or image copied from a site
  that did not offer it for reuse.
- No bypassing of a paywall, login, region lock, DRM or any other access control.
- No downloading, extracting, caching or re-hosting of Spotify audio. Zanime stores only the
  link, title and cover you saved, on your phone.
- No unofficial mirror, "aggregator" or sideloaded source, even if it is popular.
- No adult-content discovery. Adult titles from the catalog are hidden by the age filter, also when a
  title is opened straight from a link. Videos from the official channels follow YouTube's own age
  restrictions: YouTube does not allow age-restricted videos to play in an embedded player.
- No advertising SDK and no sale of user information.

## What the player can and cannot promise

- A video can refuse to play outside YouTube (the uploader turned embedding off, or it is blocked
  in your region). Zanime then says so and offers to open it on YouTube instead of showing a
  blank player.
- Playback stops when you leave the screen or send Zanime to the background. Zanime does not
  promise background playback.
- Spotify's embedded player does not tell the app what it is playing, so Zanime shows no "now
  playing" animation it could not back up.
- Titles that exist only on a paid service open that service's official page. Whether you can
  watch depends on your account there.

## Adding a source

A new source needs all of these before any code is written:

1. The owner's written terms (a licence, an API agreement or an embed policy) that allow what
   Zanime would do. Link them in this file.
2. A way to reach it that needs no secret in the app and no bypass of anything.
3. An honest empty state for when the source has nothing, or is down.
4. A unit test for however its data is read.

If a source is withdrawn, or an owner asks, it is removed in the next release.

## Reporting a problem with content

Open an issue at <https://github.com/CFSTUDIO-project/Zanime/issues>, naming the title and the
screen. The support website for reports and appeals is planned and is not built yet.
