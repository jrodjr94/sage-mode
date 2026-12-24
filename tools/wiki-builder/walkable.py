"""
Checks the wiki's map points against the tiles you can really walk to.

Two things go wrong with raw wiki coordinates:
  - Some underground maps are drawn away from their real position (the Stronghold of Security, for example),
    so the wiki's numbers don't match the game's.
  - Some bosses are fought in a private area with no walkable route to it (Bryophyta, for example). There the
    useful destination is the entrance.

Walkable tiles, links (ladders, boats, teleports...) and map offsets come from the Shortest Path plugin's data:
https://github.com/Skretzo/shortest-path (BSD 2-Clause). It is the plugin that draws the Sage's routes, so a
point that passes here is one it can route to.
"""

import io
import re
import urllib.request
import zipfile
from collections import defaultdict, deque

DATA_URL = "https://codeload.github.com/Skretzo/shortest-path/zip/refs/heads/master"
RESOURCES = "src/main/resources/"
POINT = re.compile(r"\d+ \d+ \d+")

# Entrances the data has no name for: the tile you land on inside
ENTRANCES = {
    "varrock sewers": (3237, 9858, 0),
}


def point(text):
    text = text.strip()
    return tuple(int(n) for n in text.split()) if POINT.fullmatch(text) else None


class Walkable:
    def __init__(self, archive):
        """archive: the Shortest Path repository as a zip (bytes)."""
        self.regions = {}
        self.areas = []                    # (x, y, width, height, dx, dy, plane)
        self.named = dict(ENTRANCES)       # lower-case name -> a tile to go to
        self.links = defaultdict(list)
        self.facilities = {}               # "bank" -> [[x, y, plane, "where"], ...]
        arrivals = [(3222, 3218, 0)]       # Lumbridge
        with zipfile.ZipFile(io.BytesIO(archive)) as repo:
            for path in repo.namelist():
                name = path.split("/", 1)[-1]  # drop the archive's top folder
                if name == RESOURCES + "collision-map.zip":
                    with zipfile.ZipFile(io.BytesIO(repo.read(path))) as tiles:
                        for region in tiles.namelist():
                            if re.fullmatch(r"\d+_\d+", region):
                                x, y = region.split("_")
                                self.regions[int(x), int(y)] = tiles.read(region)
                elif name == RESOURCES + "world-map-areas.tsv":
                    for line in repo.read(path).decode("utf-8").splitlines():
                        cells = line.split("\t")
                        if not line.startswith("#") and len(cells) >= 8:
                            self.areas.append(tuple(int(c) for c in cells[1:8]))
                elif name.startswith(RESOURCES + "destinations/") and name.endswith(".tsv"):
                    kind = name.rsplit("/", 1)[-1][:-4].replace("_", " ")
                    spots = self.facilities.setdefault(kind, [])
                    for line in repo.read(path).decode("utf-8").splitlines():
                        cells = line.split("\t")
                        spot = point(cells[0])
                        if spot and not any(c.strip() for c in cells[2:]):  # skip ones that need a quest or unlock
                            spots.append([*spot, cells[1].strip() if len(cells) > 1 else ""])
                elif name.startswith(RESOURCES + "transports/") and name.endswith(".tsv") \
                        and "seasonal" not in name and "poh" not in name:
                    arrivals += self._read_links(repo.read(path).decode("utf-8"))
        if len(self.regions) < 500 or not self.areas or len(self.links) < 1000:
            raise RuntimeError("Shortest Path's data has moved or changed format; update tools/wiki-builder/walkable.py")
        self.reached = self._flood(arrivals)
        for kind, spots in self.facilities.items():
            self.facilities[kind] = [s for s in spots if self.nearest(tuple(s[:3]), 2)]

    def _read_links(self, text):
        arrivals = []
        section = None
        for line in text.splitlines():
            if line.startswith("#"):
                section = line.strip("# \t").lower()
                continue
            cells = line.split("\t")
            first = point(cells[0])
            second = point(cells[1]) if len(cells) > 1 else None
            if first and second:
                self.links[first].append(second)
                # The first way down in a section named after a dungeon is its entrance
                if section and first[1] < 4200 and second[1] > 4200:
                    self.named.setdefault(section, second)
            elif first or second:
                spot = first or second
                arrivals.append(spot)
                # "Giantsoul amulet: 1. Bryophyta" lands outside Bryophyta's lair
                for cell in cells[1:]:
                    m = re.search(r": (?:\d+\. )?([A-Z][^:]+)$", cell)
                    if m:
                        self.named.setdefault(m.group(1).strip().lower(), spot)
        return arrivals

    def _open(self, x, y, plane, flag):
        region = self.regions.get((x >> 6, y >> 6))
        if region is None:
            return False
        bit = (plane * 4096 + (y & 63) * 64 + (x & 63)) * 4 + flag
        return bit >> 3 < len(region) and region[bit >> 3] >> (bit & 7) & 1 == 1

    def _flood(self, starts):
        seen = set(starts)
        queue = deque(seen)
        while queue:
            x, y, p = tile = queue.popleft()
            steps = list(self.links.get(tile, ()))
            if self._open(x, y, p, 0):
                steps.append((x, y + 1, p))
            if self._open(x, y - 1, p, 0):
                steps.append((x, y - 1, p))
            if self._open(x, y, p, 1):
                steps.append((x + 1, y, p))
            if self._open(x - 1, y, p, 1):
                steps.append((x - 1, y, p))
            for step in steps:
                if step not in seen:
                    seen.add(step)
                    queue.append(step)
        return seen

    def nearest(self, spot, radius):
        """The closest reachable tile within radius on the same floor, or None."""
        x, y, p = spot
        if spot in self.reached:
            return spot
        close = [(abs(a) + abs(b), (x + a, y + b, p)) for a in range(-radius, radius + 1) for b in range(-radius, radius + 1)
                 if (x + a, y + b, p) in self.reached]
        return min(close)[1] if close else None

    def fix(self, spot, radius=3):
        """The real, reachable tile for a wiki map point, or None."""
        spot = tuple(spot)
        found = self.nearest(spot, radius)
        if found:
            return found
        x, y, p = spot
        for ax, ay, width, height, dx, dy, plane in self.areas:
            if ax <= x < ax + width and ay <= y < ay + height:
                for floor in dict.fromkeys((plane, p)):
                    found = self.nearest((x + dx, y + dy, floor), radius)
                    if found:
                        return found
        return None

    def fix_all(self, spots, radius=3):
        fixed = [self.fix(s, radius) for s in spots or []]
        return [list(s) for s in dict.fromkeys(f for f in fixed if f)]


