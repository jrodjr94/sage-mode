package com.sagemode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sage Aldric's offline knowledge: entries built from the OSRS Wiki by tools/wiki-builder,
 * plus a small search engine that matches a question to the best entry and words an answer.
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

		String field(String name)
		{
			return f == null ? null : f.get(name);
		}
	}

	static class Data
	{
		Map<String, Object> meta;
		List<Entry> entries;
	}

	private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList((
		"a an the is are was were be of to in on at for and or what whats where wheres who whos how do does did "
			+ "i me my you your can could would should tell about find get it its this that there please sage which "
			+ "with from any some am im give show know").split(" ")));

	private static final Pattern WHERE = Pattern.compile("\\b(where|wheres|location|located|find|found|get to|go to)\\b");
	private static final Pattern DROPS = Pattern.compile("\\b(drop|drops|dropped|obtain|get|got|source|sources)\\b");
	private static final Pattern START = Pattern.compile("\\b(start|starts|begin|begins|started)\\b");
	private static final Pattern REQS = Pattern.compile("\\b(req|reqs|requirement|requirements|need|needs|required)\\b");
	private static final Pattern ITEMS = Pattern.compile("\\b(items|bring|supplies)\\b");

	private final List<Entry> entries;
	private final List<String[]> names = new ArrayList<>();            // normalised title + nicknames per entry
	private final Map<String, List<Integer>> nameTokens = new HashMap<>(); // word -> entries whose name has it
	private final String source;

	SageKnowledge(Data data)
	{
		this.entries = data.entries == null ? Collections.emptyList() : data.entries;
		Object src = data.meta == null ? null : data.meta.get("source");
		this.source = src == null ? "OSRS Wiki" : src.toString();

		for (int i = 0; i < entries.size(); i++)
		{
			Entry e = entries.get(i);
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
			Set<String> seen = new HashSet<>();
			for (String n : list)
			{
				for (String token : tokens(n))
				{
					if (seen.add(token))
					{
						nameTokens.computeIfAbsent(token, x -> new ArrayList<>()).add(i);
					}
				}
			}
		}
	}

	int size()
	{
		return entries.size();
	}

	String source()
	{
		return source;
	}

	// ---------------------------------------------------------------- Search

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
			// simple plural handling: "demons" -> "demon", but keep "boss", "glass"
			if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss"))
			{
				w = w.substring(0, w.length() - 1);
			}
			out.add(w);
		}
		return out;
	}

	/** Returns the best-matching entry, or null if nothing matches well enough. */
	Entry find(String question)
	{
		String q = " " + normalize(question) + " ";
		double[] score = new double[entries.size()];

		// Whole names and nicknames mentioned in the question count most
		for (int i = 0; i < entries.size(); i++)
		{
			for (String n : names.get(i))
			{
				if (n.length() > 1 && q.contains(" " + n + " "))
				{
					score[i] = Math.max(score[i], 10 + n.length() / 4.0);
				}
			}
		}

		// Then individual words that appear in a name
		for (String token : new HashSet<>(tokens(q.trim())))
		{
			List<Integer> hits = nameTokens.get(token);
			if (hits == null || hits.size() > 400)
			{
				continue; // too common to tell entries apart
			}
			for (int i : hits)
			{
				score[i] += 4;
			}
		}

		int best = -1;
		for (int i = 0; i < score.length; i++)
		{
			if (score[i] < 4)
			{
				continue;
			}
			if (best < 0 || score[i] > score[best]
				|| (score[i] == score[best] && entries.get(i).t.length() < entries.get(best).t.length()))
			{
				best = i;
			}
		}
		return best < 0 ? null : entries.get(best);
	}

	// ---------------------------------------------------------------- Answers

	/** Words an answer for the question, or returns null if the Sage doesn't know. */
	String answer(String question)
	{
		Entry e = find(question);
		if (e == null)
		{
			return null;
		}
		String q = normalize(question);
		String kind = e.k == null ? "" : e.k;

		if (kind.equals("item") && DROPS.matcher(q).find() && e.d != null && !e.d.isEmpty())
		{
			return e.t + " is dropped by " + join(e.d, 5) + ".";
		}
		if (kind.equals("quest"))
		{
			if (START.matcher(q).find() && e.field("start") != null)
			{
				return e.t + ": " + e.field("start");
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
				return e.t + " starts here: " + e.field("start");
			}
			if (kind.equals("item") && e.d != null && !e.d.isEmpty())
			{
				return e.t + " is dropped by " + join(e.d, 5) + ".";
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
