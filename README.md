# Sage Mode

A RuneLite plugin featuring **Sage Aldric**, a client-side wizard who answers your questions about Gielinor.

- Floating wizard button (hold Alt and drag to move): click to summon Sage Aldric and ask a question, click again to dismiss him
- A hotkey (Alt+S by default) to summon him and ask a question
- Type `::sage` followed by a question in the chatbox (e.g. `::sage where is hans`) to ask without opening the prompt
- Appearance: any NPC's look (the Air wizard by default), or an experimental ghostly twin of your character
- He only appears on a walkable tile next to you, and only you can see him
- Talk to him like a game NPC: his portrait appears in the chatbox, Space (or a click) continues, and you pick from
  options such as "Money makers?", "What should I kill?" or "I have a question..." (turn off "Talk in a dialogue box"
  to type questions and read answers in chat instead)
- Click him to Talk-to; choose what left-click and shift-click do in the settings (Talk-to, Examine or Dismiss)
- Say "take me to Lumbridge" and he shows you the way: with the [Shortest Path](https://github.com/Skretzo/shortest-path) plugin installed he hands it the destination for a full route (teleports included), otherwise he places an arrow on your minimap. Say "stop" to clear it.

## Talking to the Sage

He understands many ways of asking, plus slang, typos, follow-ups ("tell me more", "what about the cook?") and
several questions in one message. Some examples:

- About the world: "where is Hans?", "what drops dragon bones?", "how strong are abyssal demons?", "is the whip tradeable?", "how long is Cook's Assistant?"
- About you: "can I do Dragon Slayer?", "what quests can I do?", "what should I kill?", "what's in my bank?", "how much xp to 70 cooking?"
- Small talk: greetings, jokes, fun facts, the time and date

Money and training advice comes from the wiki's own money making guides and free-to-play / pay-to-play training
guides, filtered to what your levels, quests and world (free or members) allow, and ranked by profit at current prices.
Drop answers leave out members-only monsters and drops when you're on a free world.

When nothing else fits, he searches the text of every page he knows. He sticks to Gielinor: questions about the real
world (homework, news, sums) get a polite, in-character "that's beyond my scrolls".

## Teaching him

After each answer in the dialogue box you can pick "Thanks!" or "That's not what I meant." Those questions and answers,
and any question he couldn't answer, are added to `.runelite/plugin-data/sage-mode/questions.jsonl` on your computer. If you
say it wasn't what you meant, he asks you to put it another way and notes that too. Your player name is left out, and
nothing is sent anywhere. Turn it off with "Keep a question log" in the settings.

`tools/question-tests` holds about 2,500 test questions and how to fix a wrong answer. GitHub runs them, and compiles the
plugin, on every change.

## Word meanings

To understand phrasings he has no rule for ("which creatures give dragon bones?", "how mighty am I?",
"journey to Varrock"), Sage Aldric uses two small files in `src/main/resources/com/sagemode/`:

- `language.bin.gz`: word vectors for 40,000 common English words, from
  [GloVe](https://nlp.stanford.edu/projects/glove/) (Stanford NLP, Public Domain Dedication and License)
- `synonyms.json.gz`: synonyms from [Open English WordNet](https://github.com/globalwordnet/english-wordnet) 2024
  ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)), filtered with the vectors

These only help him understand questions; all his answers still come from the wiki knowledge and your account.
They're already included. To rebuild them (needs only Python 3): `py tools/language-builder/build_language.py`

## Wiki knowledge

Sage Aldric answers from `src/main/resources/com/sagemode/knowledge.json.gz`, built from the
[Old School RuneScape Wiki](https://oldschool.runescape.wiki/) by `tools/wiki-builder`.
Wiki content is licensed [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/).

He also works things out from recipes, shop stock, equipment stats and quest rewards: "which is better, rune platebody or
rune chainbody?", "how do I make a steel bar?", "who sells buckets?", "what weapon should I use?", "nearest bank", "how do I
beat Obor?", "give me a goal". He remembers his recent wording and avoids repeating it, and if you ask about the same thing
again he moves on to parts of the page he hasn't mentioned yet.

Map points are checked against the walkable tiles in the [Shortest Path](https://github.com/Skretzo/shortest-path)
plugin's data (BSD 2-Clause) while building, so routes lead somewhere you can actually walk to.

GitHub rebuilds it automatically (`.github/workflows/build-knowledge.yml`): whenever the builder changes, and once a
week to pick up game updates. A `git pull` is all you need. To build it yourself instead (needs Python 3), from the
repository root:

```
py -m pip install -r tools/wiki-builder/requirements.txt
py tools/wiki-builder/build_knowledge.py --limit 50   # quick test run
py tools/wiki-builder/build_knowledge.py              # full build
```

The first full build takes a while, since it waits between requests to be gentle on the wiki.
Downloads are cached in `tools/wiki-builder/.cache`, so later builds are fast. Use `--refresh`
after a game update to fetch fresh pages.
