package com.sagemode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Meaning-based understanding for the offline Sage, using word vectors and synonyms.
 * <ul>
 * <li>Unfamiliar words are swapped for familiar ones with the same meaning ("obtain" -> "get").</li>
 * <li>Whole questions are compared by meaning with example questions, so new phrasings still land on
 * the right answer ("which creatures give dragon bones" ~ "what drops dragon bones").</li>
 * </ul>
 */
class SageMeaning
{
	/** A label (what to do) with the example questions that mean it. */
	static final class Match
	{
		final String label;
		final double score;
		final double margin;   // how far ahead of the next-best different label

		Match(String label, double score, double margin)
		{
			this.label = label;
			this.score = score;
			this.margin = margin;
		}
	}

	/** Words with little meaning of their own, left out when comparing meanings. */
	private static final Set<String> FUNCTION_WORDS = new HashSet<>(Arrays.asList((
		"the a an of to is are was be i me my it its you your do does did can could would should will for in on "
			+ "at and or this that these those there some any am with from by as so just please").split(" ")));

	private static final Set<String> QUESTION_WORDS = new HashSet<>(Arrays.asList(
		"what", "whats", "how", "which", "who", "why", "when", "where", "wheres", "hows"));
	/** Everyday verbs that sit close to almost everything, so they can't carry a match by themselves. */
	private static final Set<String> GENERIC_WORDS = new HashSet<>(Arrays.asList(
		"make", "get", "take", "go", "have", "has", "give", "know", "use", "see", "come", "put", "want", "need",
		"look", "like", "got", "much", "many", "one", "thing", "stuff", "way", "good"));

	/** Words the Sage's patterns already understand; unfamiliar words are swapped for one of these. */
	private static final Set<String> ANCHORS = new HashSet<>(Arrays.asList((
		"get find kill fight buy sell drop drops start begin need bring where location price worth cost train level "
			+ "money make earn quest quests monster monsters item items strong heavy weigh members trade examine look "
			+ "aggressive attack weak hard long recommended requirements take guide show help thanks bye hello joke "
			+ "fact bored tired sad happy stop bank inventory gear wearing name time date weather story xp experience "
			+ "skill boss bosses wilderness gold coins profit loot spawn live teleport rich best good easy fast quick "
			+ "go travel walk carrying worn wearing health").split(" ")));

	/** Synonyms WordNet misses or ranks poorly, in the sense OSRS players mean them. */
	private static final Map<String, String> EXTRA = new LinkedHashMap<>();

	static
	{
		String[][] pairs = {
			{"slay", "kill"}, {"vanquish", "kill"}, {"murder", "kill"}, {"destroy", "kill"}, {"farm", "kill"},
			{"grind", "train"}, {"creature", "monster"}, {"beast", "monster"}, {"enemy", "monster"}, {"foe", "monster"},
			{"mob", "monster"}, {"mobs", "monster"}, {"npcs", "monster"}, {"cash", "money"}, {"dosh", "money"},
			{"wealth", "money"}, {"funds", "money"}, {"riches", "money"}, {"obtain", "get"}, {"acquire", "get"},
			{"purchase", "buy"}, {"value", "worth"}, {"locate", "find"}, {"journey", "travel"}, {"commence", "start"},
			{"wear", "wearing"}, {"armour", "gear"}, {"armor", "gear"}, {"equipment", "gear"}, {"backpack", "inventory"},
			{"bag", "inventory"}, {"tough", "strong"}, {"powerful", "strong"}, {"dangerous", "strong"}, {"mighty", "strong"}, {"hardy", "strong"},
			{"weighty", "heavy"}, {"lengthy", "long"}, {"sellable", "trade"}, {"tradable", "tradeable"}};
		for (String[] p : pairs)
		{
			EXTRA.put(p[0], p[1]);
		}
	}

	/** Things outside Gielinor the Sage politely won't answer, so they aren't mistaken for game questions. */
	private static final String[] OFF_TOPIC = {
		"what is the capital of france", "solve this math problem", "help with my homework", "write my essay",
		"who won the election", "who is the president", "how do i cook pasta", "what movie should i watch",
		"recommend a good song", "translate this sentence", "how do i code in python", "investing in the stock market",
		"bitcoin price", "relationship advice", "how do i lose weight", "what is the meaning of life",
		"how far is the moon", "who invented the telephone", "how do i fix my car", "real world news today",
		"how tall is mount everest", "what language do they speak in spain", "write a poem about love"};

