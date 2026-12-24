package com.sagemode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sage Aldric's offline knowledge: entries built from the OSRS Wiki by tools/wiki-builder,
 * plus a search engine that matches a question to an entry and words an answer.
 */
class SageKnowledge
{
	/** One wiki page. Field names match the compact keys in knowledge.json.gz. */
	static class Entry
	{
		String t;                // title
		String k;                // kind: quest, npc, monster, item, place
		List<String> a;          // nicknames (from wiki redirects)
		String s;                // short summary
		Map<String, String> f;   // infobox / quest fields
		List<String> d;          // "dropped by" sources, for items
		List<int[]> p;           // map coordinates: [x, y, plane]
		String x;                // more of the page's text, for full-text search
		List<String> q;          // quests needed to get in or fight here (places, monsters)
		List<Area> sp;           // monsters: every area it lives in
		boolean en;              // "p" is the entrance, because the spot itself has no walkable route
		boolean np;              // no route can be drawn to it at all
		Gear eq;                 // items: what wearing it gives
		List<Recipe> r;          // items: how it's made
		List<String> sb;         // items: shops that sell it
		List<String> rw;         // quests: rewards
		String hint;             // not in the file: what to bring to get in, worked out when navigating
		boolean qo;              // monsters: only appears during a quest
		List<List<String>> dt;   // monsters: drop table rows [item, rarity, quantity, "m" if members-only]

		String field(String name)
		{
			return f == null ? null : f.get(name);
		}
	}

	/** A passage found by full-text search. */
	static class Passage
	{
		final Entry entry;
		final String text;

		Passage(Entry entry, String text)
		{
			this.entry = entry;
			this.text = text;
		}
	}

	/** Bonuses for wearing an item, in the order stab, slash, crush, magic, ranged (attack then defence), strength, ranged strength, magic damage, prayer. */
	static class Gear
	{
		String sl;                // slot, e.g. "weapon", "2h", "body"
		List<Integer> b;
		int sp;                   // ticks per attack; 0 if it isn't a weapon
		String cs;                // combat style, e.g. "slash sword"
		Map<String, Integer> rq;  // levels needed
	}

	static class Recipe
	{
		Map<String, Integer> s;   // skill levels
		double xp;
		List<List<Object>> m;     // [material, amount]
		int n;                    // how many it makes; 0 means one
		String tl;                // tools
		String at;                // where, e.g. "Furnace"
		boolean mem;
	}

	/** One area a monster lives in. */
	static class Area
	{
		String n;        // name
		boolean m;       // members-only area
		List<int[]> p;   // a few map coordinates
	}

	static class Data
	{
		Map<String, Object> meta;
		List<Entry> entries;
		List<MoneyGuide> money;        // from the wiki's money making guides
		Map<String, List<List<Object>>> near; // "bank" -> [x, y, plane, "where"], for finding the nearest
		List<TrainingGuide> training;  // from the wiki's free-to-play and pay-to-play training guides
	}

	/** One method from the wiki's money making guide: what it needs and what it makes in an hour. */
	static class MoneyGuide
	{
		String t;                    // activity, e.g. "Killing hill giants"
		String page;                 // wiki page title
		boolean m;                   // members only
		boolean w;                   // involves the Wilderness
		String c;                    // category, e.g. "Combat", "Skilling"
		String i;                    // intensity
		Map<String, Integer> skills; // skill requirements
		List<String> quests;         // quest requirements
		String items;
		String other;
		String where;
		String s;                    // short description
		List<String> links;          // pages the guide links to (places, monsters)
		List<List<Object>> in;       // [item, amount per hour, own value if not a Grand Exchange price]
		List<List<Object>> out;      // [item, amount per hour, own value if not a Grand Exchange price]
	}

	/** A wiki training guide for one skill, split into level ranges. */
	static class TrainingGuide
	{
		String t;            // page title
		String skill;        // e.g. "Fishing", "Melee"
		boolean m;           // the pay-to-play guide
		List<GuideStep> steps;
	}

	static class GuideStep
	{
		int from;
		int to;
		String h;            // heading, e.g. "Levels 20-40: Fly fishing"
		String s;            // what the guide says
		List<String> links;
	}

