"""
Sage Mode wiki builder.

Downloads pages from the Old School RuneScape Wiki through its public API, pulls out
the facts Sage Aldric needs (infobox fields, a short summary, drop sources, quest
details and nicknames from redirects) and writes them to one compressed file that
ships inside the plugin:

    src/main/resources/com/sagemode/knowledge.json.gz

Run it from the repository root:

    py -m pip install -r tools/wiki-builder/requirements.txt
    py tools/wiki-builder/build_knowledge.py

Wiki content is (c) the OSRS Wiki contributors, licensed CC BY-NC-SA 3.0.
The output keeps that credit in its "meta" section.
"""

import argparse
import gzip
import hashlib
import json
import re
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

try:
    import mwparserfromhell
    import requests
except ImportError:
    sys.exit("Missing packages. Run:  py -m pip install -r tools/wiki-builder/requirements.txt")

API = "https://oldschool.runescape.wiki/api.php"
WIKI_URL = "https://oldschool.runescape.wiki/w/"
USER_AGENT = "SageModeWikiBuilder/0.1 (RuneLite plugin; https://github.com/jrodjr94/sage-mode)"
REQUEST_DELAY = 1.0  # seconds between live requests, to be gentle on the wiki
BATCH = 50           # pages per API request (the API maximum for page content)

ROOT = Path(__file__).resolve().parents[2]
CACHE_DIR = Path(__file__).resolve().parent / ".cache"
OUTPUT = ROOT / "src" / "main" / "resources" / "com" / "sagemode" / "knowledge.json.gz"

# Category on the wiki -> the kind of entry it becomes
CATEGORIES = {
    "quest": ["Quests", "Miniquests"],
    "npc": ["Non-player characters"],
    "monster": ["Monsters"],
    "item": ["Items"],
    "place": ["Settlements", "Dungeons", "Guilds", "Minigames"],
}

# Which fields to keep from each infobox
INFOBOX_FIELDS = {
    "infobox item": ["examine", "members", "quest", "tradeable", "weight"],
    "infobox bonuses": [],
    "infobox npc": ["examine", "location", "members", "shop", "race"],
    "infobox monster": ["examine", "combat", "hitpoints", "slaylvl", "attack style", "members", "aggressive"],
    "infobox location": ["location", "members", "type"],
    "infobox minigame": ["location", "members", "type"],
    "infobox shop": ["location", "owner", "members"],
    "infobox quest": ["members", "series"],
}
QUEST_FIELDS = ["start", "difficulty", "length", "requirements", "items", "recommended", "kills"]


# ---------------------------------------------------------------- HTTP with cache

class Wiki:
    def __init__(self, refresh=False):
        self.session = requests.Session()
        self.session.headers["User-Agent"] = USER_AGENT
        self.refresh = refresh
        self.last_request = 0.0
        CACHE_DIR.mkdir(exist_ok=True)

    def get(self, params):
        params = dict(params, format="json", formatversion="2", maxlag="5")
        key = hashlib.sha1(json.dumps(params, sort_keys=True).encode()).hexdigest()
        cached = CACHE_DIR / f"{key}.json"
        if cached.exists() and not self.refresh:
            return json.loads(cached.read_text(encoding="utf-8"))

        for attempt in range(5):
            wait = REQUEST_DELAY - (time.time() - self.last_request)
            if wait > 0:
                time.sleep(wait)
            self.last_request = time.time()
            try:
                response = self.session.get(API, params=params, timeout=60)
            except requests.RequestException as error:
                print(f"  network error ({error}), retrying...")
                time.sleep(5 * (attempt + 1))
                continue
            if response.status_code in (429, 503):
                time.sleep(10 * (attempt + 1))
                continue
            response.raise_for_status()
            data = response.json()
            if data.get("error", {}).get("code") == "maxlag":
                time.sleep(10)
                continue
            cached.write_text(json.dumps(data), encoding="utf-8")
            return data
        raise RuntimeError(f"The wiki kept refusing requests for {params}")

    def query_all(self, params):
        """Runs a query and follows 'continue' until everything is fetched."""
        params = dict(params, action="query")
        while True:
            data = self.get(params)
            yield data
            if "continue" not in data:
                return
            params = dict(params, **data["continue"])

    def category_pages(self, category):
        titles = []
        for data in self.query_all({
            "list": "categorymembers",
            "cmtitle": f"Category:{category}",
            "cmtype": "page",
            "cmnamespace": "0",
            "cmlimit": "max",
        }):
            titles += [m["title"] for m in data.get("query", {}).get("categorymembers", [])]
        return titles

    def page_texts(self, titles):
        """Yields (title, wikitext) for each page."""
        for i in range(0, len(titles), BATCH):
            chunk = titles[i:i + BATCH]
            for data in self.query_all({
                "titles": "|".join(chunk),
                "prop": "revisions",
                "rvprop": "content",
                "rvslots": "main",
            }):
                for page in data.get("query", {}).get("pages", []):
                    revisions = page.get("revisions")
                    if revisions:
                        yield page["title"], revisions[0]["slots"]["main"]["content"]
            print(f"  pages {min(i + BATCH, len(titles))}/{len(titles)}", end="\r")
        print()

    def redirects(self, titles):
        """Returns {page title: [redirect titles]} - these become nicknames."""
        result = {}
        for i in range(0, len(titles), BATCH):
            chunk = titles[i:i + BATCH]
            for data in self.query_all({
                "titles": "|".join(chunk),
                "prop": "redirects",
                "rdprop": "title",
                "rdnamespace": "0",
                "rdlimit": "max",
            }):
                for page in data.get("query", {}).get("pages", []):
                    names = [r["title"] for r in page.get("redirects", [])]
                    if names:
                        result.setdefault(page["title"], []).extend(names)
            print(f"  nicknames {min(i + BATCH, len(titles))}/{len(titles)}", end="\r")
        print()
        return result


