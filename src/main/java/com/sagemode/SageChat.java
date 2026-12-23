package com.sagemode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sage Aldric's conversation layer. It cleans up how players type (slang, shorthand, filler),
 * handles small talk, trolls and scam lines, remembers the last topic for follow-up questions,
 * and passes real questions to {@link SageKnowledge}.
 */
class SageChat
{
	/** Shorthand and slang rewritten word by word before anything else. */
	private static final Map<String, String> SLANG = new HashMap<>();
	/** Filler and intensifiers that add tone but no meaning. */
	private static final List<String> FILLER = new ArrayList<>();

	static
	{
		String[][] pairs = {
			// texting shorthand
			{"u", "you"}, {"ur", "your"}, {"r", "are"}, {"pls", "please"}, {"plz", "please"}, {"wat", "what"},
			{"wut", "what"}, {"wht", "what"}, {"wher", "where"}, {"whr", "where"}, {"hw", "how"}, {"hows", "how is"},
			{"ty", "thanks"}, {"thx", "thanks"}, {"tyty", "thanks"}, {"tysm", "thanks"}, {"wdym", "what do you mean"},
			{"idk", "i dont know"}, {"rn", "right now"}, {"cuz", "because"}, {"bc", "because"}, {"k", "ok"},
			{"kk", "ok"}, {"wyd", "what are you doing"}, {"hbu", "how about you"}, {"wbu", "how about you"},
			{"thnx", "thanks"}, {"gn", "good night"}, {"cya", "bye"}, {"ttyl", "bye"},
			// OSRS shorthand
			{"lumby", "lumbridge"}, {"fally", "falador"}, {"wildy", "wilderness"}, {"dbones", "dragon bones"},
			{"rc", "runecraft"}, {"wc", "woodcutting"}, {"fm", "firemaking"}, {"str", "strength"},
			{"def", "defence"}, {"att", "attack"}, {"hp", "hitpoints"}, {"slay", "slayer"}, {"mage", "magic"},
			{"pvm", "monsters"}, {"grats", "gz"}, {"congrats", "gz"}, {"gratz", "gz"},
		};
		for (String[] p : pairs)
		{
			SLANG.put(p[0], p[1]);
		}
		Collections.addAll(FILLER,
			"deadass", "tf", "lowkey", "highkey", "fr", "frfr", "ong", "bruh", "bro", "dude", "fam", "son",
			"literally", "mad", "hella", "wicked", "yo", "like", "um", "uh", "pls", "please");
	}

	private static final Pattern SCAM = Pattern.compile(
		"doubl(e|ing) (my |your |ur )?(money|gp|cash|coins)|free armou?r trim|trimming armou?r|buying gf|drop party"
			+ "|(buy|sell|selling|buying) (gp|gold) for|rwt|real world trad|account shar|share (my|your) (password|account|bank pin)"
			+ "|(give|tell) (me )?(your|my) (password|bank pin)|stake me|lend me");
	private static final Pattern INSULT = Pattern.compile(
		"\\b(stupid|dumb|idiot|trash|noob|useless|suck|sucks|shut up|stfu|ugly|bad bot|worst|garbage|lame|clown)\\b");
	private static final Pattern GREETING = Pattern.compile(
		"^(hi|hello|hey|heya|hiya|howdy|greetings|sup|whats up|whats good|good (morning|afternoon|evening|day))"
			+ "( there)?( (sage|aldric|sage aldric|wizard|old man))?$");
	private static final Pattern GREETING_PREFIX = Pattern.compile(
		"^(hi|hello|hey|heya|hiya|howdy|greetings)( (sage|aldric|sage aldric|wizard))?[ ,]+");
	private static final Pattern HOW_ARE_YOU = Pattern.compile(
		"how are you|how is it going|how you doing|how ya doing|you good|what are you doing|how about you|hows life");
	private static final Pattern WHO_ARE_YOU = Pattern.compile("who are you|what is your name|whats your name|what are you|your name");
	private static final Pattern HELP = Pattern.compile(
		"^(help|commands|what can you do|what do you know|how do (i|you) (use|work)|what can i ask)");
	private static final Pattern THANKS = Pattern.compile("^(thanks|thank you|cheers|appreciate it|much appreciated)");
	private static final Pattern BYE = Pattern.compile("^(bye|goodbye|good night|see you|see ya|later|farewell|peace)( sage| aldric)?$");
	private static final Pattern COMPLIMENT = Pattern.compile(
		"(you are|youre) (cool|great|awesome|the best|smart|wise|amazing|goated)|good (bot|wizard|sage)|love you|nice one");
	private static final Pattern LAUGH = Pattern.compile("^(lol|lmao|lmfao|rofl|xd|ha(ha)+|he(he)+|kek)$");
	private static final Pattern JOKE = Pattern.compile("joke|make me laugh|something funny");
	private static final Pattern YES = Pattern.compile("^(yes|yeah|yep|yea|ya|sure|correct|that one|ok)$");
	private static final Pattern NO = Pattern.compile("^(no|nope|nah|neither|wrong)$");
	private static final Pattern GZ = Pattern.compile("^gz\\b");
	private static final Pattern SIT = Pattern.compile("^sit$");
	private static final Pattern FOLLOW_UP = Pattern.compile("\\b(it|its|there|that|this|he|she|they|him|her|them|one)\\b");