def fix_locations(entries, walkable):
    """Corrects every entry's points in place. Entries that can't be walked to get their entrance instead
    ("en"), or are marked as having no route ("np")."""
    by_title = {e["t"].lower(): e for e in entries}
    counts = {"corrected": 0, "entrance": 0, "no route": 0}

    for entry in entries:
        for area in entry.get("sp", []):
            if "p" in area:
                area["p"] = walkable.fix_all(area["p"])
                if not area["p"]:
                    del area["p"]
        before = entry.get("p")
        if before:
            entry["p"] = walkable.fix_all(before) or walkable.fix_all(before, 12)
            counts["corrected"] += bool(entry["p"]) and not any(tuple(b) in walkable.reached for b in before)

    def entrance(entry):
        title = entry["t"].lower()
        if title in walkable.named:
            return walkable.named[title]
        # "Obor's Lair (Edgeville Dungeon)" -> Edgeville Dungeon
        for area in entry.get("sp", []):
            for part in re.split(r"[():,]| - ", area["n"]):
                part = part.strip().lower()
                if part in walkable.named:
                    return walkable.named[part]
                place = by_title.get(part)
                if place and place["k"] == "place" and place.get("p"):
                    return tuple(place["p"][0])
        return None

    # Places first, so monsters can fall back on them
    for entry in sorted(entries, key=lambda e: e["k"] != "place"):
        if entry.get("p") or entry["k"] not in ("place", "monster") and "p" not in entry:
            continue
        had_points = "p" in entry
        entry.pop("p", None)
        spot = entrance(entry)
        spot = spot and walkable.nearest(tuple(spot), 3)
        if spot:
            entry["p"] = [list(spot)]
            entry["en"] = True
            counts["entrance"] += 1
        elif had_points:
            entry["np"] = True
            counts["no route"] += 1
    return counts


def load():
    print("Checking locations against Shortest Path's walkable tiles...")
    request = urllib.request.Request(DATA_URL, headers={"User-Agent": "SageModeKnowledgeBuilder"})
    with urllib.request.urlopen(request, timeout=180) as response:
        return Walkable(response.read())