# ---------------------------------------------------------------- Parsing

SKIP_LINK_PREFIXES = ("file:", "image:", "category:", "media:")


def clean(wikicode_or_text):
    """Turns wiki markup into plain text: links become their text, templates and refs disappear."""
    code = wikicode_or_text
    if isinstance(code, str):
        code = mwparserfromhell.parse(code)
    for link in code.filter_wikilinks(recursive=False):
        if str(link.title).strip().lower().startswith(SKIP_LINK_PREFIXES):
            try:
                code.remove(link)
            except ValueError:
                pass
    for tag in code.filter_tags(recursive=False):
        if str(tag.tag).lower() in ("ref", "gallery", "references"):
            try:
                code.remove(tag)
            except ValueError:
                pass
    text = code.strip_code(normalize=True, collapse=True)
    text = re.sub(r"'{2,}", "", text)          # leftover bold/italic marks
    text = re.sub(r"\s*\n\s*", " ", text)       # one line
    text = re.sub(r"\(\s*\)", "", text)         # empty brackets left by removed templates
    text = re.sub(r"\s{2,}", " ", text)
    return text.strip(" ,;")


def param(template, name):
    """A template parameter, falling back to the first version (name1) for multi-version infoboxes."""
    for key in (name, name + "1"):
        if template.has(key):
            value = clean(template.get(key).value)
            if value:
                return value
    return None


def list_param(template, name):
    """Like param(), but keeps list items (* bullets) separated by semicolons."""
    for key in (name, name + "1"):
        if template.has(key):
            raw = str(template.get(key).value)
            items = [clean(line.lstrip("*: ")) for line in raw.split("\n") if line.strip()]
            items = [i for i in items if i and i.lower() not in ("none", "n/a")]
            if items:
                return "; ".join(items)
    return None


def summary(code, max_chars=320):
    """The first one or two sentences of the page's opening paragraph."""
    sections = code.get_sections(include_lead=True, flat=True)
    if not sections:
        return None
    lead = mwparserfromhell.parse(str(sections[0]))
    for template in lead.filter_templates(recursive=False):
        try:
            lead.remove(template)
        except ValueError:
            pass
    for paragraph in str(lead).split("\n\n"):
        text = clean(paragraph)
        if len(text) < 25:
            continue
        sentences = re.split(r"(?<=[.!?])\s+", text)
        out = sentences[0]
        if len(sentences) > 1 and len(out) + len(sentences[1]) < max_chars:
            out += " " + sentences[1]
        return out[:max_chars].rstrip()
    return None


