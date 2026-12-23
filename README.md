# Sage Mode

A RuneLite plugin featuring **Sage Aldric**, a client-side wizard who answers your questions about Gielinor.

- Floating wizard button (hold Alt and drag to move): click to summon Sage Aldric and ask a question, click again to dismiss him
- A hotkey (Alt+S by default) to summon him and ask a question
- Type `::sage` followed by a question in the chatbox (e.g. `::sage where is hans`) to ask without opening the prompt
- Appearance: any NPC's look (the Air wizard by default), or an experimental ghostly twin of your character
- He only appears on a walkable tile next to you, and only you can see him
- Right-click his tile to Talk-to, Examine or Dismiss him
- Say "take me to Lumbridge" and he shows you the way: with the [Shortest Path](https://github.com/Skretzo/shortest-path) plugin installed he hands it the destination for a full route (teleports included), otherwise he places an arrow on your minimap. Say "stop" to clear it.

## Wiki knowledge

Sage Aldric answers from `src/main/resources/com/sagemode/knowledge.json.gz`, built from the
[Old School RuneScape Wiki](https://oldschool.runescape.wiki/) by `tools/wiki-builder`.
Wiki content is licensed [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/).

To build or refresh it (needs Python 3), from the repository root:

```
py -m pip install -r tools/wiki-builder/requirements.txt
py tools/wiki-builder/build_knowledge.py --limit 50   # quick test run
py tools/wiki-builder/build_knowledge.py              # full build
```

The first full build takes a while, since it waits between requests to be gentle on the wiki.
Downloads are cached in `tools/wiki-builder/.cache`, so later builds are fast. Use `--refresh`
after a game update to fetch fresh pages.