	/** Questions the chat already answers well, each with other ways people ask them. */
	private static final Map<String, String[]> INTENTS = new LinkedHashMap<>();
	/** Fact questions about a thing, written without the thing's name. */
	private static final Map<SageChat.Fact, String[]> FACTS = new LinkedHashMap<>();

	static
	{
		INTENTS.put("how do i make money", new String[]{
			"how can i earn money", "ways to get rich", "i need cash", "how to make coins", "best way to earn gold",
			"making a profit", "how do i become wealthy", "im broke", "help me get money", "where can i farm gold",
			"how do i make some coin", "good ways to earn", "how to get gp fast", "i want to be rich"});
		INTENTS.put("what should i kill", new String[]{
			"what monsters should i fight", "what can i attack", "good enemies for my level", "what should i hunt",
			"who should i fight", "what creatures are good to kill", "recommend a monster", "what can i beat",
			"which enemies suit me", "what should i slay", "monsters for my level", "what monster suits my level",
			"good monsters for me", "which monsters fit me", "what should i fight at my level", "best monster to kill"});
		INTENTS.put("what quests can i do", new String[]{
			"which quests am i able to do", "quests available to me", "what adventures can i go on",
			"suggest a quest", "suggest me quests", "any quests for me", "give me a quest", "what quest should i do next", "recommend me a quest"});
		INTENTS.put("what should i train", new String[]{
			"which skill should i level", "what skill needs work", "what should i improve", "what should i level next",
			"my weakest skill", "which stat is lowest"});
		INTENTS.put("how should i train combat", new String[]{
			"how do i get stronger", "how do i level up combat", "where should i level", "how to get better at fighting",
			"how do i improve my stats", "where is a good place to train", "best place to level up",
			"where should i grind combat", "how do i level my attack and strength"});
		INTENTS.put("whats my combat level", new String[]{"how strong am i", "what is my fighting level", "how powerful am i"});
		INTENTS.put("where am i", new String[]{"what is this place", "where are we right now", "what area am i in", "what town is this"});
		INTENTS.put("whats in my bank", new String[]{"show me my bank", "what do i have stored", "list my bank items", "what is in my storage"});
		INTENTS.put("how much is my bank worth", new String[]{"how rich am i", "what is my wealth", "what is my net worth",
			"how much money do i have", "total value of my stuff"});
		INTENTS.put("whats in my inventory", new String[]{"what am i carrying", "what is in my bag", "what do i have on me", "my backpack"});
		INTENTS.put("what am i wearing", new String[]{"what gear do i have on", "show my equipment", "what armor am i using", "my outfit"});
		INTENTS.put("im bored", new String[]{"give me something to do", "entertain me", "any ideas for what to do",
			"what should i do today", "nothing to do", "what can i do now"});
		INTENTS.put("tell me a joke", new String[]{"make me laugh", "say something funny", "know any jokes", "cheer me up"});
		INTENTS.put("fun fact", new String[]{"tell me something interesting", "teach me something", "share a fact", "random trivia"});
		INTENTS.put("help", new String[]{"what can you do", "how does this work", "what can you help with", "what are your abilities"});
		INTENTS.put("who are you", new String[]{"what is your name", "introduce yourself", "tell me about yourself"});
		INTENTS.put("how are you", new String[]{"how is it going", "how are you doing", "how have you been", "are you well", "how is your day",
			"hows your day going"});

		FACTS.put(SageChat.Fact.WHERE, new String[]{"where is", "where can i find", "where does it live", "location of",
			"where is it located", "where are they", "where do they spawn", "where to find", "where does it hang out"});
		FACTS.put(SageChat.Fact.DROPS, new String[]{"what drops", "which monsters drop", "how do i get", "what gives",
			"where does it come from", "what monster gives", "who drops", "how to obtain", "how can i acquire"});
		FACTS.put(SageChat.Fact.START, new String[]{"how do i start", "where does it begin", "how to begin", "starting point"});
		FACTS.put(SageChat.Fact.REQUIREMENTS, new String[]{"what do i need for", "requirements for", "what levels do i need",
			"prerequisites", "what is required"});
		FACTS.put(SageChat.Fact.COMBAT, new String[]{"how strong is", "what level is", "how tough is", "how powerful is",
			"how dangerous is"});
		FACTS.put(SageChat.Fact.EXAMINE, new String[]{"what does it look like", "describe", "appearance of"});
		FACTS.put(SageChat.Fact.MEMBERS, new String[]{"is it members only", "can free players use", "is it free to play",
			"do i need membership"});
		FACTS.put(SageChat.Fact.TRADEABLE, new String[]{"can it be traded", "can i sell it", "is it tradeable"});
		FACTS.put(SageChat.Fact.WEIGHT, new String[]{"how heavy is", "how much does it weigh"});
		FACTS.put(SageChat.Fact.HITPOINTS, new String[]{"how much health does it have", "how many hitpoints", "how much life"});
		FACTS.put(SageChat.Fact.AGGRESSIVE, new String[]{"will it attack me", "is it hostile", "does it attack on sight"});
		FACTS.put(SageChat.Fact.STYLE, new String[]{"how does it fight", "what does it attack with", "what is it weak against",
			"what style does it use"});
		FACTS.put(SageChat.Fact.LENGTH, new String[]{"how long does it take", "how long is"});
		FACTS.put(SageChat.Fact.DIFFICULTY, new String[]{"how hard is", "is it difficult", "is it easy"});
		FACTS.put(SageChat.Fact.ITEMS, new String[]{"what should i bring", "what items do i need", "what to pack"});
		FACTS.put(SageChat.Fact.SUMMARY, new String[]{"what is", "tell me about", "who is", "explain", "info on",
			"what do you know about"});
	}