COORD_PATTERNS = [
    re.compile(r"x:\s*(\d{3,5})\s*,\s*y:\s*(\d{3,5})"),         # x:1234,y:4567
    re.compile(r"(?<![\d:x])(\d{3,5})\s*,\s*(\d{3,5})(?![\d:])"),  # 1234,4567
    re.compile(r"(?<![\w:])(\d{3,5}):(\d{3,5})(?![\d])"),           # 1234:4567
]
MAX_POINTS = 10


def valid_point(x, y):
    """Rough bounds of the game world, to skip numbers that aren't coordinates."""
    return 1000 <= x <= 4500 and 1000 <= y <= 13500


def coords_in(text):
    """All coordinate pairs written in a piece of map markup, in order."""
    found = []
    for pattern in COORD_PATTERNS:
        for m in pattern.finditer(text):
            x, y = int(m.group(1)), int(m.group(2))
            if valid_point(x, y):
                found.append((m.start(), x, y))
    found.sort()
    return [(x, y) for _, x, y in found]


def map_points(template):
    """Coordinates from a {{Map}} or {{LocLine}} template, as (x, y, plane)."""
    plane = 0
    map_id = 0
    for key in ("plane", "mapID", "mapid"):
        if template.has(key):
            value = str(template.get(key).value).strip()
            if re.fullmatch(r"-?\d+", value):
                if key == "plane":
                    plane = int(value)
                else:
                    map_id = int(value)
    if map_id not in (0, -1):
        return []  # instances and special maps can't be walked to

    points = []
    for p in template.params:
        if p.showkey:
            continue  # named options; coordinates are unnamed
        value = str(p.value)
        feature_plane = plane
        m = re.search(r"plane:\s*(\d)", value)
        if m:
            feature_plane = int(m.group(1))
        points += [(x, y, feature_plane) for x, y in coords_in(value)]

    # {{Map|x=...|y=...}} with no unnamed points: use the map's centre
    if not points and template.has("x") and template.has("y"):
        x, y = str(template.get("x").value).strip(), str(template.get("y").value).strip()
        if x.isdigit() and y.isdigit() and valid_point(int(x), int(y)):
            points.append((int(x), int(y), plane))
    return points


def lead_text(code, max_chars=1500):
    """More of the page's opening section, for the Sage's full-text search."""
    sections = code.get_sections(include_lead=True, flat=True)
    if not sections:
        return None
    lead = mwparserfromhell.parse(str(sections[0]))
    for template in lead.filter_templates(recursive=False):
        try:
            lead.remove(template)
        except ValueError:
            pass
    paragraphs = [clean(p) for p in str(lead).split("\n\n")]
    text = " ".join(p for p in paragraphs if len(p) >= 25)
    if len(text) > max_chars:
        text = text[:max_chars].rsplit(" ", 1)[0] + "..."
    return text or None


ACCESS_WORDS = re.compile(r"\b(after|complet\w*|requir\w*|must|unlock\w*|access\w*|during|only be|cannot (be )?(enter|reach|fought))\b", re.I)
ACCESS_HEADINGS = re.compile(r"access|getting there|entrance|requirement|getting in", re.I)


def access_links(code):
    """Pages linked where the page says what you need to get in or fight there, e.g. 'accessible after
    [[Below Ice Mountain]]'. Kept only if they turn out to be quests (checked once all pages are read)."""
    found = []
    sections = code.get_sections(include_lead=True, flat=True)
    if not sections:
        return found
    lead = str(sections[0])
    for sentence in re.split(r"(?<=[.!?])\s+", lead):
        if ACCESS_WORDS.search(sentence):
            found += links(sentence, 6)
    for section in sections[1:]:
        headings = section.filter_headings(recursive=False)
        if headings and ACCESS_HEADINGS.search(clean(headings[0].title)):
            for sentence in re.split(r"(?<=[.!?])\s+", str(section)):
                if ACCESS_WORDS.search(sentence):
                    found += links(sentence, 6)
    unique = []
    for f in found:
        if f not in unique:
            unique.append(f)
    return unique[:8]


