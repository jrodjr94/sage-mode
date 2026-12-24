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

import walkable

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
    "shop": ["Shops"],
    "topic": ["Mechanics", "Gods"],   # how the game works, and its lore
    "object": [],                     # rocks, trees and other things to use; see EXTRA_PAGES
}
# Useful pages that aren't in a handy category of their own
EXTRA_PAGES = {
    "topic": ["Wilderness", "Death", "Combat", "Combat triangle", "Prayer", "Membership", "Free-to-play", "Members",
              "Grand Exchange", "Ironman Mode", "Prayer flicking", "Achievement Diary", "Collection log", "Slayer",
              "Skills", "Attack", "Strength", "Defence", "Ranged", "Magic", "Runecraft", "Construction", "Hitpoints",
              "Agility", "Herblore", "Thieving", "Crafting", "Fletching", "Hunter", "Mining", "Smithing", "Fishing",
              "Cooking", "Firemaking", "Woodcutting", "Farming", "Sailing", "Clan", "Poison", "Venom", "Run energy",
              "Treasure Trails", "Random events", "Teleportation", "Food", "Potion", "God Wars", "Gielinor", "Third Age",
              "Ages", "Fairy ring", "Spirit tree", "High Level Alchemy", "Bond", "Dwarf multicannon"],
    "object": ["Clay rocks", "Copper rocks", "Tin rocks", "Iron rocks", "Silver rocks", "Coal rocks", "Gold rocks",
               "Mithril rocks", "Adamantite rocks", "Runite rocks", "Blurite rocks", "Tree", "Oak tree", "Willow tree",
               "Maple tree", "Yew tree", "Magic tree", "Teak tree", "Mahogany tree", "Redwood tree", "Furnace", "Range",
               "Cooking range", "Spinning wheel", "Pottery wheel", "Potter's Wheel", "Pottery Oven", "Loom", "Windmill",
               "Hopper", "Sand pit", "Bank deposit box", "Crashed Star"],
}