	private static final String[] JOKES = {
		"Why did the goblin refuse the quest? It had no stomach for the Cook's cake.",
		"I asked a cow for directions in Lumbridge. It said 'moo-ve along'.",
		"A skeleton walks into the Wizards' Tower. Nobody notices; he has no body to notice.",
		"How does a dwarf keep his beard tidy? With a mithril comb and a great deal of patience.",
		"I once tried to teleport to Varrock and arrived in Lumbridge. Old habits.",
	};
	private static final String[] INSULT_REPLIES = {
		"I have been called worse by goblins, and they at least smelled honest.",
		"Three hundred years of study, and still the young ones think shouting is wisdom.",
		"Your words bounce off my robes like arrows off a rune platebody.",
		"Mind your tongue, or I'll teleport you to the middle of the Wilderness.",
	};
	private static final String[] UNKNOWN = {
		"Hmm, that is not written in any scroll I carry.",
		"My scrolls are silent on that, traveller.",
		"I've no record of that. Perhaps ask it another way?",
	};

	/** What the Sage says, and whether he should start or stop guiding the player somewhere. */
	static class Reply
	{
		final String text;                 // null when navigate is set; the plugin words that reply
		final SageKnowledge.Entry navigate; // show the way here
		final boolean stopNavigation;

		private Reply(String text, SageKnowledge.Entry navigate, boolean stopNavigation)
		{
			this.text = text;
			this.navigate = navigate;
			this.stopNavigation = stopNavigation;
		}

		static Reply say(String text)
		{
			return new Reply(text, null, false);
		}

		static Reply guideTo(SageKnowledge.Entry entry)
		{
			return new Reply(null, entry, false);
		}

		static Reply stopGuiding()
		{
			return new Reply(null, null, true);
		}
	}

	private static final Pattern NAVIGATE = Pattern.compile(
		"\\b(take me to|take me|show me the way to|show me the way|show the way|guide me to|guide me|lead me to|lead me"
			+ "|navigate to|navigate|path to|directions to|how do i get to|how to get to|bring me to|walk me to)\\b");
	private static final Pattern STOP_NAVIGATION = Pattern.compile(
		"^(stop|cancel|clear( the)? path|stop guiding|stop navigation|never mind|nevermind|im here|i am here)$");

	/** Answers that need the player's account or live game data. Supplied by the plugin. */
	interface Toolbox
	{
		String questReadiness(SageKnowledge.Entry quest);

		String doableQuests();

		String price(String itemName);

		String xpToLevel(String skill, int level);

		String skillLevel(String skill);
	}