def parse_page(title, text):
    """Returns (fields, summary, drops) for one page."""
    code = mwparserfromhell.parse(text)
    fields = {}
    drops = []
    start_points = []   # quest start, preferred
    points = []
    spawn_areas = []    # names of the areas a monster or NPC appears in
    for template in code.filter_templates():
        name = str(template.name).strip().lower().replace("_", " ")
        if name in INFOBOX_FIELDS:
            for field in INFOBOX_FIELDS[name]:
                if field not in fields:
                    value = param(template, field)
                    if value:
                        fields[field] = value
        elif name in ("map", "locline"):
            points += map_points(template)
            if name == "locline" and template.has("location"):
                area = clean(template.get("location").value)
                if area and area not in spawn_areas and len(spawn_areas) < 6:
                    spawn_areas.append(area)
        elif name == "quest details":
            if template.has("startmap"):
                start_points += [(x, y, 0) for x, y in coords_in(str(template.get("startmap").value))]
            for field in QUEST_FIELDS:
                value = list_param(template, field) if field in ("requirements", "items", "recommended", "kills") else param(template, field)
                if value:
                    fields[field] = value
        elif name == "dropsline":
            item = param(template, "name")
            if item:
                notes = str(template.get("namenotes").value) if template.has("namenotes") else ""
                drops.append({"item": item, "rarity": param(template, "rarity") or "", "quantity": param(template, "quantity") or "",
                              "members": "{{m}}" in notes.lower() or "(m)" in notes.lower()})
    if spawn_areas and "location" not in fields:
        fields["spawns"] = ", ".join(spawn_areas)

    unique = []
    for point in start_points + points:
        if point not in unique:
            unique.append(point)
    return fields, summary(code), drops, [list(p) for p in unique[:MAX_POINTS]], lead_text(code)



# ---------------------------------------------------------------- Guides

MONEY_CATEGORY = "Money making guides"
SKILLS = ["Attack", "Strength", "Defence", "Ranged", "Prayer", "Magic", "Runecraft", "Construction", "Hitpoints",
          "Agility", "Herblore", "Thieving", "Crafting", "Fletching", "Slayer", "Hunter", "Mining", "Smithing",
          "Fishing", "Cooking", "Firemaking", "Woodcutting", "Farming", "Sailing"]
# Training guide pages, e.g. "Free-to-play Fishing training" and "Pay-to-play Fishing training"
TRAINING_SUBJECTS = SKILLS + ["Melee", "Combat"]
RANGE = re.compile(r"(\d{1,2})\s*(?:-|–|—|to)\s*(\d{1,2})")


def tparam(template, *names):
    """A template parameter by any of several names, ignoring case. Raw wikitext or None."""
    wanted = {n.lower() for n in names}
    for p in template.params:
        if str(p.name).strip().lower() in wanted:
            value = str(p.value).strip()
            if value:
                return value
    return None


def skill_levels(wikitext):
    """{{SCP|Attack|30}} and similar -> {"Attack": 30}."""
    levels = {}
    for t in mwparserfromhell.parse(wikitext).filter_templates():
        if str(t.name).strip().lower() in ("scp", "skill clickpic", "skillreq") and len(t.params) >= 2:
            skill = str(t.params[0].value).strip().title()
            level = re.match(r"\d+", str(t.params[1].value).strip())
            if skill in SKILLS and level:
                levels.setdefault(skill, int(level.group()))  # the first one is the requirement; later ones are tips
    return levels


def links(wikitext, limit=12):
    """Targets of [[links]], in order, without files and categories."""
    out = []
    for link in mwparserfromhell.parse(wikitext).filter_wikilinks():
        target = str(link.title).split("#")[0].strip()
        if target and not target.lower().startswith(SKIP_LINK_PREFIXES) and target not in out:
            out.append(target)
        if len(out) >= limit:
            break
    return out


def number(text):
    m = re.search(r"\d[\d,]*(?:\.\d+)?", text or "")
    return float(m.group().replace(",", "")) if m else None