# Which fields to keep from each infobox
INFOBOX_FIELDS = {
    "infobox item": ["examine", "members", "quest", "tradeable", "weight"],
    "infobox bonuses": [],
    "infobox npc": ["examine", "location", "members", "shop", "race"],
    "infobox monster": ["examine", "combat", "hitpoints", "slaylvl", "attack style", "members", "aggressive",
                        "max hit", "elementalweaknesstype", "elementalweaknesspercent",
                        "dstab", "dslash", "dcrush", "dmagic", "dlight", "dstandard", "dheavy"],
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
    text = re.sub(r"\s*\((?:Jagex )?pronunciation:?[^()]*\)", "", text)
    text = re.sub(r"\([\s,;/]*\)", "", text)         # empty brackets left by removed templates
    text = re.sub(r"\s{2,}", " ", text)
    return text.strip(" ,;")


SKILL_ICON = re.compile(r"\{\{\s*(?:SCP|Skill clickpic)\s*\|\s*([A-Za-z ]+?)\s*(?:\|\s*(\d[\d,]*)\s*(\+?))?\s*(?:\|[^{}]*)?\}\}(\+?)(\s*(?:\[\[)?([A-Za-z]+))?", re.I)


def write_out_levels(text):
    """{{SCP|Mining|40}} -> "40 Mining", so requirements keep their numbers as plain text."""
    def words(m):
        skill, level, plus, plus2, following, next_word = m.groups()
        repeated = next_word and next_word.lower() == skill.lower()
        name = "" if repeated else "Quest points" if skill.lower() == "quest" and not (next_word or "").lower() == "quest" else skill
        return " ".join(x for x in ((level or "") + (plus or plus2 or ""), name) if x) + (following or "")
    return SKILL_ICON.sub(words, text)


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


def map_points(template, any_map=False):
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
    if map_id not in (0, -1) and not any_map:
        return []  # a separate wiki map, such as a dungeon; callers can ask for these too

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


ACCESS_HEADINGS = re.compile(r"access|getting there|entrance|requirement|getting in", re.I)
ENTER = r"\b(?:access\w*|enter\w*|entry|entrance|reach\w*|unlock\w*|available|gain\w*)\b"
QUEST_STEP = r"\b(?:complet\w+|finish\w+|start\w*|begun|during|after|requires?|required|until|progress\w*)\b"
ONLY_PART = re.compile(r"\b(shortcut|teleport\w*|part of|parts of|area of the|section|optional\w*|assigned|task|easier|alternativ\w*|"
                       r"after the events|inaccessible|free passage|fairy ring|discount)\b", re.I)
QUEST_FOE = re.compile(r"\b(fought|encountered|defeated|faced|summoned|killed|version of|seen|appears?|enemy|boss)\b", re.I)


def access_text(code):
    """The opening text plus any 'Getting there' or 'Requirements' section, as plain sentences."""
    sections = code.get_sections(include_lead=True, flat=True)
    if not sections:
        return ""
    out = [lead_text(code) or ""]
    for section in sections[1:]:
        headings = section.filter_headings(recursive=False)
        if headings and ACCESS_HEADINGS.search(clean(headings[0].title)):
            section.remove(headings[0])
            out.append(clean(section)[:1500])
    return " ".join(out)


def quests_to_enter(text, quest_names):
    """Quests the text says you need before you can get in, e.g. 'accessed ... after completion of the quest
    Below Ice Mountain'. Passing mentions of a quest, shortcuts and part-areas don't count."""
    found = []
    for sentence in re.split(r"(?<=[.!?])\s+", text or ""):
        if ONLY_PART.search(sentence):
            continue
        for quest in quest_names:
            if quest not in sentence or quest in found:
                continue
            name = re.escape(quest)
            before = ENTER + r".{0,120}?" + QUEST_STEP + r".{0,45}?" + name + r"(?!\w)"
            after = r"\b(?:requires?|must|complet\w+|start\w*|finish\w+)\b.{0,45}?" + name + r"(?!\w).{0,80}?" + ENTER
            if re.search(before, sentence, re.I) or re.search(after, sentence, re.I):
                found.append(quest)
    # "Monkey Madness" inside "Monkey Madness II": keep the longer name
    return [q for q in found if not any(q != o and q in o for o in found)]


def quest_only(title, text, quest_names):
    """True for monsters that exist only as part of a quest (or as a Nightmare Zone copy)."""
    if "(nightmare zone)" in title.lower():
        return True
    first = " ".join(re.split(r"(?<=[.!?])\s+", text or "")[:2])
    return bool(QUEST_FOE.search(first)) and any(
        re.search(r"\b(?:during|in|of|for)\b(?: the)?(?: quest| miniquest)?[ ,]*" + re.escape(q) + r"(?!\w)", first) for q in quest_names
        if q in first) and not re.search(r"\b(commonly|can be found|various|throughout|also)\b", first, re.I)


def parse_page(title, text):
    """Returns (fields, summary, drops, points, more text, areas) for one page."""
    code = mwparserfromhell.parse(write_out_levels(text))
    fields = {}
    drops = []
    start_points = []   # quest start, preferred
    points = []
    dungeon_points = [] # points on a dungeon's own map; used after the surface ones
    spawn_areas = []    # names of the areas a monster or NPC appears in
    areas = []          # the same areas with a members flag and a few coordinates each
    for template in code.filter_templates():
        name = str(template.name).strip().lower().replace("_", " ")
        if name in INFOBOX_FIELDS:
            for field in INFOBOX_FIELDS[name]:
                if field not in fields:
                    value = param(template, field)
                    if value:
                        fields[field] = value
        elif name in ("map", "locline", "objectlocline"):
            here = map_points(template)
            points += here
            under = [] if here else map_points(template, any_map=True)
            dungeon_points += under
            if name != "map" and template.has("location"):
                area = clean(template.get("location").value)
                if area and area not in spawn_areas and len(spawn_areas) < 6:
                    spawn_areas.append(area)
                if area and len(areas) < 60:
                    row = {"n": area}
                    if (param(template, "members") or "").lower().startswith("y"):
                        row["m"] = True
                    if here or under:
                        row["p"] = [list(p) for p in (here or under)[:3]]
                    areas.append(row)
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
    for point in start_points + points + dungeon_points:
        if point not in unique:
            unique.append(point)
    return fields, summary(code), drops, [list(p) for p in unique[:MAX_POINTS]], lead_text(code), areas



# ---------------------------------------------------------------- Items, shops and rewards

BONUSES = ["astab", "aslash", "acrush", "amagic", "arange", "dstab", "dslash", "dcrush", "dmagic", "drange",
           "str", "rstr", "mdmg", "prayer"]


def whole(text, default=0):
    m = re.search(r"-?\d+", (text or "").replace(",", "").replace("\u2212", "-"))
    return int(m.group()) if m else default


def template_named(code, *names):
    return [t for t in code.filter_templates() if str(t.name).strip().lower().replace("_", " ") in names]


def parse_equipment(code, raw):
    """What wearing an item gives you and the levels it needs, or None if it can't be worn."""
    for t in template_named(code, "infobox bonuses"):
        slot = param(t, "slot")
        if not slot:
            continue
        gear = {"sl": slot.lower(), "b": [whole(param(t, b)) for b in BONUSES]}
        speed = param(t, "speed")
        if speed and speed.isdigit():
            gear["sp"] = int(speed)
        style = param(t, "combatstyle")
        if style:
            gear["cs"] = style.lower()
        needs = {}
        text = lead_text(code) or ""
        for sentence in re.split(r"(?<=[.!?])\s+", text):
            if re.search(r"\b(wear\w*|wield\w*|equip\w*|worn|used?|using)\b", sentence, re.I) and re.search(r"requir|need|must|level|only|with at least", sentence, re.I):
                for skill in ("Attack", "Strength", "Defence", "Ranged", "Magic", "Prayer", "Hitpoints", "Slayer"):
                    m = re.search(r"(?:level )?(\d{1,2}) (?:(?:Attack|Strength|Defence|Ranged|Magic|Prayer|Hitpoints),? (?:and )?)*" + skill, sentence) \
                        or re.search(skill + r" level of (?:at least )?(\d{1,2})", sentence)
                    if m:
                        needs.setdefault(skill, int(m.group(1)))
                if needs:
                    break
        if needs:
            gear["rq"] = needs
        return gear
    return None


def parse_recipes(title, code):
    """How an item is made: skills, materials, tools and where."""
    recipes = []
    for t in template_named(code, "recipe"):
        makes = param(t, "output1") or title
        if makes.lower() != title.lower():
            continue
        recipe = {}
        skills = {}
        for n in range(1, 5):
            skill = clean(tparam(t, f"skill{n}") or "")
            if skill:
                skills[skill] = whole(tparam(t, f"skill{n}lvl"), 1)
                if n == 1 and tparam(t, "skill1exp"):
                    m = re.search(r"\d+(?:\.\d+)?", tparam(t, "skill1exp").replace(",", ""))
                    if m:
                        recipe["xp"] = float(m.group())
        if skills:
            recipe["s"] = skills
        materials = []
        for n in range(1, 13):
            material = clean(tparam(t, f"mat{n}") or "")
            if material:
                materials.append([material, max(1, whole(tparam(t, f"mat{n}quantity"), 1))])
        if not materials:
            continue
        recipe["m"] = materials
        made = whole(tparam(t, "output1quantity"), 1)
        if made > 1:
            recipe["n"] = made
        for key, field in (("tools", "tl"), ("facilities", "at")):
            value = clean(tparam(t, key) or "")
            if value and value.lower() not in ("none", "no"):
                recipe[field] = value[:80]
        if yes(tparam(t, "members")):
            recipe["mem"] = True
        if recipe not in recipes:
            recipes.append(recipe)
    return recipes[:3]


def parse_stock(code):
    stock = []
    for t in template_named(code, "storeline"):
        name = param(t, "name")
        if name and name not in stock:
            stock.append(name)
    return stock[:80]


def parse_rewards(code):
    """What a quest gives you, as short lines."""
    lines = []
    for t in template_named(code, "quest rewards"):
        points = whole(tparam(t, "qp") or tparam(t, "questpoints"))
        if points:
            lines.append(f"{points} quest point" + ("s" if points > 1 else ""))
        for line in (tparam(t, "rewards") or "").split("\n"):
            line = clean(line.lstrip("*: "))
            if line and len(line) < 220:
                lines.append(line)
    return lines[:14]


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


def yes(text):
    return (text or "").strip().lower() in ("yes", "y", "true", "1")


def skill_levels(wikitext):
    """{{SCP|Attack|30}} and similar -> {"Attack": 30}."""
    levels = {}
    for t in mwparserfromhell.parse(wikitext).filter_templates():
        if str(t.name).strip().lower() in ("scp", "skill clickpic", "skillreq") and len(t.params) >= 2:
            skill = str(t.params[0].value).strip().title()
            level = re.match(r"\d+", str(t.params[1].value).strip())
            if (skill in SKILLS or skill == "Combat") and level:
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


def calc(expression):
    """Plain arithmetic like '60*2/3' -> number, or None. Only numbers and + - * / ( ) are accepted."""
    import ast
    import operator
    ops = {ast.Add: operator.add, ast.Sub: operator.sub, ast.Mult: operator.mul, ast.Div: operator.truediv}

    def run(node):
        if isinstance(node, ast.Constant) and isinstance(node.value, (int, float)):
            return float(node.value)
        if isinstance(node, ast.UnaryOp) and isinstance(node.op, ast.USub):
            return -run(node.operand)
        if isinstance(node, ast.BinOp) and type(node.op) in ops:
            return ops[type(node.op)](run(node.left), run(node.right))
        raise ValueError(expression)

    if len(expression) > 300:
        return None
    try:
        return run(ast.parse(expression.strip(), mode="eval").body)
    except (ValueError, SyntaxError, ZeroDivisionError, RecursionError):
        return None


def amount_of(wikitext, variables):
    """A number from a guide field: '1,337', '{{#expr:110*2}}' or '{{#var:kph}}*3'. None if it can't be worked out."""
    text = re.sub(r"<!--.*?-->|<ref.*?</ref>|<ref[^>]*/>", "", wikitext or "", flags=re.S)
    for _ in range(12):
        new = re.sub(r"\{\{\s*#var(?:defineecho)?:\s*([^{}|]+?)\s*(?:\|([^{}]*))?\}\}",
                     lambda m: str(variables.get(m.group(1).strip(), m.group(2) or "?")), text, flags=re.I)
        new = re.sub(r"\{\{\s*#expr:([^{}]*)\}\}", lambda m: "(" + m.group(1).strip() + ")", new, flags=re.I)
        if new == text:
            break
        text = new
    text = re.sub(r"(?<=\d),(?=\d{3})", "", text).strip()
    text = re.sub(r"\s*round\s*-?\d+", "", text)
    return calc(text) if text else None


def guide_variables(code):
    found = {}
    for m in re.finditer(r"\{\{\s*#vardefine(?:echo)?:\s*([^{}|]+?)\s*\|((?:[^{}]|\{\{[^{}]*\}\})*)\}\}", str(code), flags=re.I):
        value = amount_of(m.group(2), found)
        if value is not None:
            found[m.group(1).strip()] = value
    return found


def parse_money_guides(title, text):
    """The money making methods on a 'Money making guide/...' page: what each needs, uses and makes per hour."""
    code = mwparserfromhell.parse(text)
    variables = guide_variables(code)
    methods = []
    for t in code.filter_templates():
        if str(t.name).strip().lower().replace("_", " ") != "mmgtable" or yes(tparam(t, "exclude")):
            continue
        activity = clean(tparam(t, "activity") or "") or title.split("/", 1)[-1]
        # Anything not marked free-to-play counts as members-only
        method = {"t": activity, "page": title, "m": (tparam(t, "members") or "").strip().lower() not in ("no", "n", "false")}
        for key, field in (("category", "c"), ("intensity", "i")):
            value = clean(tparam(t, key) or "")
            if value:
                method[field] = value
        skills = skill_levels(tparam(t, "skill", "skills") or "")
        if skills:
            method["skills"] = skills
        quests = [q for q in links(tparam(t, "quest", "quests") or "") if q.lower() != "quests"]
        if quests:
            method["quests"] = quests
        for key, field in (("item", "items"), ("other", "other"), ("location", "where")):
            value = clean(tparam(t, key) or "")
            if value and value.lower() not in ("none", "n/a"):
                method[field] = value[:200]
        method["links"] = links(" ".join(tparam(t, k) or "" for k in ("location", "activity", "details", "other")))

        if re.search(r"wilderness", " ".join(tparam(t, k) or "" for k in ("location", "details", "other", "activity", "item")), re.I):
            method["w"] = True  # at least partly in the Wilderness, where other players can attack
        kph = amount_of(tparam(t, "kph"), variables)
        per_kill = yes(tparam(t, "isperkill"))
        ok = not (per_kill and kph is None)
        for side, field in (("input", "in"), ("output", "out")):
            rows = []
            for n in range(1, 80):
                item = clean(tparam(t, f"{side}{n}") or "")
                if not item:
                    continue
                raw = tparam(t, f"{side}{n}num")
                amount = 1.0 if raw is None else amount_of(raw, variables)
                own = tparam(t, f"{side}{n}isph")
                hourly = not per_kill
                if own is not None:
                    hourly = yes(own)
                if amount is None or (not hourly and kph is None):
                    if side == "input":
                        ok = False  # an unknown cost would make the method look better than it is
                    continue
                row = [item, round(amount * (1 if hourly else kph), 3)]
                value = amount_of(tparam(t, f"{side}{n}value"), variables)
                if value is not None:
                    row.append(value)
                rows.append(row)
            if rows:
                method[field] = rows
        if ok and "out" in method:
            methods.append(method)
    return methods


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
        method_name = re.sub(r"(?i)^\s*(alternative for )?levels?\s*[\d/+ ]+(?:-|–|—|to)\s*[\d/+ ]+\s*[:–—-]?\s*", "", heading).strip()
        method_name = re.sub(r"(?i)\s*\(levels?[^)]*\)\s*$", "", method_name).strip()
        method_name = re.sub(r"^[^A-Za-z\"']+", "", method_name)  # "45-65, 65-84/91/99: Blackjacking" -> "Blackjacking"
        if not method_name or re.search(r"questing|maximum hit|chart|quick|table|superheat", method_name, re.I):
            continue  # just a level range, or not a training spot
        text_part = summary(mwparserfromhell.parse(body), 300) or ""
        if re.search(r"^(see|for the full guide)\b|\bfor \.", text_part, re.I):
            text_part = ""  # only a pointer to another page, or prices that didn't survive the conversion
        steps.append({"from": int(m.group(1)), "to": int(m.group(2)), "h": method_name[0].upper() + method_name[1:], "s": text_part,
                      "links": links(body, 6)})
    if not steps:
        return None
    members = not title.lower().startswith("free-to-play")
    subject = re.sub(r"^(free|pay)-to-play\s+|\s+training$", "", title, flags=re.I).strip().title()
    return {"t": title, "skill": subject, "m": members, "steps": sorted(steps, key=lambda s: s["from"])}


def build_guides(wiki, limit):
    print("Reading money making guides...")
    titles = [t for t in wiki.category_pages(MONEY_CATEGORY) if t.startswith("Money making guide/")]
    if limit:
        titles = titles[:limit]
    money = []
    for title, text in wiki.page_texts(titles):
        money += parse_money_guides(title, text)
    print(f"  {len(titles)} guide pages -> {len(money)} money making methods, {sum(not m['m'] for m in money)} free-to-play")

    print("Reading training guides...")
    titles = [f"{kind}{subject} training" for subject in TRAINING_SUBJECTS for kind in ("Free-to-play ", "Pay-to-play ", "")]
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
        titles += EXTRA_PAGES.get(kind, [])
        if kind == "topic":
            titles = [t for t in titles if "/" not in t and ":" not in t]
        titles = list(dict.fromkeys(titles))  # keep order, drop duplicates
        if limit:
            titles = titles[:limit]
        if not titles:
            print(f"  warning: no pages found for '{kind}'. The wiki may have renamed the category.")
            continue

        print(f"Reading {len(titles)} {kind} pages...")
        for title, text in wiki.page_texts(titles):
            if text.lstrip().lower().startswith("#redirect"):
                continue
            if title in entries:
                continue  # already added under an earlier kind (e.g. a quest NPC)
            fields, lead, drops, points, more, areas = parse_page(title, text)
            entry = {"t": title, "k": kind}
            if lead:
                entry["s"] = lead
            if fields:
                entry["f"] = fields
            if drops:
                entry["_drops"] = drops
            if points:
                entry["p"] = points
            if areas and kind in ("monster", "object"):
                entry["sp"] = areas
            code = mwparserfromhell.parse(write_out_levels(text))
            if kind == "item":
                gear = parse_equipment(code, text)
                if gear:
                    entry["eq"] = gear
                recipes = parse_recipes(title, code)
                if recipes:
                    entry["r"] = recipes
            elif kind == "shop":
                stock = parse_stock(code)
                if not stock or re.search(r"historical|unused|discontinued", title, re.I):
                    continue  # an overview page, or a shop that isn't in the game
                entry["st"] = stock
            elif kind == "quest":
                rewards = parse_rewards(code)
                if rewards:
                    entry["rw"] = rewards
            if more and lead and len(more) > len(lead) + 40:
                entry["x"] = more
            if kind in ("monster", "place"):
                entry["_access"] = access_text(mwparserfromhell.parse(text))
            entries[title] = entry

    # Mark bosses, so the Sage doesn't suggest them as everyday training
    if "monster" in kinds:
        bosses = set(wiki.category_pages("Bosses"))
        print(f"Category:Bosses -> {len(bosses)} pages")
        for title in bosses:
            if title in entries:
                entries[title].setdefault("f", {})["boss"] = "yes"

    # Quests needed to reach a place or fight a monster
    quest_names = sorted((t for t, e in entries.items() if e["k"] == "quest" and t not in ("Quests", "Miniquests")), key=len, reverse=True)
    for entry in entries.values():
        text = entry.pop("_access", None)
        if text is None:
            continue
        needs = [q for q in quests_to_enter(text, quest_names) if q != entry["t"]]
        if needs:
            entry["q"] = needs
        if entry["k"] == "monster" and quest_only(entry["t"], text, quest_names):
            entry["qo"] = True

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

    # "Abyssal whip (or)" needs the same levels as the plain one
    for title, e in entries.items():
        if "eq" in e and "rq" not in e["eq"] and " (" in title:
            plain = entries.get(title.split(" (")[0])
            if plain and "rq" in plain.get("eq", {}):
                e["eq"]["rq"] = plain["eq"]["rq"]

    # Which shops sell each item
    for shop in [e for e in entries.values() if e["k"] == "shop"]:
        for name in shop.pop("st"):
            item = by_lower.get(name.lower())
            if item is not None and item["k"] == "item" and len(item.setdefault("sb", [])) < 12:
                item["sb"].append(shop["t"])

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
    paths = walkable.load()
    print("  " + ", ".join(f"{n} {what}" for what, n in walkable.fix_locations(entries, paths).items()))
    print("  gathered: " + ", ".join(f"{sum(1 for e in entries if key in e)} {what}" for key, what in (
        ("eq", "wearable items"), ("r", "recipes"), ("sb", "items sold in shops"), ("rw", "quest rewards"))))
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
        "near": paths.facilities,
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