	private static final Pattern DOABLE_QUESTS = Pattern.compile(
		"\\b(what|which) quests? (can|could|should) i (do|start)\\b|\\bquests? (i can do|am i ready for|for me)\\b");
	private static final Pattern CAN_I_DO = Pattern.compile(
		"^(?:can|could) i (?:do|start|complete|finish|begin) (.+?)(?: yet| now)?$"
			+ "|^am i ready for (.+)$|^do i (?:have|meet) (?:the )?req\\w* (?:for|to do) (.+)$");
	private static final Pattern XP_WORDS = Pattern.compile("\\b(xp|exp|experience)\\b");
	private static final Pattern LEVEL_THEN_SKILL = Pattern.compile("(?:level |lvl )?(\\d{1,2}) ([a-z]+)");
	private static final Pattern SKILL_THEN_LEVEL = Pattern.compile("([a-z]+) (?:level |lvl )?(\\d{1,2})\\b");
	private static final Pattern MY_LEVEL = Pattern.compile(
		"whats? (?:level|lvl) is my ([a-z]+)|whats? (?:is )?my ([a-z]+) (?:level|lvl)|^my ([a-z]+) (?:level|lvl)$");
	private static final Pattern PRICE_WORDS = Pattern.compile("\\b(price|worth|cost|costs|value|how much is|how much are|sell for|go for)\\b");
	private static final Pattern PRICE_FILLER = Pattern.compile(
		"\\b(how much|is|are|does|do|a|an|the|worth|cost|costs|price|prices|of|value|whats|ge|grand exchange|go for|sell for|on|it|currently)\\b");

	private Toolbox toolbox;
	private final Random random = new Random();

	void setToolbox(Toolbox toolbox)
	{
		this.toolbox = toolbox;
	}

	private SageKnowledge.Entry lastTopic;               // for "where is it?" follow-ups
	private List<SageKnowledge.Entry> pendingChoices = Collections.emptyList(); // after "did you mean"
	private String pendingQuestion;

	/** Forget the conversation, for example after logging out. */
	void reset()
	{
		lastTopic = null;
		pendingChoices = Collections.emptyList();
		pendingQuestion = null;
	}

	/**
	 * Replies to one message. {@code knowledge} may be null if the wiki file is missing or still loading.
	 */
	Reply respond(String message, SageKnowledge knowledge, boolean knowledgeLoading)
	{
		String text = clean(message);
		if (STOP_NAVIGATION.matcher(text).matches())
		{
			return Reply.stopGuiding();
		}
		if (knowledge != null && NAVIGATE.matcher(text).find())
		{
			return guide(text, knowledge);
		}
		return Reply.say(talk(message, knowledge, knowledgeLoading));
	}

	/** "Take me to Lumbridge", "show me the way" (to the last topic). */
	private Reply guide(String text, SageKnowledge knowledge)
	{
		String place = NAVIGATE.matcher(text).replaceAll(" ").trim();
		SageKnowledge.Match match = place.isEmpty() ? null : knowledge.find(place);
		SageKnowledge.Entry target = match == null ? null : match.entry;

		if (target == null && lastTopic != null && (place.isEmpty() || FOLLOW_UP.matcher(place).find()))
		{
			target = lastTopic;
		}
		if (target == null)
		{
			if (match != null && !match.others.isEmpty())
			{
				pendingChoices = Collections.emptyList();
				List<String> titles = new ArrayList<>();
				for (SageKnowledge.Entry e : match.others)
				{
					titles.add(e.t);
				}
				return Reply.say("Which place do you mean? Perhaps " + orList(titles) + "?");
			}
			return Reply.say("Where to, traveller? Try \"take me to Lumbridge\" or \"show me the way to Hans\".");
		}
		lastTopic = target;
		if ((target.p == null || target.p.isEmpty()) && target.d != null)
		{
			// An item: guide to the first monster that drops it and has a known location
			for (String source : target.d)
			{
				String monster = source.replaceAll("\\s*\\(.*\\)$", "");
				SageKnowledge.Entry dropper = knowledge.byTitle(monster);
				if (dropper != null && dropper.p != null && !dropper.p.isEmpty())
				{
					return Reply.guideTo(dropper);
				}
			}
		}
		if (target.p == null || target.p.isEmpty())
		{
			return Reply.say("I know of " + target.t + ", but my scrolls don't say where to find it on the map.");
		}
		return Reply.guideTo(target);
	}

