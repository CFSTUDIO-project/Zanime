#!/usr/bin/env python3
"""Checks that the live content sources still answer the way the app expects.

Reads the app's own GraphQL queries, filter names and public-domain file list, so a change on
either side is noticed by CI instead of by users. A source that is merely down or rate limiting
is reported as a warning; a changed contract fails the job.
"""
import datetime
import json
import pathlib
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
APP = ROOT / "android/app/src/main"
AGENT = "Zanime-CI/0.1 (https://github.com/CFSTUDIO-project/Zanime)"
failures = []


def notice(message):
    print(f"::notice::{message}")


def warn(message):
    print(f"::warning::{message}")


def fail(message):
    failures.append(message)
    print(f"::error::{message}")


class Unavailable(Exception):
    pass


def request(url, data=None, method=None, headers=None):
    req = urllib.request.Request(url, data=data, method=method, headers={"User-Agent": AGENT, **(headers or {})})
    try:
        with urllib.request.urlopen(req, timeout=30) as response:
            return response.status, response.read()
    except urllib.error.HTTPError as error:
        body = error.read()
        if error.code in (408, 429) or error.code >= 500 or (error.code == 403 and b"disabled" in body):
            raise Unavailable(f"HTTP {error.code} from {urllib.parse.urlsplit(url).netloc}")
        return error.code, body
    except (urllib.error.URLError, TimeoutError) as error:
        raise Unavailable(f"{urllib.parse.urlsplit(url).netloc}: {error}")


def graphql(query, variables):
    payload = json.dumps({"query": query, "variables": variables}).encode()
    status, body = request(
        "https://graphql.anilist.co", payload, "POST", {"Content-Type": "application/json", "Accept": "application/json"}
    )
    result = json.loads(body or b"{}")
    if status != 200 or result.get("errors"):
        raise AssertionError(f"HTTP {status}: {json.dumps(result.get('errors'))[:400]}")
    time.sleep(1)
    return result["data"]


def check_anilist():
    card = (APP / "resources/graphql/card.graphql").read_text()
    today = datetime.date.today()
    season = {12: "WINTER", 1: "WINTER", 2: "WINTER", 3: "SPRING", 4: "SPRING", 5: "SPRING",
              6: "SUMMER", 7: "SUMMER", 8: "SUMMER"}.get(today.month, "FALL")
    year = today.year + (1 if today.month == 12 else 0)
    queries = {
        "home_anime": {"season": season, "year": year},
        "home_comics": {},
        "search": {"page": 1, "search": "one piece", "sort": ["SEARCH_MATCH"], "genres": ["Adventure"]},
        "detail": {"id": 21},
    }
    for name, variables in queries.items():
        try:
            data = graphql((APP / f"resources/graphql/{name}.graphql").read_text() + "\n" + card, variables)
            if name == "search" and not data["Page"]["media"]:
                fail("AniList search returned nothing for 'one piece'")
            else:
                notice(f"AniList query {name} works")
        except AssertionError as error:
            fail(f"AniList query {name} is rejected: {error}")

    filters = (APP / "java/app/zanime/model/Filters.kt").read_text()

    def names(value):
        block = re.search(rf"val {value} = listOf\((.*?)\)", filters, re.S).group(1)
        return re.findall(r'"([^"]+)"', block)

    data = graphql("{ GenreCollection MediaTagCollection { name isAdult } }", {})
    missing = [g for g in names("genres") if g not in data["GenreCollection"]]
    tags = {t["name"]: t["isAdult"] for t in data["MediaTagCollection"]}
    missing += [t for t in names("tags") if t not in tags]
    adult = [t for t in names("tags") if tags.get(t)]
    if missing:
        fail(f"Filter names unknown to AniList: {', '.join(missing)}")
    if adult:
        fail(f"Adult tags must not be offered as filters: {', '.join(adult)}")
    if not missing and not adult:
        notice("Every search filter name exists and none is adult")


def check_pepper_carrot():
    base = "https://www.peppercarrot.com/0_sources"
    status, body = request(f"{base}/episodes.json")
    if status != 200:
        return fail(f"episodes.json answered HTTP {status}")
    episodes = json.loads(body)
    usable = [e for e in episodes if re.match(r"^ep\d+[_-].+", e.get("name", "")) and e.get("translated_languages")]
    if not usable or "total_pages" not in usable[0]:
        return fail("episodes.json no longer has name, total_pages and translated_languages")
    first = usable[0]
    number = int(re.match(r"^ep(\d+)", first["name"]).group(1))
    for page in (0, 1):
        url = f"{base}/{first['name']}/low-res/en_Pepper-and-Carrot_by-David-Revoy_E{number:02d}P{page:02d}.jpg"
        status, _ = request(url, method="HEAD")
        if status != 200:
            return fail(f"Comic page answered HTTP {status}: {url}")
    notice(f"Pepper&Carrot: {len(usable)} episodes listed and pages load")


def check_commons():
    source = (APP / "java/app/zanime/data/FreeContent.kt").read_text()
    files = [f.replace('\\"', '"') for f in re.findall(r'Seed\(\s*"(File:(?:\\.|[^"\\])*)"', source)]
    if not files:
        return fail("No public-domain files found in FreeContent.kt")
    query = urllib.parse.urlencode({
        "action": "query", "format": "json", "formatversion": "2", "prop": "videoinfo",
        "viprop": "url|size|derivatives", "viurlwidth": "500", "titles": "|".join(files),
    })
    status, body = request(f"https://commons.wikimedia.org/w/api.php?{query}")
    if status != 200:
        return fail(f"Wikimedia API answered HTTP {status}")
    pages = {p.get("title"): p for p in json.loads(body).get("query", {}).get("pages", [])}
    for name in files:
        info = (pages.get(name) or {}).get("videoinfo") or [{}]
        playable = [
            d for d in info[0].get("derivatives", [])
            if d.get("type", "").split(";")[0].strip() in ("video/webm", "video/mp4")
            and d.get("src", "").startswith("https://upload.wikimedia.org/") and d.get("height")
        ]
        if playable:
            notice(f"{name}: {len(playable)} playable encodes")
        else:
            fail(f"No playable video for {name}")


for check in (check_anilist, check_pepper_carrot, check_commons):
    try:
        check()
    except Unavailable as error:
        warn(f"{check.__name__} skipped, source unavailable: {error}")
    except (AssertionError, KeyError, ValueError, AttributeError) as error:
        fail(f"{check.__name__} could not read the response: {type(error).__name__}: {error}")

sys.exit(1 if failures else 0)