def parse_money_guide(title, text):
    """One money making method from a 'Money making guide/...' page: what it needs and what it makes per hour."""
    code = mwparserfromhell.parse(text)
    for t in code.filter_templates():
        if not str(t.name).strip().lower().startswith("money making guide"):
            continue
        method = {"t": tparam(t, "activity") and clean(tparam(t, "activity")) or title.split("/", 1)[-1], "page": title}
        members = (tparam(t, "members") or "").lower()
        method["m"] = members.startswith("y") or "mmg/f2p" not in text.lower()
        if members.startswith("n"):
            method["m"] = False
        for key, field in (("category", "c"), ("intensity", "i")):
            value = tparam(t, key)
            if value:
                method[field] = clean(value)
        skills = tparam(t, "skill", "skills")
        if skills:
            method["skills"] = skill_levels(skills)
        quests = tparam(t, "quest", "quests")
        if quests and clean(quests).lower() not in ("none", "n/a", ""):
            method["quests"] = links(quests)
        for key, field in (("item", "items"), ("other", "other"), ("location", "where")):
            value = tparam(t, key)
            if value and clean(value).lower() not in ("none", "n/a"):
                method[field] = clean(value)[:200]
        details = tparam(t, "details") or ""
        if details:
            method["s"] = summary(mwparserfromhell.parse(details), 260)
        method["links"] = links((tparam(t, "location") or "") + " " + details + " " + (tparam(t, "other") or ""))
        for side, field in (("input", "in"), ("output", "out")):
            rows = []
            for n in range(1, 30):
                item = tparam(t, f"{side}{n}")
                if not item:
                    continue
                amount = number(tparam(t, f"{side}{n}num", f"{side}{n}quantity", f"{side}{n}qty") or "1")
                rows.append([clean(item), amount if amount is not None else 1])
            if rows:
                method[field] = rows
        kph = tparam(t, "kph")
        if kph and number(kph):
            method["kph"] = number(kph)
        return method if "out" in method else None
    return None


def parse_training_guide(title, text):
    """A skill training guide: its sections that cover a level range, e.g. 'Levels 20-40: Fly fishing'."""
    code = mwparserfromhell.parse(text)
    steps = []
    for section in code.get_sections(levels=[2, 3]):
        headings = section.filter_headings(recursive=False)
        if not headings:
            continue
        heading = clean(headings[0].title)
        m = RANGE.search(heading)
        if not m:
            continue
        body = str(section)[len(str(headings[0])):]
        # Stop at the next sub-heading so each step has its own text
        body = re.split(r"\n=+[^=]", body, maxsplit=1)[0]
        text_part = summary(mwparserfromhell.parse(body), 300)
        steps.append({"from": int(m.group(1)), "to": int(m.group(2)), "h": heading, "s": text_part,
                      "links": links(body, 6)})
    if not steps:
        return None
    members = title.lower().startswith("pay-to-play")
    subject = re.sub(r"^(free|pay)-to-play\s+|\s+training$", "", title, flags=re.I).strip().title()
    return {"t": title, "skill": subject, "m": members, "steps": sorted(steps, key=lambda s: s["from"])}


def build_guides(wiki, limit):
    print("Reading money making guides...")
    titles = [t for t in wiki.category_pages(MONEY_CATEGORY) if t.startswith("Money making guide/")]
    if limit:
        titles = titles[:limit]
    money = []
    for title, text in wiki.page_texts(titles):
        method = parse_money_guide(title, text)
        if method:
            money.append(method)
    print(f"  {len(money)} money making methods")

    print("Reading training guides...")
    titles = [f"{kind} {subject} training" for subject in TRAINING_SUBJECTS for kind in ("Free-to-play", "Pay-to-play")]
    training = []
    for title, text in wiki.page_texts(titles):
        guide = parse_training_guide(title, text)
        if guide:
            training.append(guide)
    print(f"  {len(training)} training guides")
    return money, training


# ---------------------------------------------------------------- Build

