package com.sagemode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Picks one of several phrasings, so Sage Aldric doesn't sound like a machine repeating itself. It remembers
 * what was said lately and prefers the wording that's least like it, rather than rolling a dice each time.
 */
final class Say
{
	private static final int MEMORY = 80;
	private static final Random RANDOM = new Random();
	private static final Deque<Set<String>> RECENT = new ArrayDeque<>(); // newest first

	private Say()
	{
	}

	static synchronized String pick(String... options)
	{
		List<String> best = new ArrayList<>();
		double lowest = Double.MAX_VALUE;
		for (String option : options)
		{
			double seen = familiarity(option);
			if (seen < lowest - 1e-6)
			{
				lowest = seen;
				best.clear();
			}
			if (seen <= lowest + 1e-6)
			{
				best.add(option);
			}
		}
		String chosen = best.get(RANDOM.nextInt(best.size()));
		RECENT.addFirst(pieces(chosen));
		if (RECENT.size() > MEMORY)
		{
			RECENT.removeLast();
		}
		return chosen;
	}

	/** A random number from 0 up to (not including) the limit. */
	static int number(int limit)
	{
		return RANDOM.nextInt(Math.max(1, limit));
	}

	/** True about this often, from 0 to 1. */
	static boolean chance(double how)
	{
		return RANDOM.nextDouble() < how;
	}

	/** How much of this wording was used lately; more recent counts for more. 0 if it's all new. */
	private static double familiarity(String option)
	{
		Set<String> mine = pieces(option);
		double most = 0;
		int age = 0;
		for (Set<String> said : RECENT)
		{
			int shared = 0;
			for (String piece : mine)
			{
				shared += said.contains(piece) ? 1 : 0;
			}
			double overlap = mine.isEmpty() ? 0 : (double) shared / Math.max(mine.size(), said.size());
			most = Math.max(most, overlap * (1 - 0.9 * age / MEMORY));
			age++;
		}
		return most;
	}

	/** The wording's word pairs, ignoring numbers, so "level 28" and "level 42" count as the same phrase. */
	private static Set<String> pieces(String text)
	{
		Set<String> out = new HashSet<>();
		String before = "^";
		for (String word : text.toLowerCase().split("[^a-z']+"))
		{
			if (!word.isEmpty())
			{
				out.add(before + " " + word);
				before = word;
			}
		}
		if (out.isEmpty() || !text.isEmpty() && !Character.isLetter(text.charAt(text.length() - 1)))
		{
			out.add(before + " $");
		}
		return out;
	}
}