	/** The result of a search: the best entry (if good enough) and close alternatives. */
	static class Match
	{
		final Entry entry;          // null if nothing was good enough
		final List<Entry> others;   // runners-up, for "did you mean"

		Match(Entry entry, List<Entry> others)
		{
			this.entry = entry;
			this.others = others;
		}
	}

	/** Words that carry no meaning on their own. */
	static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList((
		"a an the is are was were be been of to in on at for and or but what whats where wheres who whos how "
			+ "do does did i me my mine you your can could would should will tell about find get it its this that "
			+ "there please sage which with from any some am im give show know let lets us we our ok okay so just "
			+ "really very much more one he she they them his her their").split(" ")));

	/** Words that describe what the player wants, not which thing they mean. Ignored when matching names. */
	private static final Set<String> INTENT_WORDS = new HashSet<>(Arrays.asList((
		"start begin started quest miniquest drop dropped obtain source requirement req need needed required "
			+ "bring item supply location located found kill monster npc info information level guide explain "
			+ "help where get got go place member members tradeable tradable trade weight weigh heavy combat "
			+ "hitpoint health aggressive aggro style examine difficulty difficult hard long length recommended "
			+ "worth price cost value much strong look description f2p p2p free spawn live tell more detail "
			+ "lvl cb hp weak weakness about whats").split(" ")));

	private static final Pattern WHERE = Pattern.compile("\\b(where|wheres|location|located|find|found|get to|go to)\\b");
	private static final Pattern DROPS = Pattern.compile("\\b(drop|drops|dropped|obtain|get|got|source|sources)\\b");
	private static final Pattern START = Pattern.compile("\\b(start|starts|begin|begins|started)\\b");
	private static final Pattern REQS = Pattern.compile("\\b(req|reqs|requirement|requirements|need|needs|required)\\b");
	private static final Pattern ITEMS = Pattern.compile("\\b(items|bring|supplies)\\b");

	private static final double CONFIDENT = 65;   // score needed to answer
	private static final double SUGGEST = 25;     // score needed to be offered as "did you mean"

	private final List<Entry> entries;
	private final Map<String, List<List<Object>>> facilities;
	private final Map<String, List<Entry>> byName = new HashMap<>(); // titles and nicknames, singular
	private volatile LanguageModel language;
	private final List<MoneyGuide> moneyGuides;
	private final List<TrainingGuide> trainingGuides;
	private final List<String[]> names = new ArrayList<>();                 // normalised title + nicknames
	private final List<List<Set<String>>> nameTokenSets = new ArrayList<>(); // content words of each name
	private final Map<String, List<Integer>> tokenIndex = new HashMap<>();  // word -> entries with it in a name
	private final String source;
	private final Map<String, Entry> byTitle = new HashMap<>();
	private final Map<String, int[]> textIndex = new HashMap<>(); // word -> entries whose text contains it
	private final Map<String, List<String[]>> dropsByMonster = new HashMap<>(); // monster -> [item, rarity]

	SageKnowledge(Data data)
	{
		this.facilities = data == null || data.near == null ? Collections.emptyMap() : data.near;
		this.moneyGuides = data == null || data.money == null ? Collections.emptyList() : data.money;
		this.trainingGuides = data == null || data.training == null ? Collections.emptyList() : data.training;
		this.entries = data == null || data.entries == null ? Collections.emptyList() : data.entries;
		Object src = data == null || data.meta == null ? null : data.meta.get("source");
		this.source = src == null ? "OSRS Wiki" : src.toString();

		for (int i = 0; i < entries.size(); i++)
		{
			Entry e = entries.get(i);
			if (e.t != null)
			{
				byTitle.putIfAbsent(e.t.toLowerCase(Locale.ROOT), e);
			}
			List<String> list = new ArrayList<>();
			list.add(normalize(e.t));
			if (e.a != null)
			{
				for (String alias : e.a)
				{
					list.add(normalize(alias));
				}
			}
			names.add(list.toArray(new String[0]));
			for (String n : list)
			{
				byName.computeIfAbsent(singular(n), x -> new ArrayList<>(1)).add(e);
			}

			List<Set<String>> sets = new ArrayList<>();
			Set<String> indexed = new HashSet<>();
			for (String n : list)
			{
				Set<String> set = new LinkedHashSet<>(tokens(n));
				if (!set.isEmpty())
				{
					sets.add(set);
				}
				for (String token : set)
				{
					if (indexed.add(token))
					{
						tokenIndex.computeIfAbsent(token, x -> new ArrayList<>()).add(i);
					}
				}
			}
			nameTokenSets.add(sets);
		}
		buildTextIndex();
		buildDropTables();
	}

	/** Turns the items' "dropped by" lists back into a drop table per monster. */
	private void buildDropTables()
	{
		Pattern source = Pattern.compile("^(.*?)\\s*(?:\\((.*)\\))?$");
		for (Entry e : entries)
		{
			if (e.d == null)
			{
				continue;
			}
			for (String d : e.d)
			{
				java.util.regex.Matcher m = source.matcher(d);
				if (m.matches())
				{
					dropsByMonster.computeIfAbsent(m.group(1).toLowerCase(Locale.ROOT), k -> new ArrayList<>())
						.add(new String[]{e.t, m.group(2) == null ? "" : m.group(2)});
				}
			}
		}
	}

	/** The monster's drops as [item title, rarity] pairs, e.g. ["Dragon bones", "Always"]. */
	/** Lets the scrolls tell everyday English words from names. Optional. */
	void setLanguage(LanguageModel language)
	{
		this.language = language;
	}

	private static String singular(String name)
	{
		int space = name.lastIndexOf(' ') + 1;
		return name.substring(0, space) + stem(name.substring(space));
	}

	/** The page with exactly this title or nickname, of the wanted sort. Titles beat nicknames. */
	Entry named(String phrase, java.util.function.Predicate<Entry> wanted)
	{
		String key = singular(normalize(phrase));
		Entry nick = null;
		for (Entry e : byName.getOrDefault(key, Collections.emptyList()))
		{
			if (wanted.test(e))
			{
				if (singular(normalize(e.t)).equals(key))
				{
					return e;
				}
				nick = nick == null ? e : nick;
			}
		}
		return nick;
	}

	/** Known spots of a facility like "bank" or "altar" as [x, y, plane, where], or null. */
	List<List<Object>> near(String what)
	{
		return facilities.get(what);
	}

	List<MoneyGuide> moneyGuides()
	{
		return moneyGuides;
	}

	/** The training guide for a skill ("Fishing", "Melee"), preferring the free-to-play one on free worlds. */
	TrainingGuide trainingGuide(String skill, boolean members)
	{
		TrainingGuide fallback = null;
		for (TrainingGuide g : trainingGuides)
		{
			if (g.skill != null && g.skill.equalsIgnoreCase(skill) && g.steps != null && !g.steps.isEmpty())
			{
				if (g.m == members)
				{
					return g;
				}
				if (!g.m)
				{
					fallback = g; // the free-to-play guide also works on members worlds
				}
			}
		}
		return members ? fallback : null;
	}

	/** Every monster that drops an item, with the rarity as the wiki writes it. */
	Map<Entry, String> droppers(String item)
	{
		Map<Entry, String> out = new java.util.LinkedHashMap<>();
		for (Entry e : entries)
		{
			if (e.dt == null || !"monster".equals(e.k))
			{
				continue;
			}
			for (List<String> row : e.dt)
			{
				if (row.size() >= 2 && row.get(0).equalsIgnoreCase(item))
				{
					String old = out.get(e);
					if (old == null || chance(row.get(1)) > chance(old))
					{
						out.put(e, row.get(1) == null ? "" : row.get(1));
					}
				}
			}
		}
		return out;
	}

	/** A monster's drops as [item, rarity] (plus quantity and "m" for members-only when the file has them). */
	List<String[]> dropsOf(String monster)
	{
		Entry e = byTitle.get(monster.toLowerCase(Locale.ROOT));
		if (e != null && e.dt != null && !e.dt.isEmpty())
		{
			List<String[]> rows = new ArrayList<>();
			for (List<String> row : e.dt)
			{
				if (row.size() >= 2)
				{
					rows.add(row.toArray(new String[0]));
				}
			}
			return rows;
		}
		return dropsByMonster.getOrDefault(monster.toLowerCase(Locale.ROOT), Collections.emptyList());
	}

	/** Average amount from the wiki's quantity text: "15" -> 15, "5-14" -> 9.5, "1,3" -> 2. 1 if unknown. */
	static double quantity(String text)
	{
		if (text == null)
		{
			return 1;
		}
		java.util.regex.Matcher m = Pattern.compile("\\d+").matcher(text.replaceAll("(\\d),(\\d{3})", "$1$2").replace("\u2013", "-"));
		double sum = 0;
		int count = 0;
		while (m.find() && count < 2)
		{
			sum += Double.parseDouble(m.group());
			count++;
		}
		return count == 0 ? 1 : sum / count;
	}

	/** Chance of a drop from its rarity text: "Always" = 1, "1/128", "3/128", or the wiki's rarity words. */
	static double chance(String rarity)
	{
		if (rarity == null)
		{
			return 0;
		}
		String r = rarity.trim().toLowerCase(Locale.ROOT).replace(",", "");
		java.util.regex.Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*/\\s*(\\d+(?:\\.\\d+)?)").matcher(r);
		if (m.find())
		{
			double b = Double.parseDouble(m.group(2));
			return b == 0 ? 0 : Math.min(1, Double.parseDouble(m.group(1)) / b);
		}
		if (r.startsWith("always"))
		{
			return 1;
		}
		if (r.startsWith("very rare"))
		{
			return 1.0 / 1024;
		}
		if (r.startsWith("rare"))
		{
			return 1.0 / 256;
		}
		if (r.startsWith("uncommon"))
		{
			return 1.0 / 64;
		}
		if (r.startsWith("common"))
		{
			return 1.0 / 16;
		}
		return 0;
	}

	/** Indexes every word of each entry's summary and extra text, for full-text search. */
	private void buildTextIndex()
	{
		Map<String, List<Integer>> postings = new HashMap<>();
		for (int i = 0; i < entries.size(); i++)
		{
			Entry e = entries.get(i);
			String all = (e.s == null ? "" : e.s) + " " + (e.x == null ? "" : e.x);
			if (all.isBlank())
			{
				continue;
			}
			for (String token : new HashSet<>(tokens(normalize(all))))
			{
				postings.computeIfAbsent(token, k -> new ArrayList<>()).add(i);
			}
		}
		for (Map.Entry<String, List<Integer>> e : postings.entrySet())
		{
			List<Integer> list = e.getValue();
			int[] ids = new int[list.size()];
			for (int j = 0; j < ids.length; j++)
			{
				ids[j] = list.get(j);
			}
			textIndex.put(e.getKey(), ids);
		}
	}

	/**
	 * Searches the text of every page for the question's words and returns the best passage,
	 * or null if nothing matches well. Rare words count for more than common ones.
	 */
	Passage searchText(String question)
	{
		Set<String> words = new LinkedHashSet<>();
		for (String t : tokens(normalize(question)))
		{
			if (!INTENT_WORDS.contains(t) && t.length() > 2 && textIndex.containsKey(t))
			{
				words.add(t);
			}
		}
		if (words.isEmpty())
		{
			return null;
		}

		int total = Math.max(1, entries.size());
		Map<Integer, Double> score = new HashMap<>();
		Map<Integer, Integer> hits = new HashMap<>();
		for (String w : words)
		{
			int[] ids = textIndex.get(w);
			double idf = Math.log(1 + (double) total / ids.length);
			for (int id : ids)
			{
				score.merge(id, idf, Double::sum);
				hits.merge(id, 1, Integer::sum);
			}
		}

		int need = words.size() >= 2 ? 2 : 1;
		int best = -1;
		double bestValue = 0;
		for (Map.Entry<Integer, Double> e : score.entrySet())
		{
			int id = e.getKey();
			if (hits.get(id) < need)
			{
				continue;
			}
			// a question word in the page's name is a strong sign the page is about it
			double value = e.getValue() + bonusFor(id, words);
			if (best < 0 || value > bestValue)
			{
				best = id;
				bestValue = value;
			}
		}
		if (best < 0)
		{
			return null;
		}
		// With a single word, only answer if it's fairly rare (so "sword" alone doesn't pick a random page)
		if (need == 1 && textIndex.get(words.iterator().next()).length > 60)
		{
			return null;
		}

		Entry e = entries.get(best);
		return new Passage(e, bestSentences(e, words));
	}

	private double bonusFor(int id, Set<String> words)
	{
		double bonus = 0;
		for (String w : words)
		{
			for (Set<String> nameSet : nameTokenSets.get(id))
			{
				if (nameSet.contains(w))
				{
					bonus += 2;
					break;
				}
			}
		}
		return bonus;
	}

	/** The one or two sentences of an entry that contain the most of the question's words. */
	private static String bestSentences(Entry e, Set<String> words)
	{
		// The extra text usually starts with the summary, so don't count it twice
		String all = e.x != null && e.s != null && e.x.startsWith(e.s) ? e.x
			: ((e.s == null ? "" : e.s) + " " + (e.x == null ? "" : e.x)).trim();
		String[] sentences = all.split("(?<=[.!?])\\s+");
		int bestIndex = 0;
		int bestCount = -1;
		for (int i = 0; i < sentences.length; i++)
		{
			Set<String> inSentence = new HashSet<>(tokens(normalize(sentences[i])));
			int count = 0;
			for (String w : words)
			{
				if (inSentence.contains(w))
				{
					count++;
				}
			}
			if (count > bestCount)
			{
				bestCount = count;
				bestIndex = i;
			}
		}
		String out = sentences[bestIndex];
		if (out.length() < 120 && bestIndex + 1 < sentences.length)
		{
			out += " " + sentences[bestIndex + 1];
		}
		return out;
	}

	/** The town, dungeon or guild closest to a map point, if one is within about 120 tiles. */
	String nearestPlace(int[] point)
	{
		if (point == null || point.length < 2)
		{
			return null;
		}
		int plane = point.length > 2 ? point[2] : 0;
		String best = null;
		int bestDistance = 120;
		for (Entry e : entries)
		{
			if (!"place".equals(e.k) || e.p == null)
			{
				continue;
			}
			for (int[] q : e.p)
			{
				if ((q.length > 2 ? q[2] : 0) != plane)
				{
					continue;
				}
				int d = Math.max(Math.abs(q[0] - point[0]), Math.abs(q[1] - point[1]));
				if (d < bestDistance)
				{
					bestDistance = d;
					best = e.t;
				}
			}
		}
		return best;
	}

	/** Looks up an entry by its exact title (case doesn't matter). */
	Entry byTitle(String title)
	{
		return title == null ? null : byTitle.get(title.toLowerCase(Locale.ROOT));
	}

	List<Entry> entries()
	{
		return entries;
	}

	int size()
	{
		return entries.size();
	}

	String source()
	{
		return source;
	}

	// ---------------------------------------------------------------- Text helpers

	static String normalize(String s)
	{
		return s.toLowerCase(Locale.ROOT)
			.replace("'", "")
			.replace("\u2019", "")
			.replaceAll("[^a-z0-9 ]", " ")
			.replaceAll("\\s+", " ")
			.trim();
	}

	static List<String> tokens(String normalized)
	{
		List<String> out = new ArrayList<>();
		for (String w : normalized.split(" "))
		{
			if (w.isEmpty() || STOP_WORDS.contains(w))
			{
				continue;
			}
			out.add(stem(w));
		}
		return out;
	}

	/** Very small plural handling: "demons" -> "demon", "souls" -> "soul", but keep "boss", "glass". */
	private static String stem(String w)
	{
		if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss"))
		{
			return w.substring(0, w.length() - 1);
		}
		return w;
	}

	/** Allows one typo in longer words: "abysal" finds "abyssal". */
	static boolean closeEnough(String a, String b)
	{
		if (a.equals(b))
		{
			return true;
		}
		if (a.length() < 5 || b.length() < 5 || Math.abs(a.length() - b.length()) > 1)
		{
			return false;
		}
		int i = 0;
		int j = 0;
		int edits = 0;
		while (i < a.length() && j < b.length())
		{
			if (a.charAt(i) == b.charAt(j))
			{
				i++;
				j++;
				continue;
			}
			if (++edits > 1)
			{
				return false;
			}
			if (a.length() > b.length())
			{
				i++;
			}
			else if (a.length() < b.length())
			{
				j++;
			}
			else
			{
				i++;
				j++;
			}
		}
		return edits + (a.length() - i) + (b.length() - j) <= 1;
	}

	// ---------------------------------------------------------------- Search

	/** True if the word (lower case) is part of any page title or nickname, like "slayer" in "Slayer Tower". */
	boolean isNameWord(String word)
	{
		return tokenIndex.containsKey(stem(word));
	}

	/** Finds the entry the question is about, or close alternatives if nothing fits well. */
	Match find(String question)
	{
		String q = " " + normalize(question) + " ";

		// The meaningful words of the question, minus words that only say what the player wants
		Set<String> qTokens = new LinkedHashSet<>();
		for (String t : tokens(q.trim()))
		{
			if (!INTENT_WORDS.contains(t))
			{
				qTokens.add(t);
			}
		}

		Map<Integer, Double> scores = new HashMap<>();

		// 1. A whole name or nickname written in the question is the strongest sign
		for (int i = 0; i < entries.size(); i++)
		{
			for (String n : names.get(i))
			{
				if (n.length() > 1 && !STOP_WORDS.contains(n) && !INTENT_WORDS.contains(n) && q.contains(" " + n + " "))
				{
					// "up" is a nickname for Underground Pass, but not in "how do I level up my mining"
					boolean title = n.equals(names.get(i)[0]);
					boolean everyday = n.indexOf(' ') < 0 && qTokens.size() > 1 && (title ? isVeryCommon(n, 1200) : isVeryCommon(n, 9000) || n.length() < 4);
					String kind = entries.get(i).k;
					if (("topic".equals(kind) || "object".equals(kind)) && !tokens(n).containsAll(qTokens))
					{
						// "Slayer" explains the skill, but "is dragon slayer hard" is about something else
						scores.merge(i, SUGGEST, Math::max);
					}
					else if (!everyday)
					{
						scores.merge(i, 100.0 + n.length(), Math::max);
					}
				}
			}
		}

		// 2. Otherwise, how much of the name and how much of the question overlap
		if (!qTokens.isEmpty())
		{
			Map<String, List<String>> expanded = new HashMap<>(); // question word -> index words it matches
			for (String qt : qTokens)
			{
				List<String> matches = new ArrayList<>();
				if (tokenIndex.containsKey(qt))
				{
					matches.add(qt);
				}
				else if (qt.length() >= 5 && !isVeryCommon(qt, 15000)) // a real word isn't a typo
				{
					for (String key : tokenIndex.keySet())
					{
						if (closeEnough(qt, key))
						{
							matches.add(key);
						}
					}
				}
				expanded.put(qt, matches);
			}

			Set<Integer> candidates = new HashSet<>();
			for (List<String> keys : expanded.values())
			{
				for (String key : keys)
				{
					candidates.addAll(tokenIndex.get(key));
				}
			}

			for (int i : candidates)
			{
				for (Set<String> nameSet : nameTokenSets.get(i))
				{
					int matched = 0;
					for (String qt : qTokens)
					{
						for (String key : expanded.get(qt))
						{
							if (nameSet.contains(key))
							{
								matched++;
								break;
							}
						}
					}
					if (matched == 0)
					{
						continue;
					}
					double nameCoverage = (double) matched / nameSet.size();
					double questionCoverage = (double) matched / qTokens.size();
					double score = 60 * nameCoverage + 40 * questionCoverage;
					if (nameCoverage < 0.6)
					{
						// Only part of the name was mentioned ("soul" for "A Soul's Bane"): suggest, don't answer
						score = Math.min(score, CONFIDENT - 1);
					}
					if (questionCoverage < 0.67)
					{
						boolean onlyEveryday = true;
						for (String qt : qTokens)
						{
							onlyEveryday &= !nameSet.contains(qt) || isVeryCommon(qt, 3000);
						}
						if (onlyEveryday)
						{
							score = Math.min(score, SUGGEST); // "thing" in "the best thing to buy" isn't a name
						}
					}
					if (questionCoverage < 1 && ("topic".equals(entries.get(i).k) || "object".equals(entries.get(i).k)))
					{
						score = Math.min(score, SUGGEST);
					}
					scores.merge(i, score, Math::max);
				}
			}
		}

		List<Integer> ranked = new ArrayList<>(scores.keySet());
		ranked.sort((x, y) ->
		{
			int byScore = Double.compare(scores.get(y), scores.get(x));
			return byScore != 0 ? byScore : Integer.compare(entries.get(x).t.length(), entries.get(y).t.length());
		});

		Entry best = null;
		List<Entry> others = new ArrayList<>();
		for (int i : ranked)
		{
			double score = scores.get(i);
			if (best == null && score >= CONFIDENT)
			{
				best = entries.get(i);
			}
			else if (score >= SUGGEST && others.size() < 3)
			{
				others.add(entries.get(i));
			}
		}
		if (best == null && !others.isEmpty() && !worthSuggesting(others.get(0), qTokens))
		{
			others.clear(); // better to admit not knowing than to offer three random pages
		}
		return new Match(best, others);
	}

	/** Suggestions should share most of the question's words, or a distinctive one. */
	private boolean worthSuggesting(Entry e, Set<String> question)
	{
		int shared = 0;
		boolean distinctive = false;
		Set<String> name = new HashSet<>(tokens(normalize(e.t)));
		if (e.a != null)
		{
			e.a.forEach(a -> name.addAll(tokens(normalize(a))));
		}
		for (String q : question)
		{
			for (String n : name)
			{
				if (n.equals(q) || q.length() >= 6 && !isVeryCommon(q, 15000) && closeEnough(q, n))
				{
					shared++;
					distinctive |= !isVeryCommon(q, 6000);
					break;
				}
			}
		}
		return distinctive || shared * 2 > question.size();
	}

	private boolean isVeryCommon(String word, int rank)
	{
		LanguageModel l = language;
		return l != null && l.rank(word) < rank;
	}

	// ---------------------------------------------------------------- Answers

	/** Words an answer about the given entry, shaped by what the question asks. */
	static String answerAbout(Entry e, String question)
	{
		String q = normalize(question);
		String kind = e.k == null ? "" : e.k;

		if (kind.equals("item") && DROPS.matcher(q).find() && e.d != null && !e.d.isEmpty())
		{
			return e.t + ": dropped by " + join(e.d, 5) + ".";
		}
		if (kind.equals("quest"))
		{
			if (START.matcher(q).find() && e.field("start") != null)
			{
				return "To start " + e.t + ": " + e.field("start");
			}
			if (ITEMS.matcher(q).find() && e.field("items") != null)
			{
				return "For " + e.t + ", bring: " + e.field("items");
			}
			if (REQS.matcher(q).find())
			{
				String reqs = e.field("requirements");
				return reqs == null ? e.t + " has no quest or skill requirements." : e.t + " requires: " + reqs;
			}
		}
		if (WHERE.matcher(q).find())
		{
			String location = e.field("location");
			if (location != null)
			{
				return e.t + ": " + location;
			}
			if (kind.equals("quest") && e.field("start") != null)
			{
				return "To start " + e.t + ": " + e.field("start");
			}
			if (kind.equals("item") && e.d != null && !e.d.isEmpty())
			{
				return e.t + ": dropped by " + join(e.d, 5) + ".";
			}
		}

		// General answer: the summary plus a few useful facts
		StringBuilder out = new StringBuilder(e.s != null ? e.s : e.t + ".");
		switch (kind)
		{
			case "quest":
				appendFact(out, "Difficulty", e.field("difficulty"));
				appendFact(out, "Length", e.field("length"));
				break;
			case "monster":
				appendFact(out, "Combat level", e.field("combat"));
				appendFact(out, "Slayer level", e.field("slaylvl"));
				break;
			case "npc":
				appendFact(out, "Found at", e.field("location"));
				break;
			case "item":
				if (e.s == null)
				{
					appendFact(out, "Examine", e.field("examine"));
				}
				break;
			default:
				break;
		}
		return out.toString();
	}

	private static void appendFact(StringBuilder out, String label, String value)
	{
		if (value != null && !value.isEmpty())
		{
			out.append(' ').append(label).append(": ").append(value).append('.');
		}
	}

	private static String join(List<String> list, int max)
	{
		List<String> shown = list.subList(0, Math.min(max, list.size()));
		String text = String.join(", ", shown);
		return list.size() > max ? text + " and " + (list.size() - max) + " more" : text;
	}
}