	private String talk(String message, SageKnowledge knowledge, boolean knowledgeLoading)
	{
		String text = clean(message);
		if (text.isEmpty())
		{
			return "Speak up, adventurer! Ask me of places, folk, items, monsters or quests.";
		}

		// Warnings and small talk come first
		if (SCAM.matcher(text).find())
		{
			return "Beware! That sounds like one of the oldest scams in Gielinor. Never trade away your items, "
				+ "gold or password to anyone who promises more in return.";
		}
		if (INSULT.matcher(text).find() && isAimedAtSage(text))
		{
			return pick(INSULT_REPLIES);
		}
		if (GREETING.matcher(text).matches())
		{
			return "Greetings, traveller! Ask me of places, folk, items, monsters or quests.";
		}
		if (HOW_ARE_YOU.matcher(text).find())
		{
			return "Old, but my scrolls are in order. And you? Is there something you wish to know?";
		}
		if (WHO_ARE_YOU.matcher(text).find())
		{
			return "I am Sage Aldric, keeper of the wiki-scrolls. What I have read, I can share. "
				+ "What I have not, I will not pretend to know.";
		}
		if (HELP.matcher(text).find())
		{
			return "Ask me things like: where is Hans? What drops dragon bones? Can I do Dragon Slayer? "
				+ "What quests can I do? How much is a lobster worth? How much xp to 70 cooking? "
				+ "Or say \"take me to Lumbridge\" and I'll show you the way.";
		}
		if (THANKS.matcher(text).find())
		{
			return "You are most welcome. Knowledge shared is knowledge doubled.";
		}
		if (BYE.matcher(text).matches())
		{
			return "Farewell, traveller. Mind the Wilderness.";
		}
		if (COMPLIMENT.matcher(text).find())
		{
			return "Flattery! It has been a century since anyone said something kind to me. Thank you.";
		}
		if (LAUGH.matcher(text).matches())
		{
			return "Heh. Laughter keeps the beard white and the mind sharp.";
		}
		if (JOKE.matcher(text).find())
		{
			return pick(JOKES);
		}
		if (GZ.matcher(text).find())
		{
			return "Gz indeed! Every level is a step toward wisdom.";
		}
		if (SIT.matcher(text).matches())
		{
			return "I have stood for three hundred years. I shall not sit now.";
		}

		// Answering "yes" or "no" after a "did you mean"
		if (!pendingChoices.isEmpty())
		{
			if (YES.matcher(text).matches())
			{
				SageKnowledge.Entry chosen = pendingChoices.get(0);
				String question = pendingQuestion;
				pendingChoices = Collections.emptyList();
				lastTopic = chosen;
				return SageKnowledge.answerAbout(chosen, question);
			}
			if (NO.matcher(text).matches())
			{
				pendingChoices = Collections.emptyList();
				return "Then try asking another way, and I'll search my scrolls again.";
			}
		}

		// Real questions go to the wiki knowledge
		if (knowledge == null)
		{
			return knowledgeLoading
				? "One moment, I'm still unrolling my scrolls. Ask me again shortly."
				: "My scrolls are empty! Build the wiki knowledge file to fill them.";
		}

		text = GREETING_PREFIX.matcher(text).replaceFirst("");

		String fromAccount = accountQuestion(text, knowledge);
		if (fromAccount != null)
		{
			return fromAccount;
		}

		SageKnowledge.Match match = knowledge.find(text);

		if (match.entry != null)
		{
			lastTopic = match.entry;
			pendingChoices = Collections.emptyList();
			return SageKnowledge.answerAbout(match.entry, text);
		}

		// "Where is it?" -> the last thing we talked about
		if (lastTopic != null && FOLLOW_UP.matcher(text).find() && match.others.isEmpty())
		{
			return SageKnowledge.answerAbout(lastTopic, text);
		}

		if (!match.others.isEmpty())
		{
			pendingChoices = match.others;
			pendingQuestion = text;
			List<String> titles = new ArrayList<>();
			for (SageKnowledge.Entry e : match.others)
			{
				titles.add(e.t);
			}
			return "I'm not certain what you mean. Did you mean " + orList(titles) + "?";
		}

		return pick(UNKNOWN);
	}