	private final LanguageModel language;
	private final Map<double[], List<String>> exampleWords = new java.util.IdentityHashMap<>();
	private final List<String> intentLabels = new ArrayList<>();
	private final List<double[]> intentMeanings = new ArrayList<>();
	private final List<SageChat.Fact> factLabels = new ArrayList<>();
	private final List<String> offLabels = new ArrayList<>();
	private final List<double[]> offMeanings = new ArrayList<>();
	private final List<double[]> factMeanings = new ArrayList<>();

	SageMeaning(LanguageModel language)
	{
		this.language = language;
		for (Map.Entry<String, String[]> e : INTENTS.entrySet())
		{
			add(intentLabels, intentMeanings, e.getKey(), e.getKey());
			for (String example : e.getValue())
			{
				add(intentLabels, intentMeanings, e.getKey(), example);
			}
		}
		for (String example : OFF_TOPIC)
		{
			add(offLabels, offMeanings, "off topic", example);
		}
		for (Map.Entry<SageChat.Fact, String[]> e : FACTS.entrySet())
		{
			for (String example : e.getValue())
			{
				add(factLabels, factMeanings, e.getKey(), example);
			}
		}
	}

	private <T> void add(List<T> labels, List<double[]> meanings, T label, String example)
	{
		List<String> words = contentWords(example);
		double[] m = language.meaning(words);
		if (m != null)
		{
			labels.add(label);
			meanings.add(m);
			exampleWords.put(m, words);
		}
	}

	LanguageModel language()
	{
		return language;
	}

	static List<String> contentWords(String text)
	{
		List<String> words = new ArrayList<>();
		for (String w : text.toLowerCase().split("\\s+"))
		{
			if (!w.isEmpty() && !FUNCTION_WORDS.contains(w))
			{
				words.add(singular(w));
			}
		}
		return words;
	}

	/** The example question closest in meaning to the text: its canonical question, the score and the margin. */
	Match closestIntent(String text)
	{
		boolean meaningful = false;
		for (String w : contentWords(text))
		{
			meaningful |= !QUESTION_WORDS.contains(w);
		}
		return meaningful ? closest(text, intentLabels, intentMeanings) : null;
	}

	/**
	 * True if the question is closer in meaning to real-world topics (homework, news, cooking dinner)
	 * than to anything the Sage answers about the game.
	 */
	boolean looksOffTopic(String text, double minScore)
	{
		Match off = closest(text, offLabels, offMeanings);
		if (off == null || off.score < minScore)
		{
			return false;
		}
		Match game = closestIntent(text);
		Match fact = closest(text, factLabels, factMeanings);
		double gameScore = Math.max(game == null ? -1 : game.score, fact == null ? -1 : fact.score);
		return off.score > gameScore + 0.03;
	}