def build(kinds, limit, refresh):
    wiki = Wiki(refresh=refresh)
    entries = {}

    for kind in kinds:
        titles = []
        for category in CATEGORIES[kind]:
            found = wiki.category_pages(category)
            print(f"Category:{category} -> {len(found)} pages")
            titles += found
        titles = list(dict.fromkeys(titles))  # keep order, drop duplicates
        if limit:
            titles = titles[:limit]
        if not titles:
            print(f"  warning: no pages found for '{kind}'. The wiki may have renamed the category.")
            continue

        print(f"Reading {len(titles)} {kind} pages...")
        for title, text in wiki.page_texts(titles):
            if title in entries:
                continue  # already added under an earlier kind (e.g. a quest NPC)
            fields, lead, drops, points, more = parse_page(title, text)
            entry = {"t": title, "k": kind}
            if lead:
                entry["s"] = lead
            if fields:
                entry["f"] = fields
            if drops:
                entry["_drops"] = drops
            if points:
                entry["p"] = points
            if more and lead and len(more) > len(lead) + 40:
                entry["x"] = more
            if kind in ("monster", "place", "npc"):
                needs = access_links(mwparserfromhell.parse(text))
                if needs:
                    entry["_access"] = needs
            entries[title] = entry

    # Mark bosses, so the Sage doesn't suggest them as everyday training
    if "monster" in kinds:
        bosses = set(wiki.category_pages("Bosses"))
        print(f"Category:Bosses -> {len(bosses)} pages")
        for title in bosses:
            if title in entries:
                entries[title].setdefault("f", {})["boss"] = "yes"

    # Quests needed to reach a place or fight a monster: keep only links that are quests
    by_lower_titles = {t.lower(): e for t, e in entries.items()}
    for entry in entries.values():
        needs = entry.pop("_access", None)
        if needs:
            quests = []
            for link in needs:
                target = by_lower_titles.get(link.lower())
                if target is not None and target["k"] == "quest" and target["t"] != entry["t"] and target["t"] not in quests:
                    quests.append(target["t"])
            if quests:
                entry["q"] = quests

    # Turn monster drop tables into "dropped by" lists on items
    by_lower = {t.lower(): e for t, e in entries.items()}
    for monster in [e for e in entries.values() if "_drops" in e]:
        drops = monster.pop("_drops")
        # The monster's own drop table, for working out what a kill is worth: [item, rarity, quantity, members-only]
        table = []
        for drop in drops:
            row = [drop["item"], drop["rarity"], drop["quantity"], "m" if drop.get("members") else ""]
            if row not in table and len(table) < 80:
                table.append(row)
        if table:
            monster["dt"] = table
        for drop in drops:
            item = by_lower.get(drop["item"].lower())
            if item is None:
                continue
            source = monster["t"] + (f" ({drop['rarity']})" if drop["rarity"] else "")
            item.setdefault("d", [])
            if source not in item["d"] and len(item["d"]) < 40:
                item["d"].append(source)

    print("Collecting nicknames from redirects...")
    for title, names in wiki.redirects(list(entries)).items():
        aliases = [n for n in names if len(n) <= 40 and n.lower() != title.lower()]
        if aliases:
            entries[title]["a"] = sorted(set(aliases))[:15]

    return list(entries.values())


def main():
    parser = argparse.ArgumentParser(description="Build Sage Mode's knowledge file from the OSRS Wiki.")
    parser.add_argument("--kinds", default=",".join(CATEGORIES),
                        help="Comma-separated kinds to include (default: all): " + ", ".join(CATEGORIES))
    parser.add_argument("--limit", type=int, default=0,
                        help="Only take this many pages per kind (handy for a quick test run)")
    parser.add_argument("--refresh", action="store_true",
                        help="Ignore the download cache and fetch everything again")
    args = parser.parse_args()

    kinds = [k.strip() for k in args.kinds.split(",") if k.strip()]
    unknown = [k for k in kinds if k not in CATEGORIES]
    if unknown:
        sys.exit(f"Unknown kind(s): {', '.join(unknown)}")

    started = time.time()
    entries = build(kinds, args.limit, args.refresh)
    money, training = build_guides(Wiki(refresh=args.refresh), args.limit)

    data = {
        "meta": {
            "source": "Old School RuneScape Wiki",
            "url": WIKI_URL,
            "license": "CC BY-NC-SA 3.0",
            "built": datetime.now(timezone.utc).strftime("%Y-%m-%d"),
            "count": len(entries),
        },
        "entries": entries,
        "money": money,
        "training": training,
    }
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(OUTPUT, "wt", encoding="utf-8") as out:
        json.dump(data, out, ensure_ascii=False, separators=(",", ":"))

    counts = {}
    for e in entries:
        counts[e["k"]] = counts.get(e["k"], 0) + 1
    size_mb = OUTPUT.stat().st_size / 1_000_000
    print(f"\nDone in {int(time.time() - started)}s: {len(entries)} entries {counts}, "
          f"{len(money)} money guides, {len(training)} training guides")
    print(f"Wrote {OUTPUT} ({size_mb:.1f} MB)")


if __name__ == "__main__":
    main()
