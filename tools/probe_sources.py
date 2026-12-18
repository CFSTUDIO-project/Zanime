#!/usr/bin/env python3
"""Prints what the public sources behind in-app playback really answer.

Run by hand from the "Probe sources" workflow. It changes nothing and never fails the job, so the
log is always readable. Findings go into docs and into the app's own source list, never from memory.
"""
import collections
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

AGENT = "Zanime-CI/0.1 (https://github.com/CFSTUDIO-project/Zanime)"


def get(url, data=None, method=None, headers=None):
    req = urllib.request.Request(url, data=data, method=method, headers={"User-Agent": AGENT, **(headers or {})})
    try:
        with urllib.request.urlopen(req, timeout=30) as response:
            return response.status, response.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as error:
        return error.code, error.read().decode("utf-8", "replace")
    except Exception as error:  # a probe reports, it does not stop
        return 0, f"{type(error).__name__}: {error}"


def section(title):
    print(f"\n::group::{title}", flush=True)
    print(f"=== {title}", flush=True)


def end():
    print("::endgroup::", flush=True)


def anilist():
    section("AniList: trailers, streaming episodes and external links of popular anime")
    query = """query($page:Int){Page(page:$page,perPage:50){media(type:ANIME,isAdult:false,sort:POPULARITY_DESC){
      id title{romaji} format trailer{id site thumbnail}
      externalLinks{site url type language isDisabled} streamingEpisodes{site url}}}}"""
    trailers = collections.Counter()
    episodes = collections.Counter()
    links = collections.Counter()
    youtube_links = []
    total = with_trailer = with_episodes = 0
    for page in (1, 2, 3):
        status, body = get(
            "https://graphql.anilist.co",
            json.dumps({"query": query, "variables": {"page": page}}).encode(),
            "POST",
            {"Content-Type": "application/json", "Accept": "application/json"},
        )
        try:
            data = json.loads(body)
            media = data["data"]["Page"]["media"]
        except Exception:
            print(f"page {page}: HTTP {status} {body[:300]}")
            continue
        for item in media:
            total += 1
            if item.get("trailer"):
                with_trailer += 1
                trailers[item["trailer"].get("site")] += 1
            if item.get("streamingEpisodes"):
                with_episodes += 1
                for episode in item["streamingEpisodes"]:
                    episodes[episode.get("site")] += 1
            for link in item.get("externalLinks") or []:
                if link.get("type") == "STREAMING" and not link.get("isDisabled"):
                    links[link.get("site")] += 1
                    if "youtu" in (link.get("url") or ""):
                        youtube_links.append((item["title"]["romaji"], link["site"], link["url"]))
        time.sleep(1.2)
    print(f"titles read: {total}; with a trailer: {with_trailer}; with streamingEpisodes: {with_episodes}")
    print("trailer sites:", dict(trailers))
    print("streamingEpisodes sites:", dict(episodes.most_common(15)))
    print("STREAMING external link sites:", dict(links.most_common(25)))
    print(f"STREAMING links that point at YouTube: {len(youtube_links)}")
    for row in youtube_links[:25]:
        print("  ", row)
    end()


CHANNEL = re.compile(r'"channelRenderer":\{"channelId":"(UC[A-Za-z0-9_-]{22})"')


def channels_for(name):
    query = urllib.parse.urlencode({"search_query": name, "sp": "EgIQAg=="})
    status, html = get(f"https://www.youtube.com/results?{query}", headers={"Accept-Language": "en"})
    found = []
    for match in CHANNEL.finditer(html):
        chunk = html[match.start(): match.start() + 2500]
        title = re.search(r'"title":\{"simpleText":"((?:[^"\\]|\\.)*)"', chunk)
        handle = re.search(r'"canonicalBaseUrl":"(/@[^"]+)"', chunk)
        subs = re.search(r'"subscriberCountText":\{"simpleText":"([^"]+)"', chunk)
        found.append((match.group(1), title.group(1) if title else "?", handle.group(1) if handle else "?",
                      subs.group(1) if subs else "?"))
        if len(found) == 5:
            break
    return status, found


def feed(channel_id):
    status, body = get(f"https://www.youtube.com/feeds/videos.xml?channel_id={channel_id}")
    entries = re.findall(
        r"<entry>.*?<yt:videoId>([^<]+)</yt:videoId>.*?<title>([^<]*)</title>.*?<published>([^<]+)</published>",
        body, re.S)
    return status, entries


def embeddable(video_id):
    watch = urllib.parse.quote(f"https://www.youtube.com/watch?v={video_id}", safe="")
    status, _ = get(f"https://www.youtube.com/oembed?url={watch}&format=json")
    return status


def youtube():
    section("YouTube: official channels, their feeds and whether their videos may be embedded")
    names = [
        "Muse Indonesia", "Ani-One Indonesia", "Ani-One Asia", "Muse Asia",
        "Gundam Info", "Crunchyroll Collection", "Aniplex",
    ]
    for name in names:
        status, found = channels_for(name)
        print(f"\n-- search '{name}': HTTP {status}, {len(found)} channels")
        for channel_id, title, handle, subs in found[:3]:
            code, entries = feed(channel_id)
            print(f"   {channel_id}  {title}  {handle}  {subs}  feed HTTP {code}, {len(entries)} videos")
            for video_id, video_title, published in entries[:4]:
                print(f"      {video_id}  oembed={embeddable(video_id)}  {published[:10]}  {video_title[:70]}")
            time.sleep(0.5)
        time.sleep(1)
    end()


def players():
    section("Player pieces reachable from here")
    for url in (
        "https://www.youtube.com/iframe_api",
        "https://www.youtube-nocookie.com/embed/aqz-KE-bpKQ",
        "https://open.spotify.com/embed/track/11dFghVXANMlKmJXsNCbNl",
    ):
        status, body = get(url)
        print(f"HTTP {status} {len(body):>7} bytes  {url}")
    end()


def spotify():
    section("Spotify oEmbed (no key needed) on the examples from Spotify's own documentation")
    for url in (
        "https://open.spotify.com/track/11dFghVXANMlKmJXsNCbNl",
        "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M",
    ):
        status, body = get("https://open.spotify.com/oembed?url=" + urllib.parse.quote(url, safe=""))
        print(f"HTTP {status} for {url}")
        try:
            data = json.loads(body)
            print("  keys:", sorted(data))
            print("  title:", data.get("title"), "| type:", data.get("type"), "| thumbnail:", data.get("thumbnail_url"))
            print("  html:", (data.get("html") or "")[:260])
        except Exception:
            print("  body:", body[:300])
    end()


if __name__ == "__main__":
    for step in (anilist, players, spotify, youtube):
        try:
            step()
        except Exception as error:
            print(f"{step.__name__} stopped: {type(error).__name__}: {error}")
            end()
    sys.exit(0)