	/** The kind of fact the words (with the thing's name removed) ask about. */
	SageChat.Fact closestFact(String words, double minScore)
	{
		Match m = closest(words, factLabels, factMeanings);
		if (m == null || m.score < minScore)
		{
			return null;
		}
		// The match must rest on real words ("fight", "health"), not just "how" or "what"
		List<String> mine = withoutQuestionWords(contentWords(words));
		double support = 0;
		for (int i = 0; i < factLabels.size(); i++)
		{
			if (factLabels.get(i).toString().equals(m.label))
			{
				List<String> theirs = withoutQuestionWords(exampleWords.get(factMeanings.get(i)));
				if (!mine.isEmpty() && !theirs.isEmpty())
				{
					support = Math.max(support, aligned(mine, theirs));
				}
			}
		}
		return support >= 0.6 ? SageChat.Fact.valueOf(m.label) : null;
	}

	/**
	 * Compares the question with every example: half "overall meaning" (average of word vectors) and half
	 * "word by word" (each word paired with its closest word on the other side), so one strong word like
	 * "kill" or "bank" counts for more than the little words around it.
	 */
	private <T> Match closest(String text, List<T> labels, List<double[]> meanings)
	{
		List<String> words = contentWords(text);
		double[] q = language.meaning(words);
		if (q == null)
		{
			return null;
		}
		Map<String, Double> bestPerLabel = new LinkedHashMap<>();
		for (int i = 0; i < labels.size(); i++)
		{
			double overall = LanguageModel.cosine(q, meanings.get(i));
			List<String> other = exampleWords.get(meanings.get(i));
			double s = 0.5 * overall + 0.25 * (aligned(words, other) + aligned(other, words));
			bestPerLabel.merge(labels.get(i).toString(), s, Math::max);
		}
		String best = null;
		double bestScore = -1;
		double second = -1;
		for (Map.Entry<String, Double> e : bestPerLabel.entrySet())
		{
			if (e.getValue() > bestScore)
			{
				second = bestScore;
				bestScore = e.getValue();
				best = e.getKey();
			}
			else if (e.getValue() > second)
			{
				second = e.getValue();
			}
		}
		return best == null ? null : new Match(best, bestScore, bestScore - second);
	}

	private static List<String> withoutQuestionWords(List<String> words)
	{
		List<String> out = new ArrayList<>();
		for (String w : words)
		{
			if (!QUESTION_WORDS.contains(w) && !GENERIC_WORDS.contains(w))
			{
				out.add(w);
			}
		}
		return out;
	}

	/** Average, over the words in a, of how close the nearest word in b is (unknown words count as 0). */
	private double aligned(List<String> a, List<String> b)
	{
		double total = 0;
		int counted = 0;
		for (String x : a)
		{
			if (!language.knows(x))
			{
				continue;
			}
			double best = 0;
			for (String y : b)
			{
				Double sim = x.equals(y) ? Double.valueOf(1.0) : language.similarity(x, y);
				if (sim != null && sim > best)
				{
					best = sim;
				}
			}
			total += best;
			counted++;
		}
		return counted == 0 ? 0 : total / counted;
	}

	/**
	 * Swaps unfamiliar words for familiar ones with the same meaning, e.g. "obtain" -> "get",
	 * "creatures" -> "monster". Words that are part of a known name (like "Slayer Tower") are kept.
	 */
	String familiarWords(String text, Set<String> keep)
	{
		StringBuilder out = new StringBuilder();
		for (String word : text.split(" "))
		{
			String replacement = word;
			if (!word.isEmpty() && !ANCHORS.contains(word) && !FUNCTION_WORDS.contains(word) && !keep.contains(word)
				&& !keep.contains(singular(word)) && !word.matches("\\d+"))
			{
				String found = EXTRA.containsKey(word) ? EXTRA.get(word) : bestAnchor(word);
				if (found == null && !singular(word).equals(word))
				{
					String one = singular(word);
					found = EXTRA.containsKey(one) ? EXTRA.get(one) : bestAnchor(one);
				}
				if (found != null)
				{
					replacement = found;
				}
			}
			if (out.length() > 0)
			{
				out.append(' ');
			}
			out.append(replacement);
		}
		return out.toString();
	}

	/** A familiar word that's a synonym of this one (most similar first), or null. */
	private String bestAnchor(String word)
	{
		String best = null;
		double bestScore = -1;
		for (String synonym : language.synonymsOf(word))
		{
			if (ANCHORS.contains(synonym))
			{
				Double s = language.similarity(word, synonym);
				double score = s == null ? 0 : s;
				if (score > bestScore)
				{
					bestScore = score;
					best = synonym;
				}
			}
		}
		return best;
	}

	private static String singular(String w)
	{
		return w.length() > 3 && w.endsWith("s") && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w;
	}
}