	/** Questions about the player's own account and live game data. Returns null if it isn't one. */
	private String accountQuestion(String text, SageKnowledge knowledge)
	{
		if (toolbox == null)
		{
			return null;
		}

		// "how much xp to 70 cooking", "xp until cooking 70"
		if (XP_WORDS.matcher(text).find())
		{
			Matcher m = LEVEL_THEN_SKILL.matcher(text);
			while (m.find())
			{
				String answer = toolbox.xpToLevel(m.group(2), Integer.parseInt(m.group(1)));
				if (answer != null)
				{
					return answer;
				}
			}
			m = SKILL_THEN_LEVEL.matcher(text);
			while (m.find())
			{
				String answer = toolbox.xpToLevel(m.group(1), Integer.parseInt(m.group(2)));
				if (answer != null)
				{
					return answer;
				}
			}
		}

		// "what level is my attack"
		Matcher level = MY_LEVEL.matcher(text);
		if (level.find())
		{
			String skill = level.group(1) != null ? level.group(1) : level.group(2) != null ? level.group(2) : level.group(3);
			String answer = toolbox.skillLevel(skill);
			if (answer != null)
			{
				return answer;
			}
		}

		// "what quests can i do"
		if (DOABLE_QUESTS.matcher(text).find())
		{
			String answer = toolbox.doableQuests();
			if (answer != null)
			{
				return answer;
			}
		}

		// "can i do dragon slayer"
		Matcher canDo = CAN_I_DO.matcher(text);
		if (canDo.find())
		{
			String name = canDo.group(1) != null ? canDo.group(1) : canDo.group(2) != null ? canDo.group(2) : canDo.group(3);
			SageKnowledge.Match match = knowledge.find(name);
			if (match.entry != null && "quest".equals(match.entry.k))
			{
				lastTopic = match.entry;
				return toolbox.questReadiness(match.entry);
			}
		}

		// "how much is a dragon bone worth"
		if (PRICE_WORDS.matcher(text).find())
		{
			String item = PRICE_FILLER.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").trim();
			if (item.isEmpty() || FOLLOW_UP.matcher(item).matches())
			{
				if (lastTopic == null || !"item".equals(lastTopic.k))
				{
					return null;
				}
				item = lastTopic.t;
			}
			else
			{
				SageKnowledge.Match match = knowledge.find(item);
				if (match.entry != null && "item".equals(match.entry.k))
				{
					item = match.entry.t;
					lastTopic = match.entry;
				}
			}
			String answer = toolbox.price(item);
			return answer != null ? answer : "I can't find a price for " + item + ".";
		}
		return null;
	}

	/** Lower-cases, rewrites slang and drops filler words. */
	static String clean(String message)
	{
		String normalized = SageKnowledge.normalize(message == null ? "" : message);
		StringBuilder out = new StringBuilder();
		for (String word : normalized.split(" "))
		{
			if (word.isEmpty() || FILLER.contains(word))
			{
				continue;
			}
			// Stretched words: "hellooooo" -> "hello", "whyyyy" -> "why"
			word = word.replaceAll("(.)\\1{2,}", "$1");
			String replacement = SLANG.get(word);
			if (out.length() > 0)
			{
				out.append(' ');
			}
			out.append(replacement != null ? replacement : word);
		}
		return out.toString();
	}

	/** "You're trash" is aimed at the Sage; "is this item trash?" is a real question. */
	private static boolean isAimedAtSage(String text)
	{
		return text.split(" ").length <= 3 || text.matches(".*\\b(you|your|youre|sage|aldric|bot|wizard|old man)\\b.*");
	}

	private String pick(String[] options)
	{
		return options[random.nextInt(options.length)];
	}

	private static String orList(List<String> items)
	{
		if (items.size() == 1)
		{
			return items.get(0);
		}
		return String.join(", ", items.subList(0, items.size() - 1)) + " or " + items.get(items.size() - 1);
	}
}
