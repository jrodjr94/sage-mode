package com.sagemode;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sage Aldric's conversation layer.
 * <p>
 * It cleans up how players type (slang, shorthand, filler, stretched words), recognises many ways of
 * asking each kind of question, remembers the conversation for follow-ups ("tell me more", "what about
 * the cook?"), answers several questions in one message, and words replies with some variety. Real
 * questions go to {@link SageKnowledge} (wiki data) and the {@link Toolbox} (the player's account).
 */
class SageChat
{
	// ================================================================ Types

	/** Answers that need the player's account or live game data. Supplied by the plugin. */
	interface Toolbox
	{
		String questReadiness(SageKnowledge.Entry quest);

		String doableQuests();

		String price(String itemName);

		String xpToLevel(String skill, int level);

		String skillLevel(String skill);

		/** Experience still needed for a level (0 or less if already there), or -1 if the skill isn't known. */
		long xpNeeded(String skill, int level);

		/** Real level of a skill, or null if the name isn't a skill. */
		Integer level(String skill);

		int combatLevel();

		int totalLevel();

		int questPoints();

		boolean membersWorld();

		/** True if the quest is finished, false if not, null if no quest has that name. */
		Boolean questDone(String quest);

		String playerName();

		String whereAmI();

		/** Item name -> quantity for "inventory", "equipment" or "bank"; null if unknown (bank not opened). */
		Map<String, Integer> items(String where);

		/** Grand Exchange value of a container, or -1 if unknown. */
		long itemsValue(String where);

		/** e.g. "Prayer (level 12)". */
		String lowestSkill();

		/** The player's position as {x, y, plane}, or null. */
		int[] location();

		/** Grand Exchange price of one item, or -1 if unknown. */
		long priceOf(String itemName);

		/** The best gear the player owns and can use, and the monster level it's comfortable against. */
		Gear gear();
	}

	/** What the player's best usable weapon and armour are, and how strong a monster they suit. */
	static class Gear
	{
		final int comfortableLevel;  // highest monster combat level this gear handles well; -1 if unknown
		final String description;    // e.g. "your rune scimitar and adamant armour"

		Gear(int comfortableLevel, String description)
		{
			this.comfortableLevel = comfortableLevel;
			this.description = description;
		}
	}

	/** What the Sage says, and whether he should start or stop guiding the player somewhere. */
	static class Reply
	{
		final String text;                  // null when navigate is set; the plugin words that reply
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

	/** The kinds of fact a question can ask about a wiki entry. */
	enum Fact
	{
		SUMMARY, WHERE, EXAMINE, MEMBERS, TRADEABLE, WEIGHT, COMBAT, HITPOINTS, SLAYER, AGGRESSIVE, STYLE,
		LENGTH, DIFFICULTY, ITEMS, KILLS, RECOMMENDED, START, REQUIREMENTS, DROPS, QUEST_OF_ITEM
	}

	// ================================================================ Cleaning up how people type

	private static final Map<String, String> SLANG = new HashMap<>();
	private static final List<String> FILLER = new ArrayList<>();

	static
	{
		String[][] pairs = {
			// texting shorthand
			{"u", "you"}, {"ur", "your"}, {"r", "are"}, {"pls", "please"}, {"plz", "please"}, {"wat", "what"},
			{"wut", "what"}, {"wht", "what"}, {"wha", "what"}, {"wher", "where"}, {"whr", "where"}, {"hw", "how"},
			{"hows", "how is"}, {"wheres", "where is"}, {"whos", "who is"}, {"wats", "whats"},
			{"ty", "thanks"}, {"thx", "thanks"}, {"tyty", "thanks"}, {"tysm", "thanks"}, {"thnx", "thanks"},
			{"thanx", "thanks"}, {"wdym", "what do you mean"}, {"idk", "i dont know"}, {"dunno", "i dont know"},
			{"rn", "right now"}, {"cuz", "because"}, {"bc", "because"}, {"k", "ok"}, {"kk", "ok"}, {"okie", "ok"},
			{"wyd", "what are you doing"}, {"hbu", "how about you"}, {"wbu", "how about you"}, {"gn", "good night"},
			{"cya", "bye"}, {"ttyl", "bye"}, {"gtg", "bye"}, {"g2g", "bye"}, {"brb", "bye"},
			{"wanna", "want to"}, {"gonna", "going to"}, {"gotta", "have to"}, {"kinda", "kind of"},
			{"lemme", "let me"}, {"gimme", "give me"}, {"tryna", "trying to"}, {"ya", "you"}, {"yall", "you"},
			{"abt", "about"}, {"bout", "about"}, {"b4", "before"}, {"lvl", "level"}, {"lvls", "levels"},
			{"exp", "xp"},
			// OSRS shorthand
			{"lumby", "lumbridge"}, {"fally", "falador"}, {"wildy", "wilderness"}, {"dbones", "dragon bones"},
			{"rc", "runecraft"}, {"wc", "woodcutting"}, {"fm", "firemaking"}, {"str", "strength"},
			{"def", "defence"}, {"defense", "defence"}, {"att", "attack"}, {"atk", "attack"}, {"hp", "hitpoints"},
			{"slay", "slayer"}, {"mage", "magic"}, {"range", "ranged"}, {"pray", "prayer"}, {"herb", "herblore"},
			{"con", "construction"}, {"hunt", "hunter"}, {"agil", "agility"}, {"smith", "smithing"},
			{"grats", "gz"}, {"congrats", "gz"}, {"gratz", "gz"}, {"ge", "grand exchange"},
			{"qp", "quest points"}, {"qps", "quest points"}, {"cb", "combat"}, {"inv", "inventory"},
			{"invy", "inventory"}, {"f2p", "free to play"}, {"p2p", "members"},
			// more OSRS shorthand: places, gods, gear, quests and activities
			{"ardy", "ardougne"}, {"cammy", "camelot"}, {"edge", "edgeville"}, {"zammy", "zamorak"}, {"sara", "saradomin"}, {"arma", "armadyl"}, {"addy", "adamant"}, {"mith", "mithril"}, {"dhide", "dragonhide"}, {"lobs", "lobsters"},
			{"ess", "essence"}, {"pess", "pure essence"}, {"tele", "teleport"}, {"teles", "teleports"},
			{"tab", "tablet"}, {"tabs", "tablets"}, {"pot", "potion"}, {"pots", "potions"}, {"ppot", "prayer potion"},
			{"ppots", "prayer potions"}, {"stam", "stamina potion"}, {"stams", "stamina potions"}, {"alch", "alchemy"}, {"alching", "alchemy"},
			{"halch", "high alchemy"}, {"kc", "kill count"}, {"pk", "player killing"}, {"pking", "player killing"},
			{"bis", "best in slot"}, {"spec", "special attack"}, {"rcb", "rune crossbow"}, {"dfs", "dragonfire shield"},
			{"bgs", "bandos godsword"}, {"ags", "armadyl godsword"}, {"sgs", "saradomin godsword"},
			{"zgs", "zamorak godsword"}, {"tbow", "twisted bow"}, {"bp", "toxic blowpipe"}, {"msb", "magic shortbow"},
			{"gwd", "god wars dungeon"}, {"nmz", "nightmare zone"}, {"kq", "kalphite queen"},
			{"mm", "monkey madness"}, {"mm1", "monkey madness i"}, {"mm2", "monkey madness ii"},
			{"rfd", "recipe for disaster"}, {"dt", "desert treasure"}, {"dt1", "desert treasure i"},
			{"dt2", "desert treasure ii"}, {"ds2", "dragon slayer ii"}, {"sote", "song of the elves"},
			{"rm", "rune mysteries"}, {"wgs", "while guthix sleeps"}, {"fc", "fight caves"}, {"gp/hr", "gp per hour"},
			{"xp/hr", "xp per hour"}, {"gph", "gp per hour"}, {"xph", "xp per hour"}, {"tok", "tokkul"},
			{"mory", "morytania"}, {"kour", "kourend"}, {"zeah", "kourend"}, {"wildy", "wilderness"},
			// internet, gen z, UK, Aus/NZ and general slang
			{"prolly", "probably"}, {"probs", "probably"}, {"finna", "going to"}, {"boutta", "about to"},
			{"ofc", "of course"}, {"nvm", "nevermind"}, {"tyvm", "thanks"}, {"ta", "thanks"}, {"thnks", "thanks"},
			{"thankies", "thanks"}, {"np", "no problem"}, {"yw", "you are welcome"}, {"wb", "welcome back"},
			{"gm", "good morning"}, {"reckon", "think"}, {"arvo", "afternoon"}, {"wagwan", "whats up"},
			{"wassup", "whats up"}, {"wsup", "whats up"}, {"gday", "hello"}, {"howzit", "hello"}, {"heyo", "hey"},
			{"whatchu", "what you"}, {"wachu", "what you"}, {"plox", "please"}, {"pleez", "please"}, {"dat", "that"},
			{"da", "the"}, {"dis", "this"}, {"dem", "them"}, {"yer", "your"}, {"youse", "you"}, {"aint", "is not"},
			{"aight", "alright"}, {"ight", "alright"}, {"aite", "alright"}, {"yea", "yes"}, {"yeh", "yes"},
			{"yah", "yes"}, {"ye", "yes"}, {"yup", "yes"}, {"naw", "no"}, {"nah", "no"}, {"fs", "yes"},
			{"gotchu", "ok"}, {"tho", "though"}, {"thru", "through"}, {"cos", "because"}, {"coz", "because"},
			{"cause", "because"}, {"luv", "love"}, {"nite", "night"}, {"2day", "today"}, {"2nite", "tonight"},
			{"2moro", "tomorrow"}, {"l8r", "later"}, {"gr8", "great"}, {"m8", "mate"}, {"some1", "someone"},
			{"any1", "anyone"}, {"every1", "everyone"}, {"y", "why"}, {"n", "and"}, {"bcuz", "because"},
		};
		for (String[] p : pairs)
		{
			SLANG.put(p[0], p[1]);
		}
		Collections.addAll(FILLER,
			"deadass", "tf", "lowkey", "highkey", "fr", "frfr", "ong", "bruh", "bro", "dude", "fam", "son",
			"literally", "mad", "hella", "wicked", "yo", "um", "uh", "umm", "uhh", "pls", "please",
			"sage", "aldric", "actually", "basically", "just", "real", "quick", "quickly", "exactly",
			"jawn", "bruv", "mate", "lol", "lmao", "haha", "ngl", "tbh", "tbf", "imo", "imho", "ikr", "smh", "istg",
			"innit", "cheeky", "homie", "homies", "pal", "chief", "buddy", "bud", "lad", "lads", "mate", "m8", "yall",
			"anyways", "anyway", "honestly", "genuinely", "seriously", "rly", "really", "pretty", "totally", "lowkey",
			"kinda", "sorta", "xd", "lul", "kek", "pog", "poggers", "omg", "omfg", "wtf", "lmfao", "rofl", "nocap");
	}

	/** Lower-cases, rewrites slang, drops filler and squashes stretched words ("whyyy" -> "why"). */
	static String clean(String message)
	{
		String normalized = SageKnowledge.normalize(message == null ? "" : message)
			.replaceAll("\\bno cap\\b", "nocap")
			.replaceAll("\\bd (?=[a-z])", "dragon ");  // "d scim", "d bones", "d hide" mean dragon
		String[] words = normalized.split(" ");
		StringBuilder out = new StringBuilder();
		for (String raw : words)
		{
			String word = raw.replaceAll("(.)\\1{2,}", "$1");
			if (word.isEmpty())
			{
				continue;
			}
			// filler is dropped, unless it's the whole message ("lol" on its own still gets a reply)
			if (FILLER.contains(word) && words.length > 1)
			{
				continue;
			}
			String replacement = SLANG.get(word);
			if (out.length() > 0)
			{
				out.append(' ');
			}
			out.append(replacement != null ? replacement : word);
		}
		return out.toString();
	}

	// ================================================================ Patterns

	private static Pattern p(String regex)
	{
		return Pattern.compile(regex);
	}

	private static final Pattern NAVIGATE = p(
		"\\b(take me to|take me|show me the way to|show me the way|show the way|guide me to|guide me|lead me to|lead me"
			+ "|navigate to|navigate|path to|directions to|how do i get to|how to get to|how can i get to|bring me to"
			+ "|walk me to|route to|way to get to|travel to|head to|get me to)\\b");
	private static final Pattern STOP_NAVIGATION = p(
		"^(stop|cancel|clear( the)? path|stop guiding|stop navigation|stop navigating|never mind|nevermind|nvm"
			+ "|im here|i am here|i made it|im there)$");
	private static final Pattern GO_THERE = p(
		"^(go|go there|lets go|let us go|lead the way|show me|yes take me there|ok take me there|take me|lets do it|on my way)$");
	private static final String[][] NUMBERS = {
		{"first", "1st", "1", "one", "number one", "top"},
		{"second", "2nd", "2", "two", "number two"},
		{"third", "3rd", "3", "three", "number three"},
		{"fourth", "4th", "4", "four", "number four"},
	};
	private static final Pattern CHOICE_VERBS = p(
		"\\b(lets do|lets go with|lets try|ill do|ill go with|ill take|ill try|i want|i choose|i pick|pick|choose"
			+ "|go with|do the|try the|option|number|the one with|sounds good|im going with)\\b");
	private static final Pattern QUESTION_START = p("^(where|what|whats|how|who|why|when|is|are|can|could|does|do|which|tell|should|will)\\b");
	private static final Pattern REPEAT = p("^(say that again|repeat|repeat that|what did you say|come again|pardon|huh|sorry)$");
	private static final Pattern MORE = p(
		"^(tell me more|more|more info|more information|go on|continue|keep going|elaborate|details|more details"
			+ "|anything else|what else|tell me more about (it|that|them|him|her))$");
	private static final Pattern WHAT_ABOUT = p("^(what about|how about|and what about|what of|and) (.+)$");
	private static final Pattern WHY = p("^(why|how come)\\b");
	private static final Pattern FOLLOW_UP = p("\\b(it|its|there|that|this|he|she|they|him|her|them|one|those|these)\\b");

	private static final Pattern SCAM = p(
		"doubl(e|ing) (my |your )?(money|gp|cash|coins|items)|free armou?r trim|trimm?ing armou?r|buying gf|drop party"
			+ "|(buy|sell|selling|buying) (gp|gold) for|rwt|real world trad|account shar|share (my|your) (password|account|bank pin)"
			+ "|(give|tell) (me )?(your|my) (password|bank pin|pin)|stake me|lend me|trust trade");
	private static final Pattern INSULT = p(
		"\\b(stupid|dumb|idiot|trash|noob|useless|suck|sucks|shut up|stfu|ugly|bad bot|worst|garbage|lame|clown|bozo"
			+ "|dogwater|braindead|moron|loser|annoying|hate you)\\b");

	// account questions
	private static final Pattern XP_WORDS = p("\\b(xp|experience)\\b");
	private static final Pattern LEVEL_THEN_SKILL = p("(\\d{1,2}) ([a-z]+)");
	private static final Pattern SKILL_THEN_LEVEL = p("([a-z]+) (?:level )?(\\d{1,2})\\b");
	private static final Pattern MY_LEVEL = p(
		"whats? (?:level|lvl) is my ([a-z]+)|whats? (?:is )?my ([a-z]+) (?:level|lvl)|^my ([a-z]+) (?:level|lvl)$"
			+ "|how (?:high|good) is my ([a-z]+)|what (?:level|lvl) (?:am i|do i have) (?:in|at) ([a-z]+)");
	private static final Pattern MY_COMBAT = p(
		"\\b(my combat( level)?|what combat (level )?am i|whats my combat|what is my combat|how strong am i)\\b");
	private static final Pattern MY_TOTAL = p("\\b(total level|my total|whats my total|overall level)\\b");
	private static final Pattern MY_QP = p("\\b(how many quest points|my quest points|quest points do i have|whats my quest points)\\b");
	private static final Pattern WHERE_AM_I = p("^(where am i|where are we|what is this place|where is this|what place is this|where am i at)$");
	private static final Pattern MY_NAME = p("\\b(whats my name|what is my name|who am i|do you know me|do you know who i am|my username)\\b");
	private static final Pattern MY_ITEMS = p(
		"\\b(whats|what is|what do i have|what have i got|show me|list)\\b.*\\b(inventory|bank|equipment|gear)\\b"
			+ "|\\bwhat am i (wearing|holding|carrying|using)\\b|\\bwhats in my (inventory|bank|bag|pack)\\b");
	private static final Pattern MY_VALUE = p(
		"\\b(bank|inventory|gear|equipment|stuff|wealth) (worth|value)\\b|\\bhow much is my (bank|inventory|stuff|gear|equipment)"
			+ "|\\bnet ?worth\\b|\\bhow rich am i\\b|\\bvalue of my (bank|inventory|gear|equipment)\\b"
			+ "|\\bhow much (money|gold|gp|cash) do i have\\b");
	private static final Pattern KILL_SUGGESTION = p(
		"\\b(?:what|who|whom) (should|can|could) i (kill|fight|attack|train on|slay|go after|hunt)\\b|\\bgood monsters?\\b|\\bwhat monsters? (should|can|could) i\\b"
			+ "|\\bwhere should i train (combat|melee|attack|strength|defence|ranged|magic)\\b|\\bmonsters? for my level\\b"
			+ "|\\bwhat to kill\\b|\\bbest monsters? (for me|to kill|to train on|for money|for xp)\\b"
			+ "|\\bwhat (should|can) i kill for\\b|\\bbest (money|xp) (monster|monsters|to kill)\\b"
			+ "|\\b(what|which) (bosses|boss) (should|can|could) i\\b|\\bbosses for me\\b");
	private static final Pattern TRAIN_SUGGESTION = p(
		"\\b(what|which) (skill )?should i (train|level|work on)\\b|\\bwhat to train\\b|\\bwhat skill (to|should i)\\b");
	private static final Pattern BORED = p(
		"\\b(im bored|i am bored|so bored|nothing to do|what should i do|give me something to do"
			+ "|any ideas|what now|whats next|what do i do now|suggest something)\\b");
	private static final Pattern DOABLE_QUESTS = p(
		"\\b(what|which) quests? (can|could|should) i (do|start)\\b|\\bquests? (i can do|am i ready for|for me)\\b"
			+ "|\\bwhat quests? (are )?(available|left)\\b|\\bsuggest a quest\\b|\\bwhat quest next\\b");
	private static final Pattern CAN_I_DO = p(
		"^(?:can|could) i (?:do|start|complete|finish|begin|try|kill|fight|beat) (.+?)(?: yet| now| already)?$"
			+ "|^am i (?:ready|able|good enough|strong enough|high enough) (?:for|to do|to kill|to fight) (.+)$"
			+ "|^do i (?:have|meet) (?:the |all the )?req\\w* (?:for|to do) (.+)$"
			+ "|^is (.+?) (?:possible|doable) for me$");
	private static final Pattern PRICE_WORDS = p(
		"\\b(price|prices|worth|cost|costs|value|how much is|how much are|how much do|how much does|sell for|go for|sells for|goes for)\\b");
	private static final Pattern PRICE_FILLER = p(
		"\\b(how much|is|are|does|do|a|an|the|worth|cost|costs|price|prices|of|value|whats|what|grand exchange|go|goes|sell|sells"
			+ "|for|on|it|currently|right now|today|these days|one|some|current)\\b");

	// fact questions about a wiki entry, checked in this order
	private static final Object[][] FACTS = {
		{Fact.EXAMINE, p("\\b(examine|look like|looks like|description|describe)\\b")},
		{Fact.MEMBERS, p("\\b(members only|members|member|free to play|is it free)\\b")},
		{Fact.TRADEABLE, p("\\b(tradeable|tradable|trade|can i sell|sellable)\\b")},
		{Fact.WEIGHT, p("\\b(weigh|weighs|weight|heavy)\\b")},
		{Fact.SLAYER, p("\\b(slayer (level|requirement|req)|need slayer|slayer to (kill|fight)|slayer for)\\b")},
		{Fact.HITPOINTS, p("\\b(hitpoints|health|life points|how tanky)\\b")},
		{Fact.AGGRESSIVE, p("\\b(aggressive|aggro|attack me|attack first|hostile)\\b")},
		{Fact.STYLE, p("\\b(attack style|attack with|attacks with|what style|weak to|weakness|weak against|fight with|fights with)\\b")},
		{Fact.COMBAT, p("\\b(combat level|combat|what level is|how strong is|how strong are|how high level|level of)\\b")},
		{Fact.LENGTH, p("\\b(how long|length|how quick)\\b")},
		{Fact.DIFFICULTY, p("\\b(how hard|how difficult|difficulty|is it hard|is it easy|how easy|difficult)\\b")},
		{Fact.ITEMS, p("\\b(bring|items needed|items do i need|what items|supplies|items for|what to take|what should i take)\\b")},
		{Fact.KILLS, p("\\b(what do i (have to|need to) (kill|fight)|enemies|bosses in|boss in|fight in|kill in|kills)\\b")},
		{Fact.RECOMMENDED, p("\\b(recommended|recommend|suggested)\\b")},
		{Fact.START, p("\\b(start|starts|begin|begins|started)\\b")},
		{Fact.REQUIREMENTS, p("\\b(req|reqs|requirement|requirements|need|needs|needed|required|prereq|prereqs|prerequisites)\\b")},
		{Fact.DROPS, p("\\b(what gives|who gives|drop|drops|dropped|where (do|can) i get|how (do|can|would) i (get|obtain|find|farm)|how to (get|obtain|farm)|source of|sources|farm)\\b")},
		{Fact.QUEST_OF_ITEM, p("\\b(which|what) quest\\b")},
		{Fact.WHERE, p("\\b(where|location|located|find|found|spawn|spawns|lives|live|hang out|hangs out)\\b")},
	};

	// ================================================================ Replies with variety

	private final Random random = new Random();

	private String pick(String... options)
	{
		return Say.pick(options);
	}

	private static final String[] JOKES = {
		"Why did the goblin refuse the quest? It had no stomach for the Cook's cake.",
		"I asked a cow for directions in Lumbridge. It said 'moo-ve along'.",
		"A skeleton walks into the Wizards' Tower. Nobody notices; he has no body to notice.",
		"How does a dwarf keep his beard tidy? With a mithril comb and a great deal of patience.",
		"I once tried to teleport to Varrock and arrived in Lumbridge. Old habits.",
		"Why don't imps ever win at cards? They keep teleporting away with the deck.",
		"Why did the chicken cross the River Lum? To escape the level 3s.",
		"I told a guard in Falador a joke about White Knights. He didn't laugh; it was too pale.",
	};
	private static final String[] INSULT_REPLIES = {
		"I have been called worse by goblins, and they at least smelled honest.",
		"Three hundred years of study, and still the young ones think shouting is wisdom.",
		"Your words bounce off my robes like arrows off a rune platebody.",
		"Mind your tongue, or I'll teleport you to the middle of the Wilderness.",
		"Hmph. Even a level 2 man in Lumbridge has better manners.",
	};

	// ================================================================ State

	private Toolbox toolbox;
	private SageKnowledge.Entry lastTopic;
	private Fact lastFact;
	private String lastAnswer;
	private List<SageKnowledge.Entry> pendingChoices = Collections.emptyList();
	private String pendingQuestion;
	/** Places the Sage just recommended, in the order he mentioned them ("take me to the second one"). */
	private List<SageKnowledge.Entry> suggestedPlaces = Collections.emptyList();
	/** What the Sage said about each suggested place, e.g. "Killing chickens for feathers", for "the feather one". */
	private List<String> suggestedLabels = Collections.emptyList();

	private volatile SageMeaning meaning;
	private final SageExpert expert = new SageExpert(this);
	private final SageSkills skills = new SageSkills(this);
	private final SageEveryday everyday = new SageEveryday(this);
	private boolean stumped; // the last answer was a guess or an apology

	/** True if the last answer amounted to "I don't know", so it's worth writing down. */
	boolean wasStumped()
	{
		return stumped;
	}


	void setSkills(SageSkills.Sheet sheet)
	{
		skills.setSheet(sheet);
	}
	private SageKnowledge wiki; // the scrolls in use for the current message

	void setToolbox(Toolbox toolbox)
	{
		this.toolbox = toolbox;
	}

	/** Word meanings and synonyms, if the language file was built. Without it the Sage still works, just more literally. */
	void setMeaning(SageMeaning meaning)
	{
		this.meaning = meaning;
	}

	/** True right after the Sage recommended places he can guide you to. */
	boolean hasSuggestions()
	{
		return !suggestedPlaces.isEmpty();
	}

	/** Forget the conversation, for example after logging out. */
	void reset()
	{
		lastTopic = null;
		lastFact = null;
		lastAnswer = null;
		pendingChoices = Collections.emptyList();
		pendingQuestion = null;
		suggestedPlaces = Collections.emptyList();
		suggestedLabels = Collections.emptyList();
		said.clear();
		told.clear();
	}

	// ================================================================ Entry point

	/** Replies to one message. {@code knowledge} may be null if the wiki file is missing or still loading. */
	Reply respond(String message, SageKnowledge knowledge, boolean knowledgeLoading)
	{
		stumped = false;
		List<String> parts = splitQuestions(message == null ? "" : message);
		if (parts.size() <= 1)
		{
			return remember(respondFresh(message, knowledge, knowledgeLoading));
		}
		StringBuilder out = new StringBuilder();
		for (String part : parts)
		{
			Reply r = respondFresh(part, knowledge, knowledgeLoading);
			if (r.navigate != null || r.stopNavigation)
			{
				return r;
			}
			if (out.length() > 0)
			{
				out.append(' ');
			}
			out.append(r.text);
		}
		return remember(Reply.say(out.toString()));
	}

	private Reply remember(Reply r)
	{
		if (r.text != null)
		{
			lastAnswer = r.text;
			said.addFirst(r.text);
			if (said.size() > 150)
			{
				said.removeLast();
			}
		}
		return r;
	}

	private final Deque<String> said = new ArrayDeque<>(); // whole answers given lately, newest first

	/** Answers one question. If the answer comes out word for word like a recent one, has another go at the wording. */
	private Reply respondFresh(String message, SageKnowledge knowledge, boolean knowledgeLoading)
	{
		List<SageKnowledge.Entry> choices = pendingChoices;
		String question = pendingQuestion;
		List<SageKnowledge.Entry> places = suggestedPlaces;
		List<String> labels = suggestedLabels;
		SageKnowledge.Entry topic = lastTopic;
		Fact fact = lastFact;
		boolean before = stumped;
		Reply r = respondOne(message, knowledge, knowledgeLoading);
		for (int tries = 0; tries < 3 && r.text != null && said.contains(r.text) && !REPEAT.matcher(clean(message)).matches(); tries++)
		{
			pendingChoices = choices;
			pendingQuestion = question;
			suggestedPlaces = places;
			suggestedLabels = labels;
			lastTopic = topic;
			lastFact = fact;
			stumped = before;
			r = respondOne(message, knowledge, knowledgeLoading);
		}
		if (r.text != null && said.contains(r.text) && !REPEAT.matcher(clean(message)).matches())
		{
			// There's only one way to put it, so at least own up to repeating it
			return Reply.say(pick("As I said: ", "Still the same answer: ", "Nothing's changed since you last asked. ", "My scrolls haven't changed their mind: ", "Again? Very well. ",
				"Same as before, I'm afraid. ", "It bears repeating: ", "Once more, with feeling: ") + r.text);
		}
		return r;
	}

	/** "where is hans? what does he do?" -> two questions (at most three). */
	static List<String> splitQuestions(String message)
	{
		List<String> parts = new ArrayList<>();
		for (String piece : message.split("\\?+|\\s+also\\s+|(?<=[.!])\\s+"))
		{
			String trimmed = piece.trim();
			if (trimmed.isEmpty())
			{
				continue;
			}
			if (SageKnowledge.normalize(trimmed).split(" ").length >= 2 || parts.isEmpty())
			{
				parts.add(trimmed);
			}
			else
			{
				parts.set(parts.size() - 1, parts.get(parts.size() - 1) + " " + trimmed);
			}
		}
		return parts.size() > 3 ? parts.subList(0, 3) : parts;
	}

	private static final Pattern JOURNEY = p("^(?:how do i |how can i |lets |let us |ill |im going to |i |we |now |mark |mark me |draw |draw me |show me |find me |help me |whats |what is |find |plot |set )*"
		+ "(?:the |a |my )?(?:best |fastest |quickest |shortest |closest |safest )?(?:(?:way|path|route|road|directions|course) (?:back )?(?:to|from here to)|(?:go|get|head|travel|walk|run|go back|get back|return|bring me|take me|walk me|guide me|lead me) (?:back )?to|visit|reach|take me|bring me) (?:the |a |an |my |some )?(.+)$");
	private static final Pattern FACILITY = p("^(?:i need |need |wheres |where is |where are |find |find me |show me )?(?:the |a |an |any )?(?:nearest |closest |nearby )?(bank|banks|altar|altars|anvil|anvils|furnace|furnaces|range|ranged|cooking range|spinning wheel|water|well|fountain|sink)(?: near me| nearby| near here| around here)?$");

	/** "I want to go to Falador", "whats the way to the ge", "bank": works out the destination, and starts the path. */
	private Reply journey(String text, SageKnowledge knowledge)
	{
		if (knowledge == null)
		{
			return null;
		}
		String t = text.replaceAll("^(.*) take me there$", "take me to $1").replaceAll("^show me (?:where |the )(.+?) (?:is|are|live|lives)(?: at)?$", "take me to $1");
		if (t.matches("(?:i need |need |find |find me |go to |to )?(?:the |a |an )?(?:nearest |closest )?(?:bank|altar|anvil|furnace|bank booth)"))
		{
			SageKnowledge.Entry spot = expert.nearestSpot(t.replaceAll(".*\\b(bank|altar|anvil|furnace)\\b.*", "$1"), knowledge, toolbox);
			if (spot != null)
			{
				lastTopic = null;
				return Reply.guideTo(spot);
			}
		}
		Matcher seek = p("(?:how do i )?(?:find|locate) (?:the |a |an )?(.+)").matcher(t);
		if (seek.matches() && knowledge.named(seek.group(1), x -> "item".equals(x.k)) == null
			&& knowledge.named(seek.group(1), x -> ("monster".equals(x.k) || "npc".equals(x.k) || "place".equals(x.k)) && (x.p != null && !x.p.isEmpty() || x.np)) != null)
		{
			t = "take me to " + seek.group(1);
		}
		Matcher j = JOURNEY.matcher(t);
		String where = j.matches() ? j.group(1).replaceAll(" (?:from here|now|please|asap|fast|quickly)$", "") : null;
		where = where != null && where.matches("karamja(?: island)?") ? "musa point" : where;
		if (where == null || where.matches("(?:kill|beat|fight|train|level|make|get|do|earn|cook|smith|use|defeat|heal|restore|start|finish|unlock|solo)\\b.*|(?:level |lvl )?\\d+.*|there|it|that|bed|sleep|work|him|her|them|one|that one|that place|the .*(?:one|option)|\\d.*"))
		{
			return null;
		}
		if (FACILITY.matcher(where).matches() || where.matches("(?:nearest|closest) .+"))
		{
			SageKnowledge.Entry spot = expert.nearestSpot(where.replaceAll("^(?:nearest|closest) ", ""), knowledge, toolbox);
			if (spot != null)
			{
				lastTopic = null;
				return Reply.guideTo(spot);
			}
		}
		if (namesSomethingElse("take me to " + where) || suggestedPlaces.isEmpty())
		{
			SageKnowledge.Entry e = knowledge.named(where, x -> ("place".equals(x.k) || "monster".equals(x.k) || "npc".equals(x.k) || "shop".equals(x.k)) && (x.p != null && !x.p.isEmpty() || x.np));
			if (e == null && NAVIGATE.matcher(t).find())
			{
				return null; // "take me to X" has its own, more forgiving look-up
			}
			if (e == null)
			{
				SageKnowledge.Match m = knowledge.find(where);
				e = m.entry != null && m.entry.p != null && !m.entry.p.isEmpty() && !"item".equals(m.entry.k) ? m.entry : null;
			}
			return e == null ? null : guide("take me to " + SageKnowledge.normalize(e.t), knowledge);
		}
		return null;
	}

	private static final Pattern LEVEL_TARGET = p("^(?:whats |what is |the |how do i |how to |how can i )*(?:best |fastest |quickest |cheapest |easiest |good |afk )*(?:way |ways |method |methods |place |spot )?(?:to |for )*(?:get(?: to)?|train|training|level(?: up)?|levelling|leveling|reach|raise)(?: my)?(?: level)?(?: \\d{1,2})? (attack|strength|defence|defense|ranged|magic|prayer|hitpoints|cooking|fishing|mining|smithing|crafting|woodcutting|firemaking|runecraft|runecrafting|agility|thieving|slayer|farming|herblore|fletching|hunter|construction|combat|melee|sailing)$");

	private Reply respondOne(String message, SageKnowledge knowledge, boolean knowledgeLoading)
	{
		wiki = knowledge;
		if (knowledge != null && meaning != null)
		{
			knowledge.setLanguage(meaning.language());
		}
		String text = clean(message);
		if (text.isEmpty())
		{
			return Reply.say(pick("Speak up, adventurer! Ask me of places, folk, items, monsters or quests.",
				"Yes? I'm listening.", "Ask away, traveller."));
		}
		String asked = text;
		text = SagePhrasing.simplify(text.replaceAll("^(?:can you |could you |please )*show me where (?:the |a )?(.+?) (?:is|are|live|lives)(?: at)?$", "take me to $1"));
		text = SageEveryday.sameAs(text);
		// Other ways of putting things he already understands
		text = text.replaceAll("^am i (?:ready|able|good enough|strong enough|high enough) (?:for|to do|to start) ", "can i do ");
		text = text.replaceAll("^(?:is it worth|should i(?: be)?|is it good to) (?:train|training|level|leveling|levelling) (?:my )?([a-z]+)$", "how do i train $1");
		Matcher goal = LEVEL_TARGET.matcher(text);
		if (goal.find())
		{
			text = "how do i train " + goal.group(1);
		}
		if (STOP_NAVIGATION.matcher(text).matches())
		{
			return Reply.stopGuiding();
		}
		if (REPEAT.matcher(text).matches() && lastAnswer != null)
		{
			return Reply.say(pick("I said: ", "Once more: ", "") + lastAnswer);
		}
		if (SCAM.matcher(text).find())
		{
			return Reply.say(pick(
				"Beware! That sounds like one of the oldest scams in Gielinor. Never hand over items, gold or passwords to anyone promising more back.",
				"Careful, traveller. Doubling, trimming and 'trust trades' are scams as old as Lumbridge. Keep your gold and your password to yourself.",
				"That has the stink of a scam. No honest adventurer will ever need your password, bank PIN or a 'loan' of your gear."));
		}
		if (INSULT.matcher(text).find() && isAimedAtSage(text))
		{
			return Reply.say(pick(INSULT_REPLIES));
		}
		// Picking one of the places just recommended: "the 2nd one", "chickens", "lets do coal"
		if (!suggestedPlaces.isEmpty() && pendingChoices.isEmpty() && looksLikeChoice(text))
		{
			int index = chooseSuggestion(text);
			if (index >= 0)
			{
				if (index >= suggestedPlaces.size())
				{
					return Reply.say(pick("I only suggested ", "There were just ", "I named only ") + suggestedPlaces.size() + (suggestedPlaces.size() == 1 ? " place." : " places."));
				}
				lastTopic = suggestedPlaces.get(index);
				return Reply.guideTo(reachable(suggestedPlaces.get(index)));
			}
		}
		Reply journey = journey(text, knowledge);
		if (journey != null)
		{
			return journey;
		}
		if (knowledge != null && (NAVIGATE.matcher(text).find() || GO_THERE.matcher(text).matches()))
		{
			return guide(text, knowledge);
		}
		if (knowledge != null && meaning != null)
		{
			String familiar = familiar(text, knowledge); // "journey to varrock" -> "travel to varrock"
			if (!familiar.equals(text) && NAVIGATE.matcher(familiar).find())
			{
				return guide(familiar, knowledge);
			}
		}
		if (message != null && ARITHMETIC.matcher(message).find())
		{
			return Reply.say(pick(OFF_TOPIC_REPLIES));
		}

		String set = SageBanter.aboutMe(asked);
		set = set != null ? set : SageBanter.answer(text);
		if (set != null)
		{
			return Reply.say(set);
		}
		String reaction = reaction(text);
		String smallTalk = reaction != null ? reaction : smallTalk(text, knowledge);
		if (smallTalk != null)
		{
			return Reply.say(smallTalk);
		}

		// Answering "yes" or "no" after a "did you mean"
		if (!pendingChoices.isEmpty())
		{
			if (text.matches("^(yes|yeah|yep|yea|ya|sure|correct|that one|ok|yes please|the first one|first)$"))
			{
				SageKnowledge.Entry chosen = pendingChoices.get(0);
				pendingChoices = Collections.emptyList();
				return Reply.say(answerAbout(chosen, pendingQuestion));
			}
			if (text.matches("^(the second one|second)$") && pendingChoices.size() > 1)
			{
				SageKnowledge.Entry chosen = pendingChoices.get(1);
				pendingChoices = Collections.emptyList();
				return Reply.say(answerAbout(chosen, pendingQuestion));
			}
			if (text.matches("^(no|nope|nah|neither|wrong|none of those|none)$"))
			{
				pendingChoices = Collections.emptyList();
				return Reply.say(pick("Then try asking another way, and I'll search my scrolls again.",
					"Hmm. Could you put it another way?"));
			}
		}

		if (knowledge == null)
		{
			return Reply.say(knowledgeLoading
				? pick("One moment, I'm still unrolling my scrolls. Ask me again shortly.", "Patience! My scrolls are still being unpacked.")
				: "My scrolls are empty! Build the wiki knowledge file to fill them.");
		}

		// What you own, bosses, stacks, quests done
		String plain = everyday.answer(text, knowledge, toolbox);
		if (plain != null)
		{
			pendingChoices = Collections.emptyList();
			suggestedPlaces = Collections.emptyList();
			String guide = everyday.places.isEmpty() ? "" : offerToGuide(new LinkedHashMap<>(everyday.places));
			if (everyday.topic != null)
			{
				lastTopic = everyday.topic;
				lastFact = Fact.SUMMARY;
			}
			return Reply.say(plain + guide);
		}

		// Skills, spells and prayers
		String kit = expert.kit(text, knowledge, toolbox);
		if (kit != null)
		{
			lastTopic = expert.topic;
			lastFact = Fact.SUMMARY;
			return Reply.say(kit);
		}
		String skilled = skills.answer(text, knowledge, toolbox);
		if (skilled != null)
		{
			pendingChoices = Collections.emptyList();
			suggestedPlaces = Collections.emptyList();
			String guide = skills.places.isEmpty() ? "" : offerToGuide(new LinkedHashMap<>(skills.places));
			if (skills.topic != null)
			{
				lastTopic = skills.topic;
				lastFact = Fact.SUMMARY;
			}
			return Reply.say(skilled + guide);
		}

		// Comparisons, recipes, shops, gear, goals... things that take some working out
		String worked = expert.answer(text, knowledge, toolbox);
		if (worked != null)
		{
			pendingChoices = Collections.emptyList();
			suggestedPlaces = Collections.emptyList();
			String guide = expert.places.isEmpty() ? "" : offerToGuide(new LinkedHashMap<>(expert.places));
			if (expert.topic != null)
			{
				lastTopic = expert.topic;
				lastFact = Fact.SUMMARY;
			}
			return Reply.say(worked + guide);
		}

		String account = accountQuestion(text, knowledge);
		if (account != null)
		{
			return Reply.say(account);
		}

		if (MORE.matcher(text).matches())
		{
			return Reply.say(lastTopic == null ? pick("More about what, traveller? Ask me of something first.", "Tell you more about what? Ask me something first!") : details(lastTopic));
		}
		if (WHY.matcher(text).find() && SageKnowledge.tokens(text).size() <= 2)
		{
			return Reply.say(pick("My scrolls tell me what, not always why. Some mysteries the gods keep to themselves.",
				"Why? Ah, that's a question for a philosopher, not a librarian.",
				"The wiki-scrolls record facts, traveller, not reasons."));
		}

		// "what about the cook?" -> same kind of question, new subject
		Matcher whatAbout = WHAT_ABOUT.matcher(text);
		if (whatAbout.matches() && lastFact != null)
		{
			SageKnowledge.Match match = knowledge.find(whatAbout.group(2));
			if (match.entry != null)
			{
				lastTopic = match.entry;
				return Reply.say(answerFact(match.entry, lastFact));
			}
		}

		if (isOffTopic(text, knowledge))
		{
			return Reply.say(pick(OFF_TOPIC_REPLIES));
		}
		Reply understood = byMeaning(text, knowledge);
		if (understood != null)
		{
			return understood;
		}
		return Reply.say(lookUp(text, knowledge));
	}

	// ================================================================ Staying in Gielinor

	/** Real-world subjects. The Sage only knows the game; his word data is for understanding, not for facts. */
	private static final Pattern OFF_TOPIC = Pattern.compile("\\b(homework|essay|maths?|equation|algebra|calculus|"
		+ "capital of|president|prime minister|election|politics|political|crypto|bitcoin|recipe|"
		+ "movies?|netflix|tv show|lyrics|translate|programming|javascript|real life|irl|in real world|"
		+ "football|basketball|soccer|nba|nfl|covid|girlfriend|boyfriend|taxes|job interview|resume|"
		+ "(write|make) (me )?(a|an) (essay|poem|email|letter|song)|\\d+ ?[-+*/x] ?\\d+)\\b");
	/** Words that show it's about the game after all ("my real life stocks of lobsters" won't be turned away). */
	private static final Pattern GAME_WORDS = Pattern.compile("\\b(osrs|runescape|rs|gielinor|in game|ingame|jagex|"
		+ "runelite|quest|quests|skill|xp|level|levels|bank|grand exchange|ge|wiki|shop|store|general store)\\b");
	private static final double OFF_TOPIC_SCORE = 0.80;
	/** "2+2", "what is 12 * 7": sums the Sage leaves to the player. */
	private static final Pattern ARITHMETIC = Pattern.compile("\\d\\s*[+*^=]\\s*\\d");

	private static final String[] OFF_TOPIC_REPLIES = {
		"That lies beyond the borders of Gielinor, traveller, and beyond my scrolls. Ask me of quests, monsters, items or places!",
		"Alas, my scrolls only cover this realm. Ask me something about Gielinor and I'm all yours.",
		"Outside matters, those. I'm a sage of Gielinor, not of your world. What can I tell you about the game?",
		"Hmm, no scroll of mine speaks of that. I know quests, skills, monsters, items and places. Try me on those!",
		"That's not my realm, friend. Ask me about RuneScape and I'll dig through the scrolls.",
		"Ha! Wise as I am, I only know the lands of Gielinor. Got a game question for me?"};

	/** True for questions about the real world rather than the game, unless they name something in the scrolls. */
	private boolean isOffTopic(String text, SageKnowledge knowledge)
	{
		if (GAME_WORDS.matcher(text).find() || knowledge.find(text).entry != null)
		{
			return false;
		}
		if (OFF_TOPIC.matcher(text).find())
		{
			return true;
		}
		SageMeaning m = meaning;
		return m != null && m.looksOffTopic(text, OFF_TOPIC_SCORE);
	}

	// ================================================================ Getting in

	/** True if every quest is done, as far as the client knows (unknown quest names don't block). */
	private boolean questsDone(List<String> quests)
	{
		if (quests == null || toolbox == null)
		{
			return true;
		}
		for (String quest : quests)
		{
			if (Boolean.FALSE.equals(toolbox.questDone(quest)))
			{
				return false;
			}
		}
		return true;
	}

	/**
	 * The areas where this player can fight a monster: no members areas on free worlds, no Wilderness unless
	 * they're fine with it, and nothing behind an unfinished quest. Empty if there's nowhere to go.
	 */
	List<SageKnowledge.Area> openAreas(SageKnowledge knowledge, SageKnowledge.Entry monster, boolean wildernessOk)
	{
		List<SageKnowledge.Area> open = new ArrayList<>();
		if (monster.qo || !questsDone(monster.q))
		{
			return open;
		}
		for (SageKnowledge.Area area : areasOf(monster))
		{
			if (area.m && !onMembersWorld() || !wildernessOk && inWilderness(area))
			{
				continue;
			}
			// "Stronghold of Security: Pit of Pestilence" and "Corsair Cove Dungeon - west" belong to the first part
			SageKnowledge.Entry place = knowledge.byTitle(area.n);
			if (place == null)
			{
				place = knowledge.byTitle(area.n.split(":| - | \\(")[0].trim());
			}
			if (place != null && (!questsDone(place.q) || !onMembersWorld() && membersOnly(place)))
			{
				continue;
			}
			open.add(area);
		}
		return open;
	}

	/** A monster's areas; knowledge files from before areas were stored only have a list of names. */
	private static List<SageKnowledge.Area> areasOf(SageKnowledge.Entry monster)
	{
		if (monster.sp != null && !monster.sp.isEmpty())
		{
			return monster.sp;
		}
		List<SageKnowledge.Area> areas = new ArrayList<>();
		String spawns = monster.field("spawns");
		if (spawns != null)
		{
			String[] names = spawns.split("\\s*,\\s*");
			for (String name : names)
			{
				SageKnowledge.Area area = new SageKnowledge.Area();
				area.n = name;
				area.p = names.length == 1 ? monster.p : null;
				areas.add(area);
			}
		}
		return areas;
	}

	/** The open area closest to the player; areas with no coordinates come last. */
	static SageKnowledge.Area nearestArea(int[] here, List<SageKnowledge.Area> areas)
	{
		SageKnowledge.Area best = null;
		int bestDistance = Integer.MAX_VALUE;
		for (SageKnowledge.Area area : areas)
		{
			int d = distanceTo(here, area.p);
			if (best == null || d < bestDistance)
			{
				best = area;
				bestDistance = d;
			}
		}
		return best;
	}

	/** Where a monster lives, leaving out members areas on free worlds (unless there's nowhere else). */
	private String areaNames(SageKnowledge.Entry e)
	{
		List<String> names = new ArrayList<>();
		List<SageKnowledge.Area> areas = new ArrayList<>(areasOf(e));
		areas.sort((a, b) -> Boolean.compare(inWilderness(a), inWilderness(b))); // safer places first
		for (SageKnowledge.Area area : areas)
		{
			if ((onMembersWorld() || !area.m) && !names.contains(area.n))
			{
				names.add(area.n);
			}
		}
		return names.isEmpty() ? e.field("spawns") : join(names, 6);
	}

	private static final Pattern NEEDED = Pattern.compile(
		"\\b(needed|required?|requires|must)\\b.*\\b(unlock|enter|access|gate|reach)\\b", Pattern.CASE_INSENSITIVE);

	/** What the scrolls say you need to get in, like Bryophyta's mossy key and a blade for the sewer webs. Null if nothing. */
	String whatToBring(SageKnowledge.Entry e)
	{
		List<SageKnowledge.Entry> pages = new ArrayList<>();
		pages.add(e);
		for (SageKnowledge.Area area : areasOf(e))
		{
			for (String part : area.n.split("[():,]"))
			{
				SageKnowledge.Entry place = wiki == null ? null : wiki.byTitle(part.trim());
				if (place != null && place != e && "place".equals(place.k) && !pages.contains(place))
				{
					pages.add(place);
				}
			}
		}
		List<String> needs = new ArrayList<>();
		for (SageKnowledge.Entry page : pages)
		{
			String text = page.x != null ? page.x : page.s;
			if (text == null)
			{
				continue;
			}
			for (String sentence : text.split("(?<=[.!?])(?<!e\\.g\\.|i\\.e\\.)\\s+(?=[A-Z])"))
			{
				if (sentence.length() < 260 && NEEDED.matcher(sentence).find())
				{
					needs.add(sentence.trim());
					break; // one per page is plenty
				}
			}
		}
		return needs.isEmpty() ? null : String.join(" ", needs);
	}

	/** The entry to navigate to: for monsters, only the spots this player can actually use. */
	private SageKnowledge.Entry reachable(SageKnowledge.Entry e)
	{
		if (e.en)
		{
			SageKnowledge.Entry entrance = new SageKnowledge.Entry();
			entrance.t = e.t;
			entrance.k = e.k;
			entrance.f = e.f;
			entrance.p = e.p;
			entrance.en = true;
			entrance.hint = whatToBring(e);
			return entrance;
		}
		if (wiki == null || e.sp == null || e.sp.isEmpty())
		{
			return e;
		}
		List<SageKnowledge.Area> areas = openAreas(wiki, e, false);
		if (areas.isEmpty())
		{
			areas = openAreas(wiki, e, true); // only in the Wilderness, but they asked for it by name
		}
		List<int[]> points = new ArrayList<>();
		for (SageKnowledge.Area area : areas)
		{
			if (area.p != null)
			{
				points.addAll(area.p);
			}
		}
		if (points.isEmpty())
		{
			return e;
		}
		SageKnowledge.Entry copy = new SageKnowledge.Entry();
		copy.t = e.t;
		copy.k = e.k;
		copy.f = e.f;
		copy.p = points;
		return copy;
	}

	// ================================================================ Drops, for this player's world

	private boolean onMembersWorld()
	{
		return toolbox != null && toolbox.membersWorld();
	}

	static boolean membersOnly(SageKnowledge.Entry e)
	{
		String m = e == null ? null : e.field("members");
		return m != null && m.toLowerCase(Locale.ROOT).startsWith("yes");
	}

	/** Marked members-only in the drop table, or a members-only item. */
	private boolean membersOnlyDrop(String[] drop)
	{
		return drop.length > 3 && "m".equals(drop[3]) || wiki != null && membersOnly(wiki.byTitle(drop[0]));
	}

	/** What an item drops from, or what a monster drops, leaving out what this world can't give. */
	private String dropsAnswer(SageKnowledge.Entry e)
	{
		String t = e.t;
		boolean members = onMembersWorld();
		if ("monster".equals(e.k) && wiki != null && !wiki.dropsOf(t).isEmpty())
		{
			if (!members && membersOnly(e))
			{
				return pick(t + " only lives on members worlds, so you can't get its drops here.",
					"You'd need a members world for " + t + ", I'm afraid. It isn't found on free worlds.");
			}
			List<String> drops = new ArrayList<>();
			int skipped = 0;
			for (String[] drop : wiki.dropsOf(t))
			{
				if (!members && membersOnlyDrop(drop))
				{
					skipped++;
					continue;
				}
				String amount = drop.length > 2 && drop[2] != null && !drop[2].isEmpty() && !drop[2].equals("1") ? " x" + drop[2] : "";
				drops.add(drop[0] + amount + (drop[1] == null || drop[1].isEmpty() ? "" : " (" + drop[1] + ")"));
			}
			String what = skipped == 1 ? "1 members-only drop" : skipped + " members-only drops";
			String note = skipped > 0 ? pick(" I've left out " + what + ", since you're on a free world.",
				" (Plus " + what + " you won't see on a free world.)") : "";
			if (drops.isEmpty())
			{
				return "On a free world, " + t + " drops nothing worth noting. Its good drops are members-only.";
			}
			return pick(t + " drops " + join(drops, 8) + ".", "Slay " + t + " and you might get " + join(drops, 8) + ".",
				"From " + t + ", expect " + join(drops, 8) + ".") + note;
		}
		if ("item".equals(e.k) && wiki != null)
		{
			Map<SageKnowledge.Entry, String> all = wiki.droppers(t);
			List<SageKnowledge.Entry> open = new ArrayList<>();
			int skipped = 0;
			for (SageKnowledge.Entry m : all.keySet())
			{
				if (m.qo)
				{
					continue; // only fought once, during a quest
				}
				if (!members && (membersOnly(m) || membersOnlySource(m.t, t)))
				{
					skipped++;
				}
				else if (openAreas(wiki, m, true).isEmpty() && !areasOf(m).isEmpty())
				{
					skipped += members ? 0 : 1;
				}
				else
				{
					open.add(m);
				}
			}
			if (open.isEmpty() && skipped > 0)
			{
				return pick("On a free world, nothing drops " + t + ". It only comes from members monsters.", "You'll need a members world for that: every monster that drops " + t + " is members-only.",
					"No luck on a free world. Only members monsters carry " + t + ".");
			}
			if (!open.isEmpty())
			{
				// Best odds first, then the easiest to kill
				open.sort(java.util.Comparator.comparingDouble((SageKnowledge.Entry m) -> -SageKnowledge.chance(all.get(m)))
					.thenComparingInt(m -> firstNumber(m.field("combat")) == null ? 999 : firstNumber(m.field("combat"))));
				List<String> sources = new ArrayList<>();
				for (SageKnowledge.Entry m : open)
				{
					sources.add(m.t + (all.get(m).isEmpty() ? "" : " (" + all.get(m) + ")"));
				}
				String note = skipped > 0 && !members ? pick(" I've left out " + skipped + " you'd need a members world for.", skipped == 1 ? " One more is members-only." : " Another " + skipped + " are members-only.", "") : "";
				return pick(t + " is dropped by " + join(sources, 5) + ".", "You can get " + t + " from " + join(sources, 5) + ".", "Best odds first: " + join(sources, 5) + ".", "Go after " + join(sources, 5) + ".",
					"These carry " + t + ": " + join(sources, 5) + ".") + note;
			}
		}
		return "item".equals(e.k) ? pick("My scrolls don't list any monster that drops " + t + ". ", "No monster drops " + t + " as far as my scrolls know. ") + summaryOf(e) : summaryOf(e);
	}

	/** "Moss giant (1/150)": is that monster members-only, or is this drop members-only from it? */
	private boolean membersOnlySource(String source, String item)
	{
		if (wiki == null)
		{
			return false;
		}
		String monster = source.replaceAll("\\s*\\(.*\\)$", "").trim();
		SageKnowledge.Entry m = wiki.byTitle(monster);
		if (m == null)
		{
			return false;
		}
		if (membersOnly(m))
		{
			return true;
		}
		for (String[] drop : wiki.dropsOf(m.t))
		{
			if (drop[0].equalsIgnoreCase(item) && membersOnlyDrop(drop))
			{
				return true;
			}
		}
		return false;
	}

	// ================================================================ Understanding by meaning

	/** How close in meaning a question must be to an example question, and how far ahead of the runner-up. */
	private static final double INTENT_SCORE = 0.85;
	private static final double INTENT_MARGIN = 0.02;
	private static final double FACT_SCORE = 0.88;

	/**
	 * When no rule understood the question as typed: swap unfamiliar words for familiar ones
	 * ("obtain" -> "get"), then compare the question's meaning with example questions.
	 */
	private Reply byMeaning(String text, SageKnowledge knowledge)
	{
		SageMeaning m = meaning;
		if (m == null || knowledge.find(text).entry != null)
		{
			return null; // it names something in the scrolls; the normal look-up handles it
		}
		String familiar = familiar(text, knowledge);
		if (!familiar.equals(text))
		{
			Reply r = byRules(familiar, knowledge);
			if (r != null)
			{
				return r;
			}
		}
		for (String w : SageMeaning.contentWords(familiar))
		{
			if (w.length() > 3 && m.language().rank(w) > 20000)
			{
				return null; // an unusual word is probably a name, so it isn't one of the general questions
			}
		}
		SageMeaning.Match intent = m.closestIntent(familiar);
		if (intent != null && intent.score >= INTENT_SCORE && intent.margin >= INTENT_MARGIN)
		{
			return byRules(intent.label, knowledge);
		}
		return null;
	}

	/** The rules that don't depend on a wiki page being named. */
	private Reply byRules(String text, SageKnowledge knowledge)
	{
		if (NAVIGATE.matcher(text).find())
		{
			Reply r = guide(text, knowledge);
			return r.navigate != null ? r : null;
		}
		String said = smallTalk(text, knowledge);
		if (said == null)
		{
			said = accountQuestion(text, knowledge);
		}
		return said == null ? null : Reply.say(said);
	}

	private String familiar(String text, SageKnowledge knowledge)
	{
		SageMeaning m = meaning;
		if (m == null)
		{
			return text;
		}
		Set<String> keep = new HashSet<>();
		for (String w : text.split(" "))
		{
			if (knowledge != null && knowledge.isNameWord(w))
			{
				keep.add(w);
			}
		}
		return m.familiarWords(text, keep);
	}

	/** The kind of fact a question asks about an entry: by rules first, then by meaning. */
	private Fact factFor(String text, SageKnowledge.Entry e)
	{
		Fact fact = detectFact(text);
		if (!applies(fact, e))
		{
			return null; // the page has no such thing, so tell them about it instead
		}
		SageMeaning m = meaning;
		if (fact != null || m == null)
		{
			return fact;
		}
		// Leave out the thing's own name, then see what the rest of the question means
		Set<String> name = new HashSet<>(SageKnowledge.tokens(SageKnowledge.normalize(e.t)));
		StringBuilder rest = new StringBuilder();
		for (String w : text.split(" "))
		{
			if (!name.contains(SageKnowledge.tokens(w).isEmpty() ? w : SageKnowledge.tokens(w).get(0)))
			{
				rest.append(w).append(' ');
			}
		}
		String words = rest.toString().trim();
		if (SageMeaning.contentWords(words).isEmpty())
		{
			return null;
		}
		String familiar = m.familiarWords(words, Collections.emptySet());
		fact = detectFact(familiar);
		fact = fact != null ? fact : m.closestFact(familiar, FACT_SCORE);
		return applies(fact, e) ? fact : null;
	}

	/** Items don't have a combat level and guilds aren't aggressive, whatever the wording suggests. */
	private static boolean applies(Fact fact, SageKnowledge.Entry e)
	{
		if (fact == null)
		{
			return true;
		}
		switch (fact)
		{
			case COMBAT:
				return e.field("combat") != null;
			case HITPOINTS:
				return e.field("hitpoints") != null;
			case MEMBERS:
				return e.field("members") != null;
			case DIFFICULTY:
				return e.field("difficulty") != null;
			case AGGRESSIVE:
			case STYLE:
				return "monster".equals(e.k);
			case ITEMS:
			case KILLS:
			case RECOMMENDED:
				return "quest".equals(e.k);
			default:
				return true;
		}
	}

	// ================================================================ Looking things up

	/** Only real questions about the world get a quote from a page that merely mentions the words. */
	private static final Pattern QUOTE_WORTHY = p("^(?:who|whos|what|whats|which|where|when|why|how many|how much|how old|how did|does|did|is there|are there|do)\\b");
	private static final Pattern PERSONAL = p("\\b(i|im|me|my|mine|we|you|your|youre)\\b");

	/** True if the passage has nearly all of the question's meaningful words, not just one or two. */
	private boolean covers(SageKnowledge.Passage passage, String text, SageKnowledge knowledge)
	{
		List<String> asked = new ArrayList<>(new java.util.LinkedHashSet<>(SageKnowledge.tokens(text)));
		asked.removeIf(w -> w.length() < 3 || SageKnowledge.STOP_WORDS.contains(w));
		if (asked.size() < 2)
		{
			return false;
		}
		Set<String> has = new HashSet<>(SageKnowledge.tokens(SageKnowledge.normalize(passage.entry.t + " " + passage.text)));
		int hits = 0;
		for (String w : asked)
		{
			hits += has.contains(w) ? 1 : 0;
		}
		return hits * 4 >= asked.size() * 3;
	}

	private String lookUp(String text, SageKnowledge knowledge)
	{
		SageKnowledge.Match match = knowledge.find(text);

		if (match.entry != null)
		{
			pendingChoices = Collections.emptyList();
			return answerAbout(match.entry, text);
		}

		// "where is it?" -> the last thing we talked about
		if (lastTopic != null && FOLLOW_UP.matcher(text).find() && match.others.isEmpty())
		{
			return answerAbout(lastTopic, text);
		}

		if (!match.others.isEmpty())
		{
			pendingChoices = match.others;
			pendingQuestion = text;
			stumped = true;
			List<String> titles = new ArrayList<>();
			for (SageKnowledge.Entry e : match.others)
			{
				titles.add(e.t);
			}
			return pick("I'm not certain what you mean. Did you mean ", "Hmm, do you mean ", "Perhaps you mean ", "Help an old man out: is it ", "I have a few scrolls that might fit. ", "Close to something I know. Could it be ", "Which one: ", "My ears aren't what they were. Did you say ")
				+ orList(titles) + "?";
		}

		// Last resort: search the text of every page
		SageKnowledge.Passage passage = QUOTE_WORTHY.matcher(text).find() && !PERSONAL.matcher(text).find() ? knowledge.searchText(text) : null;
		if (passage != null && covers(passage, text, knowledge))
		{
			lastTopic = passage.entry;
			lastFact = Fact.SUMMARY;
			return pick("Here's what my scrolls say about ", "I found this under ", "From the scroll on ")
				+ passage.entry.t + ": " + passage.text;
		}

		return lost(text, knowledge);
	}

	/** When nothing matched: say which word threw him, and offer a couple of things he can answer right now. */
	private String lost(String text, SageKnowledge knowledge)
	{
		stumped = true;
		String odd = null;
		int rarest = -1;
		SageMeaning m = meaning;
		for (String w : SageKnowledge.normalize(text).split(" "))
		{
			int rank = m == null ? w.length() : m.language().rank(w);
			if (w.length() > 3 && rank > rarest && !SageKnowledge.STOP_WORDS.contains(w))
			{
				rarest = rank;
				odd = w;
			}
		}
		String opening = odd != null && Say.chance(0.6)
			? pick("\"" + odd + "\" has me stumped.", "I've searched for \"" + odd + "\" and come up empty.", "Not one scroll mentions \"" + odd + "\" the way you mean it.",
				"You've lost me at \"" + odd + "\".", "Hmm, \"" + odd + "\"... no, nothing.", "What's this about \"" + odd + "\"? My scrolls don't say.")
			: pick("You've found a gap in my library.", "That one's beyond my scrolls, I think.", "I didn't quite follow that.", "Even sages get stumped.", "Hmm. I turned three scrolls upside down and still nothing.",
				"I'm not sure what you're after.", "Say that another way for me?", "My beard and I are both puzzled.");
		return opening + pick(" I could tell you ", " You could ask me ", " Ask me instead ", " Try me on ", " Things I do know: ") + idea(knowledge) + pick(", or ", ", or maybe ", " or ") + idea(knowledge) + ".";
	}

	/** Something the Sage can certainly answer, made up fresh from the scrolls each time. */
	private String idea(SageKnowledge knowledge)
	{
		if (toolbox != null && Say.chance(0.35))
		{
			return pick("what to kill at your level", "how to make some gold", "which quest to do next", "what your levels let you wear", "what you can cook", "what's near you",
				"where the nearest bank is", "a goal worth chasing");
		}
		List<SageKnowledge.Entry> all = knowledge.entries();
		for (int tries = 0; tries < 200; tries++)
		{
			SageKnowledge.Entry e = all.get(Say.number(all.size()));
			if (e.s == null || e.t.length() > 24 || e.t.matches(".*[(/\\d].*") || !onMembersWorld() && membersOnly(e) || e.qo)
			{
				continue;
			}
			switch (e.k == null ? "" : e.k)
			{
				case "monster":
					return pick("what " + e.t + " drops", "how to beat " + e.t, "where " + e.t + " lives");
				case "quest":
					return pick("what you get for " + e.t, "whether you can do " + e.t);
				case "place":
					return pick("the way to " + e.t, "what lives in " + e.t);
				case "topic":
					return "how " + e.t.toLowerCase(Locale.ROOT) + " works";
				case "item":
					if (e.r != null)
					{
						return "how to make " + e.t.toLowerCase(Locale.ROOT);
					}
					if (e.sb != null)
					{
						return "who sells " + e.t.toLowerCase(Locale.ROOT);
					}
					break;
				default:
					break;
			}
		}
		return "what drops dragon bones";
	}

	/** Reactions to how the player's doing or feeling, and to the Sage's own last answer. */
	private String reaction(String text)
	{
		String about = lastTopic == null ? "" : lastTopic.t;
		boolean asking = text.matches(".*\\b(how|what|whats|where|which|can|should|if|when|will|who|why|does|do i|is it)\\b.*");
		if (!asking && text.matches(".*\\b(i|just|finally) (got|found|pulled|received|hit) (a |an |the |my )?.*\\b(rare|drop|pet|purple|unique|gem drop)\\b.*|^(rare drop|got a drop|huge drop|big drop)$"))
		{
			return pick("Ooh, let's see it! Was it worth much?", "The gods of luck are with you today.", "Bank it before you do anything silly!", "Ha! That's the feeling we all grind for.", "Congratulations! May the next one be sooner.",
				"Quick, screenshot it. Nobody ever believes these stories.");
		}
		if (!asking && text.matches(".*\\b(i|just|finally) (just |finally )?(levell?ed( up)?|got (a |my )?(level|lvl)( up)?|dinged|hit (level )?\\d+|reached (level )?\\d+|got (to )?\\d+ [a-z]+)\\b.*|^(level up|lvl up|ding)$"))
		{
			return pick("Gz! Do I hear fireworks?", "Another level! Your old self would be proud.", "Splendid work. What's the next target?", "Up you go! Ask me for a goal if you want another.", "Congratulations! Those levels add up.",
				"Well earned. Numbers go up, spirits go up.");
		}
		if (text.matches(".*\\b(i|just|finally) (just |finally )?(beat|finished|completed|did|killed|defeated|done with|cleared)\\b.*") && !asking)
		{
			SageKnowledge.Match match = wiki == null ? null : wiki.find(text);
			String deed = match == null || match.entry == null ? "that" : match.entry.t;
			if (match != null && match.entry != null)
			{
				lastTopic = match.entry;
			}
			return pick("You beat " + deed + "? Bravo!", "Well done! " + (deed.equals("that") ? "That" : deed) + " is no small thing.", "I'll write it in the scrolls: today, " + deed + " fell.", "Ha! Never doubted you. Well, once.",
				"Magnificent. Now, what's next?", "One more tale for the tavern. Congratulations!");
		}
		if (text.matches(".*\\b(i )?(hate|cant stand|sick of|fed up with|done with|quitting|want to quit) (this|the|osrs|runescape|my|that)\\b.*|^(this game sucks|this sucks|i quit|im done|so annoying|this is annoying|ugh+|argh+)$"))
		{
			return pick("One of those days, is it? Put the kettle on; Gielinor can wait.", "Even I throw a scroll across the room sometimes. Want something easy to do instead?", "Take a breather. The goblins aren't going anywhere.",
				"Sounds like time for a change of scenery. Ask me for a goal and we'll find something fun.", "It'll pass. What went wrong?");
		}
		if (text.matches("^(you are |youre |ur |thats |that is |this is )?(wrong|incorrect|not right|not true|false|inaccurate|nonsense|bs|bad info)( .*)?$|^(no )?(thats|that is|youre|you are) (wrong|not right|not true|not what i (asked|meant)|incorrect)\\b.*"))
		{
			String t = about.isEmpty() ? "" : " about " + about;
			return pick("Then I stand corrected. What did you mean?", "Hmm, I may have grabbed the wrong scroll" + t + ". Try giving me the exact name?", "Could be! The wiki's my source, and I can misread a question. Say it another way?",
				"My apologies. Tell me what you were after and I'll look again.", "Even good scrolls get smudged. What should I have said" + t + "?");
		}
		if (text.matches("^(i )?(dont|do not|didnt) (get|understand|follow)( it| that| you| this)?$|^(huh|what|wdym|what do you mean|confused|im confused|that (doesnt|makes no|does not) (make )?(any )?sense|makes no sense|explain|come again|say what)$"))
		{
			if (lastTopic != null && wiki != null)
			{
				return pick("Let me try again. ", "Put another way: ", "Sorry, I ramble. ", "From the top, then. ") + overview(lastTopic);
			}
			return pick("Which part lost you?", "I'll be plainer. What would you like to know?", "Ask me again and I'll keep it simple.");
		}
		if (text.matches("^(really|fr|for real|seriously|srsly|no way|are you sure|you sure|is that true|honestly|swear|sure about that|u sure)$"))
		{
			return pick("So say the scrolls!", "Truly.", "Would this beard lie to you?", "I read it twice, just to be certain.", "Every word, straight from the wiki.", "I was surprised too.");
		}
		if (text.matches("^(ok|okay|alright|cool|nice|great|sweet|aight|sick)( (ok|okay|cool|nice|great|then|bro|bud|man|dude|sage|thanks|sounds good|got it|bet))+$"))
		{
			return pick("Right then! What's next?", "Good, good. Anything else?", "Onward!", "You know where to find me.", "Splendid. Off to work, or another question?", "Glad that's settled.");
		}
		if (text.matches("^(thanks|thank you|thx|cheers|ty|tysm|appreciate it|much appreciated)( .{1,12})?$"))
		{
			return pick("Any time!", "That's what the scrolls are for.", "Glad I could help.", "Think nothing of it.", "You're welcome. Mind how you go!", "The pleasure's mine, truly.", "Of course! Come back whenever you're curious.",
				"Happy to earn my keep.", "Don't mention it. Well, mention it to other wizards.");
		}
		if (text.matches("^(im|i am|feeling|so) (so |really |very )?(lost|stuck|confused|clueless|new|a noob|a beginner|new to this( game)?|new here)$"))
		{
			return pick("Everyone starts somewhere. Ask me for a goal and we'll go from there.", "Then you've come to the right wizard. Shall I suggest a quest, or something to fight?", "No shame in it! Try \"what should I do next?\"",
				"Stick with me. Tell me what you enjoy: fighting, skilling or questing?");
		}
		if (text.matches("^(never ?mind|nvm|forget it|forget about it|doesnt matter|nm)$"))
		{
			pendingChoices = Collections.emptyList();
			return pick("As you like. I'm here if it comes back to you.", "Forgotten already!", "No harm done.", "Consider it un-asked.", "Fair enough. Something else?");
		}
		return null;
	}

	// ================================================================ Telling, without repeating

	private static final class Told
	{
		final Set<String> sentences = new HashSet<>();
		long when;
	}

	private final Map<String, Told> told = new HashMap<>();
	private static final long FORGET_AFTER = 20 * 60_000L;

	/** What the scrolls say about something. Asked again soon after, he goes on to the parts he hasn't mentioned yet. */
	String tell(SageKnowledge.Entry e)
	{
		long now = System.currentTimeMillis();
		Told t = told.get(e.t);
		if (t == null || now - t.when > FORGET_AFTER)
		{
			t = new Told();
			told.put(e.t, t);
		}
		t.when = now;
		if (t.sentences.isEmpty())
		{
			t.sentences.addAll(sentences(e.s));
			return overview(e);
		}
		List<String> next = new ArrayList<>();
		int length = 0;
		for (String sentence : sentences(e.x))
		{
			if (!t.sentences.contains(sentence) && sentence.length() > 20 && (next.isEmpty() || length + sentence.length() < 300))
			{
				next.add(sentence);
				length += sentence.length();
			}
			if (next.size() == 2)
			{
				break;
			}
		}
		if (next.isEmpty())
		{
			told.remove(e.t);
			return pick("I've told you all I know about " + e.t + ". In short: ", "Back to the start on " + e.t + ". ", "That's my whole scroll on " + e.t + ", so here it is again. ") + overview(e);
		}
		t.sentences.addAll(next);
		return pick("What else... ", "On " + e.t + ", there's more. ", "I didn't mention this about " + e.t + ". ", "Reading on: ", "The scroll continues. ", "Another thing about " + e.t + ". ", "Digging deeper: ") + String.join(" ", next);
	}

	/** "The page lists the various rules..." makes no sense when spoken aloud. */
	private static final Pattern ABOUT_THE_PAGE = p("(?<=[.!?]\\s)[^.!?]*\\b([Tt]h(?:e|is) (?:page|article|table|list|section)|listed below|see below|shown below|the following)\\b[^.!?]*[.!?]");

	private static List<String> sentences(String text)
	{
		return text == null ? Collections.emptyList() : Arrays.asList(ABOUT_THE_PAGE.matcher(text).replaceAll("").trim().split("(?<=[.!?])(?<!e\\.g\\.|i\\.e\\.)\\s+(?=[A-Z\"'])"));
	}

	private static Fact detectFact(String text)
	{
		for (Object[] f : FACTS)
		{
			if (((Pattern) f[1]).matcher(text).find())
			{
				return (Fact) f[0];
			}
		}
		return null;
	}

	/** Answers about an entry, using the kind of fact the question asks for. */
	private String answerAbout(SageKnowledge.Entry e, String text)
	{
		suggestedPlaces = Collections.emptyList();
		Fact fact = factFor(text == null ? "" : text, e);
		lastTopic = e;
		lastFact = fact == null ? Fact.SUMMARY : fact;
		return answerFact(e, lastFact);
	}

	/** Words the answer for one fact, falling back to a summary when the scrolls don't say. */
	private String answerFact(SageKnowledge.Entry e, Fact fact)
	{
		String t = e.t;
		String kind = e.k == null ? "" : e.k;
		String value;
		switch (fact)
		{
			case WHERE:
				if ((value = e.field("location")) != null)
				{
					return pick("You'll find " + t + " at " + value + ".", t + " can be found at " + value + ".", t + "? Look around " + value + ".", "Head for " + value + "; that's where " + t + " is.",
						"Last I read, " + t + " was at " + value + ".", value + ". Can't miss it.") + navHint(e);
				}
				if ((value = areaNames(e)) != null)
				{
					return pick(t + " can be found around " + value + ".", "Look for " + t + " in " + value + ".", "You'll find " + t + " at " + value + ".", "Try one of these: " + value + ".",
						t + " turns up in " + value + ".", "Plenty of " + t + " around " + value + ".") + navHint(e);
				}
				if (kind.equals("quest") && (value = e.field("start")) != null)
				{
					return pick("To start " + t + ": ", t + " begins here: ") + value + navHint(e);
				}
				if (kind.equals("item") && (e.d != null && !e.d.isEmpty() || e.sb != null || e.r != null))
				{
					String shop = e.sb == null ? null : expert.answer("where can i buy " + t.toLowerCase(Locale.ROOT), wiki, toolbox);
					String made = e.r == null ? null : expert.answer("how do i make " + t.toLowerCase(Locale.ROOT), wiki, toolbox);
					String dropped = e.d == null || e.d.isEmpty() ? null : dropsAnswer(e);
					return shop != null ? shop + (dropped == null ? "" : pick(" Or fight for it: ", " Monsters carry it too. ", " Prefer a fight? ") + dropped) : dropped != null ? dropped : made != null ? made : missing("where to find " + t, e);
				}
				if (e.p != null && !e.p.isEmpty())
				{
					return pick(t + " is on the map, though my scrolls don't name the spot. Say \"take me there\" and I'll show you.",
						"I can't name the spot, but I know where " + t + " is. Say \"take me there\".");
				}
				return missing("where to find " + t, e);
			case EXAMINE:
				return (value = e.field("examine")) != null
					? pick("Its examine text reads: \"" + value + "\"", "\"" + value + "\", or so the examine says.")
					: missing("the examine text of " + t, e);
			case MEMBERS:
				if ((value = e.field("members")) == null)
				{
					return missing("whether " + t + " is members-only", e);
				}
				return value.toLowerCase(Locale.ROOT).startsWith("y")
					? pick(t + " is members-only.", "Members only, I'm afraid. " + t + " needs membership.")
					: pick(t + " is free-to-play.", "Good news: " + t + " is available to free players.");
			case TRADEABLE:
				if ((value = e.field("tradeable")) == null)
				{
					return missing("whether " + t + " can be traded", e);
				}
				return value.toLowerCase(Locale.ROOT).startsWith("y")
					? pick(t + " can be traded.", "Yes, " + t + " is tradeable.")
					: pick(t + " can't be traded.", "No, " + t + " is untradeable.");
			case WEIGHT:
				return (value = e.field("weight")) != null
					? pick(t + " weighs " + value + " kg.", "It weighs " + value + " kg.")
					: missing("how heavy " + t + " is", e);
			case COMBAT:
				if ((value = e.field("combat")) == null)
				{
					return missing("the combat level of " + t, e);
				}
				return pick(t + " is combat level " + value + ".", "Combat level " + value + ".", "Level " + value + ", that one.", "My scrolls have " + t + " at level " + value + ".", t + "? Level " + value + ".") + compareCombat(value);
			case HITPOINTS:
				return (value = e.field("hitpoints")) != null
					? pick(t + " has " + value + " hitpoints.", "It has " + value + " hitpoints.", value + " hitpoints stand between you and the loot.", "You'll be chewing through " + value + " hitpoints.",
						value + ", if my scroll's right.", "Count on " + value + " hitpoints.")
					: missing("how many hitpoints " + t + " has", e);
			case SLAYER:
				if ((value = e.field("slaylvl")) == null)
				{
					return kind.equals("monster") ? t + " doesn't need a Slayer level to fight." : missing("a Slayer level for " + t, e);
				}
				return pick("You need " + value + " Slayer to fight " + t + ".", t + " needs " + value + " Slayer.",
					"Slayer " + value + " is required for " + t + ".") + compareSkill("Slayer", value);
			case AGGRESSIVE:
				if ((value = e.field("aggressive")) == null)
				{
					return missing("whether " + t + " is aggressive", e);
				}
				return value.toLowerCase(Locale.ROOT).startsWith("y")
					? pick(t + " is aggressive, so it'll attack you on sight.", "Yes, " + t + " will attack first. Stay sharp.")
					: pick(t + " isn't aggressive; it won't attack unless you do.", "No, " + t + " leaves you alone unless provoked.");
			case STYLE:
				String weak = SageExpert.weakness(e);
				value = e.field("attack style");
				if (value == null && weak == null)
				{
					return missing("how " + t + " fights", e);
				}
				return (weak == null ? "" : weak + " ") + (value == null ? "" : pick(t + " attacks with " + value + ".", "It fights with " + value + ".", "Expect " + value.toLowerCase(Locale.ROOT) + " attacks from it.",
					"As for how it hits you: " + value.toLowerCase(Locale.ROOT) + "."));
			case LENGTH:
				return (value = e.field("length")) != null
					? pick(t + " is " + value.toLowerCase(Locale.ROOT) + " in length.", "Length: " + value + ".")
					: missing("how long " + t + " takes", e);
			case DIFFICULTY:
				return (value = e.field("difficulty")) != null
					? pick(t + " is rated " + value + ".", "Difficulty: " + value + ".")
					: missing("how hard " + t + " is", e);
			case ITEMS:
				if ((value = e.field("items")) != null)
				{
					return pick("For " + t + ", bring: ", "Pack these for " + t + ": ", "You'll need: ") + value;
				}
				return kind.equals("quest") ? t + " doesn't need any items up front." : missing("what to bring for " + t, e);
			case KILLS:
				if ((value = e.field("kills")) != null)
				{
					return pick("During " + t + " you'll fight: ", "Expect to face: ", "Fights in " + t + ": ") + value;
				}
				return kind.equals("quest") ? pick("You won't need to fight anything in " + t + ".", "No fighting needed in " + t + ".") : missing("what you fight in " + t, e);
			case RECOMMENDED:
				return (value = e.field("recommended")) != null
					? pick("Recommended for " + t + ": ", "Good to have for " + t + ": ") + value
					: missing("recommendations for " + t, e);
			case START:
				return (value = e.field("start")) != null
					? pick("To start " + t + ": " + value, t + " begins like this: " + value) + navHint(e)
					: answerFact(e, Fact.WHERE);
			case REQUIREMENTS:
				if (!kind.equals("quest"))
				{
					return summaryOf(e);
				}
				value = e.field("requirements");
				String base = value == null ? t + " has no quest or skill requirements." : t + " requires: " + value + ".";
				return toolbox != null ? base + " " + toolbox.questReadiness(e) : base;
			case DROPS:
				return dropsAnswer(e);
			case QUEST_OF_ITEM:
				if ((value = e.field("quest")) == null || value.equalsIgnoreCase("no"))
				{
					return kind.equals("item") ? t + " isn't tied to any quest." : summaryOf(e);
				}
				return pick(t + " is used in " + value + ".", t + " is part of " + value + ".");
			case SUMMARY:
			default:
				return summaryOf(e);
		}
	}

	private String summaryOf(SageKnowledge.Entry e)
	{
		return tell(e);
	}

	private String overview(SageKnowledge.Entry e)
	{
		StringBuilder out = new StringBuilder(e.s != null ? String.join(" ", sentences(e.s)) : e.t + ".");
		String kind = e.k == null ? "" : e.k;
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

	/** Everything else the scrolls hold about an entry, for "tell me more". */
	private String details(SageKnowledge.Entry e)
	{
		StringBuilder out = new StringBuilder();
		if (e.x != null && e.s != null && e.x.length() > e.s.length())
		{
			String rest = e.x.startsWith(e.s) ? e.x.substring(e.s.length()).trim() : e.x;
			if (!rest.isEmpty())
			{
				out.append(rest.length() > 400 ? rest.substring(0, 400).replaceAll("\\s\\S*$", "") + "..." : rest);
			}
		}
		String[][] labels = {
			{"examine", "Examine"}, {"members", "Members"}, {"combat", "Combat level"}, {"hitpoints", "Hitpoints"},
			{"slaylvl", "Slayer level"}, {"attack style", "Attack style"}, {"aggressive", "Aggressive"},
			{"location", "Location"}, {"spawns", "Found in"}, {"difficulty", "Difficulty"}, {"length", "Length"},
			{"tradeable", "Tradeable"}, {"weight", "Weight"}, {"quest", "Quest"}, {"race", "Race"}, {"shop", "Shop"},
		};
		for (String[] l : labels)
		{
			appendFact(out, l[1], e.field(l[0]));
		}
		if (e.d != null && !e.d.isEmpty())
		{
			appendFact(out, "Dropped by", join(e.d, 4));
		}
		String text = out.toString().trim();
		return text.isEmpty()
			? pick("That's all my scrolls hold on " + e.t + ".", "I've told you everything I know about " + e.t + ".")
			: pick("More on " + e.t + ": ", "Let me see... ", "") + text;
	}

	private String missing(String what, SageKnowledge.Entry e)
	{
		stumped = true;
		return pick("My scrolls don't say " + what + ". ", "I can't find " + what + " in my scrolls. ") + summaryOf(e);
	}

	private String navHint(SageKnowledge.Entry e)
	{
		if (e.p == null || e.p.isEmpty() || random.nextInt(3) != 0)
		{
			return "";
		}
		return pick(" Say \"take me there\" and I'll show you the way.", " I can guide you there if you like.",
			" Want directions? Say \"take me there\".");
	}

	private String compareCombat(String monsterLevel)
	{
		Integer level = firstNumber(monsterLevel);
		if (toolbox == null || level == null)
		{
			return "";
		}
		int mine = toolbox.combatLevel();
		if (level > mine + 20)
		{
			return " That's well above your " + mine + "; tread carefully.";
		}
		if (level < mine - 20)
		{
			return " You're level " + mine + ", so it shouldn't trouble you.";
		}
		return " You're level " + mine + ", a fair match.";
	}

	private String compareSkill(String skill, String needed)
	{
		if (toolbox == null)
		{
			return "";
		}
		Integer need = firstNumber(needed);
		Integer have = toolbox.level(skill);
		if (need == null || have == null)
		{
			return "";
		}
		return have >= need ? " You have " + have + ", so you're good to go." : " You have " + have + ", so not yet.";
	}

	// ================================================================ Navigation requests

	/** "Take me to Lumbridge", "show me the way" (to the last topic). */
	private Reply guide(String text, SageKnowledge knowledge)
	{
		// "take me there" / "take me to the chickens" right after a recommendation
		if (!suggestedPlaces.isEmpty())
		{
			// A place, monster or person named outright wins over whatever was suggested before
			boolean elsewhere = namesSomethingElse(text);
			int index = chooseSuggestion(text);
			if (index < 0 && !elsewhere && (GO_THERE.matcher(text).matches() || text.matches(".*\\b(there|it|that one|that place)$")))
			{
				index = 0;
			}
			if (index >= suggestedPlaces.size())
			{
				return Reply.say(pick("I only suggested ", "There were just ", "I named only ") + suggestedPlaces.size() + (suggestedPlaces.size() == 1 ? " place." : " places."));
			}
			if (index >= 0)
			{
				lastTopic = suggestedPlaces.get(index);
				return Reply.guideTo(reachable(suggestedPlaces.get(index)));
			}
		}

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
				List<String> titles = new ArrayList<>();
				for (SageKnowledge.Entry e : match.others)
				{
					titles.add(e.t);
				}
				return Reply.say(pick("Which place do you mean? Perhaps ", "Where exactly? Maybe ", "Do you mean ") + orList(titles) + "?");
			}
			return Reply.say(pick("Where to, traveller? Try \"take me to Lumbridge\" or \"show me the way to Hans\".",
				"Take you where? Name a place, person or monster, like \"take me to Varrock\".",
				"I'd love to guide you, but where to? Try \"lead me to the Grand Exchange\"."));
		}
		lastTopic = target;
		if ((target.p == null || target.p.isEmpty()) && target.d != null)
		{
			// An item: guide to the first monster that drops it and has a known location
			for (String source : target.d)
			{
				SageKnowledge.Entry dropper = knowledge.byTitle(source.replaceAll("\\s*\\(.*\\)$", ""));
				if (dropper != null && dropper.p != null && !dropper.p.isEmpty())
				{
					return Reply.guideTo(reachable(dropper));
				}
			}
		}
		if (target.np)
		{
			String area = areaNames(target);
			String where = area != null ? area : target.field("location");
			return Reply.say(pick("There's no path I can draw to " + target.t + ". ", "My map has no walkable route to " + target.t + ". ",
				"I can't mark a trail to " + target.t + ", I'm afraid. ")
				+ (where != null ? "My scrolls place it here: " + where + "." : summaryOf(target)));
		}
		if (target.p == null || target.p.isEmpty())
		{
			return Reply.say(pick("I know of " + target.t + ", but my scrolls don't say where to find it on the map.",
				"My scrolls mention " + target.t + ", but not where it lies."));
		}
		return Reply.guideTo(reachable(target));
	}

	// ================================================================ The player's account

	private String accountQuestion(String text, SageKnowledge knowledge)
	{
		if (toolbox == null)
		{
			return null;
		}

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

		if (MY_COMBAT.matcher(text).find())
		{
			return pick("You're combat level ", "Your combat level is ") + toolbox.combatLevel() + ".";
		}
		if (MY_TOTAL.matcher(text).find())
		{
			return pick("Your total level is ", "Total level: ") + toolbox.totalLevel() + ".";
		}
		Matcher level = MY_LEVEL.matcher(text);
		if (level.find())
		{
			for (int g = 1; g <= level.groupCount(); g++)
			{
				if (level.group(g) != null)
				{
					String answer = toolbox.skillLevel(level.group(g));
					if (answer != null)
					{
						return answer;
					}
				}
			}
		}
		if (MY_QP.matcher(text).find())
		{
			return pick("You have ", "You've earned ") + toolbox.questPoints() + " quest points.";
		}
		if (WHERE_AM_I.matcher(text).matches())
		{
			return toolbox.whereAmI();
		}
		if (MY_NAME.matcher(text).find())
		{
			String name = toolbox.playerName();
			return name == null ? pick("I don't know your name yet, traveller.", "You haven't told me your name!")
				: pick("You're " + name + ", of course!", "Your name is " + name + ". I never forget a face... or a username.");
		}
		if (MY_VALUE.matcher(text).find())
		{
			String where = text.contains("inventory") ? "inventory" : text.matches(".*\\b(gear|equipment)\\b.*") ? "equipment" : "bank";
			long value = toolbox.itemsValue(where);
			if (value < 0)
			{
				return pick("Open your bank once so I can see what's inside, then ask me again.", "I haven't seen your bank yet. Open it once and ask again.", "Show me your bank first (just open it) and I'll tell you.");
			}
			String gp = String.format("%,d", value);
			return pick("Your " + where + " is worth about " + gp + " coins on the Grand Exchange.",
				"By GE prices, your " + where + " comes to roughly " + gp + " gp.", "About " + gp + " coins' worth, by my count.");
		}
		if (MY_ITEMS.matcher(text).find())
		{
			String where = text.contains("bank") ? "bank"
				: text.matches(".*\\b(gear|equipment|wearing|using)\\b.*") ? "equipment" : "inventory";
			Map<String, Integer> list = toolbox.items(where);
			if (list == null)
			{
				return pick("Open your bank once so I can see what's inside, then ask me again.", "I haven't seen your bank yet. Open it once and ask again.", "Show me your bank first (just open it) and I'll tell you.");
			}
			if (list.isEmpty())
			{
				return where.equals("equipment") ? pick("You're not wearing anything!", "Not a stitch of gear on you!")
					: pick("Your " + where + " is empty.", "Nothing in your " + where + " at all.");
			}
			List<String> names = new ArrayList<>();
			for (Map.Entry<String, Integer> i : list.entrySet())
			{
				names.add(i.getValue() > 1 ? i.getKey() + " x" + String.format("%,d", i.getValue()) : i.getKey());
			}
			long value = toolbox.itemsValue(where);
			String worth = value > 0 ? " Worth about " + String.format("%,d", value) + " coins." : "";
			return (where.equals("equipment") ? pick("You're wearing: ", "Your gear: ") : pick("In your " + where + ": ", "Your " + where + " holds: "))
				+ join(names, 10) + "." + worth;
		}
		// "how do I make money?" and "what should I kill for money?" -> a plan that fits the player
		if (MONEY_PLAN.matcher(text).find())
		{
			String combatMoney = suggestMonsters(knowledge, "for money", true);
			Map<SageKnowledge.Entry, String> fights = new LinkedHashMap<>();
			if (combatMoney != null)
			{
				for (int i = 0; i < suggestedPlaces.size(); i++)
				{
					fights.put(suggestedPlaces.get(i), i < suggestedLabels.size() ? suggestedLabels.get(i) : "");
				}
			}
			Map<SageKnowledge.Entry, String> places = new LinkedHashMap<>();
			String plan = SageGuides.moneyPlan(toolbox, combatMoney, fights, knowledge, places,
				text.matches(".*\\b(kill|fight|slay|monsters?|combat)\\b.*"));
			return plan + offerToGuide(places);
		}
		Matcher training = TRAINING.matcher(text);
		if (training.find())
		{
			String skill = null;
			for (int g = 1; g <= training.groupCount() && skill == null; g++)
			{
				skill = training.group(g);
			}
			// a level range like "1 to 10" without a skill means combat
			if (skill != null && skill.matches("\\d+|to|from|up|it|them|my|the"))
			{
				skill = null;
			}
			if (skill == null)
			{
				Matcher named = SKILL_NAME.matcher(text);
				skill = named.find() ? named.group(1) : null;
			}
			Map<SageKnowledge.Entry, String> places = new LinkedHashMap<>();
			String plan = SageGuides.trainingPlan(toolbox, skill, knowledge, places);
			if (plan != null)
			{
				return plan + offerToGuide(places);
			}
		}
		if (KILL_SUGGESTION.matcher(text).find())
		{
			return suggestMonsters(knowledge, text, false);
		}
		if (TRAIN_SUGGESTION.matcher(text).find())
		{
			String lowest = toolbox.lowestSkill();
			return lowest == null ? null
				: "Your lowest skill is " + lowest + ". Raising it lifts your total level fastest. Ask me what to kill, or which quests you can do, for other ideas.";
		}
		if (BORED.matcher(text).find())
		{
			return pick("Bored? Never! ", "Let's find you an adventure. ", "") + toolbox.doableQuests()
				+ " Or ask me \"what should I kill?\" for a good fight.";
		}
		if (DOABLE_QUESTS.matcher(text).find())
		{
			String answer = toolbox.doableQuests();
			if (answer != null)
			{
				return answer;
			}
		}

		Matcher canDo = CAN_I_DO.matcher(text);
		if (canDo.find())
		{
			String name = null;
			for (int g = 1; g <= canDo.groupCount() && name == null; g++)
			{
				name = canDo.group(g);
			}
			SageKnowledge.Match match = knowledge.find(name);
			SageKnowledge.Entry entry = match.entry;
			if (entry == null && lastTopic != null && FOLLOW_UP.matcher(name).find())
			{
				entry = lastTopic;
			}
			if (entry != null && "quest".equals(entry.k))
			{
				lastTopic = entry;
				lastFact = Fact.REQUIREMENTS;
				return toolbox.questReadiness(entry);
			}
			if (entry != null && "monster".equals(entry.k))
			{
				lastTopic = entry;
				lastFact = Fact.COMBAT;
				String slayer = entry.field("slaylvl");
				return (slayer != null ? "You need " + slayer + " Slayer for " + entry.t + "." + compareSkill("Slayer", slayer) + " " : "")
					+ answerFact(entry, Fact.COMBAT);
			}
		}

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
				else if (match.entry != null)
				{
					return null; // a "worth" question about something that isn't an item
				}
			}
			String answer = toolbox.price(item);
			return answer != null ? answer : "I can't find a Grand Exchange price for " + item + ".";
		}
		return null;
	}

	private static final Pattern MONEY_PLAN = p(
		"\\b(make|making|earn|earning|get|getting) (some |more |good |quick |easy )?(money|gp|gold|cash|coins|bank)\\b"
			+ "|\\bmoney ?making\\b|\\b(get|become) rich\\b|\\bneed (some )?(money|gp|cash|gold)\\b"
			+ "|\\b(kill|do|fight|farm) for (money|gp|profit|cash|gold)\\b|\\b(best|good|easy) (money|gp)\\b"
			+ "|\\bmoney (method|methods|maker|makers)\\b|\\bhow (do|can|should) i (get|make) (money|gp|gold)\\b");
	private static final Pattern TRAINING = p(
		"\\bhow (?:do|should|can|would|does) (?:i|you|one) (?:train|level|get better at|improve|raise) (?:my |your )?([a-z]+)"
			+ "|\\bhow to (?:train|level) (?:my )?([a-z]+)"
			+ "|\\bwhere (?:should|do|can) (?:i|you) (?:train|level) (?:my |your )?([a-z]+)"
			+ "|\\btrain(?:ing)? (?:guide|spot|spots|method|methods|route|plan) for (?:my )?([a-z]+)"
			+ "|\\bbest (?:way|place|spot) to (?:train|level) (?:my )?([a-z]+)"
			+ "|\\b([a-z]+) training (?:guide|spot|spots|route|plan|tips)\\b"
			+ "|\\bhow (?:should|do) i train\\b|\\btrain(?:ing)? (?:from )?\\d+ ?(?:to )?\\d+");
	private static final Pattern SKILL_NAME = p(
		"\\b(attack|strength|defence|hitpoints|ranged|magic|prayer|fishing|woodcutting|mining|cooking|firemaking"
			+ "|smithing|crafting|runecraft|melee|combat)\\b");
	private static final Pattern MONEY_GOAL = p("\\b(money|gp|gold|profit|profitable|loot|drops|cash|coins|rich|moneymaking|money making)\\b");
	private static final Pattern XP_GOAL = p("\\b(xp|experience|level up|leveling|levelling|train|training|exp)\\b");
	private static final Pattern WILDERNESS_OK = p("\\b(wilderness|pvp|risky|dangerous)\\b");
	private static final Pattern BOSSES_OK = p("\\b(boss|bosses)\\b");

	/**
	 * Monsters that suit the player: around their combat level, within their Slayer level, free-to-play
	 * on free worlds, not bosses or in the Wilderness unless asked, closer ones first. "For money" ranks
	 * by drop value at Grand Exchange prices; "for xp" by hitpoints.
	 */
	private String suggestMonsters(SageKnowledge knowledge, String text, boolean compact)
	{
		int combat = toolbox.combatLevel();
		Integer slayer = toolbox.level("Slayer");
		boolean members = toolbox.membersWorld();
		boolean money = MONEY_GOAL.matcher(text).find();
		boolean xp = !money && XP_GOAL.matcher(text).find();
		boolean wildernessOk = WILDERNESS_OK.matcher(text).find();
		boolean bossesOk = BOSSES_OK.matcher(text).find();
		int[] here = toolbox.location();
		Gear gear = toolbox.gear();
		int gearLimit = gear == null || gear.comfortableLevel < 0 ? Integer.MAX_VALUE : gear.comfortableLevel;

		List<SageKnowledge.Entry> fits = new ArrayList<>();
		Map<SageKnowledge.Entry, SageKnowledge.Area> spot = new HashMap<>(); // where to fight each one
		for (SageKnowledge.Entry e : knowledge.entries())
		{
			if (!"monster".equals(e.k) || e.field("spawns") == null)
			{
				continue;
			}
			Integer level = firstNumber(e.field("combat"));
			// Never above what your combat level and your best usable gear can handle
			int highest = Math.min(bossesOk ? combat + 40 : combat + 5, bossesOk ? gearLimit + 30 : gearLimit);
			if (level == null || level > highest || level < Math.max(2, combat - 25))
			{
				continue;
			}
			if (bossesOk && e.field("boss") == null)
			{
				continue; // asked for bosses: only bosses
			}
			Integer need = firstNumber(e.field("slaylvl"));
			if (need != null && (slayer == null || slayer < need))
			{
				continue;
			}
			String m = e.field("members");
			if (!members && (m == null || m.toLowerCase(Locale.ROOT).startsWith("y")))
			{
				continue;
			}
			if (!bossesOk && e.field("boss") != null)
			{
				continue;
			}
			// Somewhere this player can fight it, e.g. not Body Golems in Camdozaal before Below Ice Mountain
			SageKnowledge.Area area = nearestArea(here, openAreas(knowledge, e, wildernessOk));
			if (area == null)
			{
				continue;
			}
			spot.put(e, area);
			fits.add(e);
		}
		if (fits.isEmpty())
		{
			if (compact)
			{
				return null;
			}
			if (bossesOk)
			{
				return pick("No boss suits you yet at combat level " + combat + ". Train up a little and ask me again!",
					"Bosses would flatten you at combat " + combat + ", I'm afraid. Let's build you up first.");
			}
			return pick("I can't think of a good match for combat level " + combat + " right now. Try a Slayer master for a task!",
				"Nothing in my scrolls fits combat " + combat + " and your gear just now. A Slayer task is a fine alternative.");
		}

		// Score: closer is better; then the goal decides
		Map<SageKnowledge.Entry, Integer> distance = new HashMap<>();
		Map<SageKnowledge.Entry, Long> lootValue = new HashMap<>();
		Map<SageKnowledge.Entry, Double> score = new HashMap<>();
		for (SageKnowledge.Entry e : fits)
		{
			int d = distanceTo(here, spot.get(e).p);
			distance.put(e, d);
			double value = -Math.min(d, 3000) / 100.0; // each 100 tiles away costs a point
			if (money)
			{
				long loot = expectedLoot(knowledge, e);
				lootValue.put(e, loot);
				// Money per hour, roughly: loot per kill divided by how long a kill takes (its hitpoints)
				Integer hp = firstNumber(e.field("hitpoints"));
				value += loot * 3.0 / Math.max(10, hp == null ? 40 : hp);
			}
			else if (xp)
			{
				Integer hp = firstNumber(e.field("hitpoints"));
				value += hp == null ? 0 : hp / 5.0;
			}
			else
			{
				value += random.nextDouble() * 6; // a little variety for a plain "what should I kill?"
			}
			score.put(e, value);
		}
		if (money && lootValue.values().stream().anyMatch(v -> v > 0))
		{
			fits.removeIf(e -> lootValue.getOrDefault(e, 0L) <= 0); // nothing worth selling, as far as the scrolls know
		}
		fits.sort((a, b) -> Double.compare(score.get(b), score.get(a)));

		List<String> names = new ArrayList<>();
		for (SageKnowledge.Entry e : fits.subList(0, Math.min(4, fits.size())))
		{
			StringBuilder line = new StringBuilder(e.t).append(" (level ").append(firstNumber(e.field("combat")));
			line.append(", ").append(spot.get(e).n);
			int d = distance.get(e);
			if (d < 60)
			{
				line.append(", nearby");
			}
			if (money && lootValue.getOrDefault(e, 0L) > 0)
			{
				line.append(", ~").append(String.format("%,d", lootValue.get(e))).append(" gp a kill");
			}
			if (xp && e.field("hitpoints") != null)
			{
				line.append(", ").append(firstNumber(e.field("hitpoints"))).append(" hp");
			}
			names.add(line.append(")").toString());
		}
		lastTopic = fits.get(0);
		lastFact = Fact.WHERE;
		Map<SageKnowledge.Entry, String> shown = new LinkedHashMap<>();
		for (SageKnowledge.Entry e : fits.subList(0, Math.min(compact ? 3 : 4, fits.size())))
		{
			shown.put(e, e.t + " " + spot.get(e).n);
		}
		suggestedPlaces = new ArrayList<>(shown.keySet());
		suggestedLabels = new ArrayList<>(shown.values());
		if (compact)
		{
			return pick("Fights that pay at your level: ", "For combat money: ", "Worth fighting for coin: ") + join(names, 3) + ".";
		}

		String goal = money ? " for money" : xp ? " for xp" : "";
		String notes = members ? "" : " Free-to-play only, since you're on a free world.";
		if (gear != null && gear.description != null)
		{
			notes += " I've matched them to " + gear.description + ".";
		}
		if (!wildernessOk && !bossesOk)
		{
			notes += " I've left out the Wilderness and bosses.";
		}
		else if (!wildernessOk)
		{
			notes += " I've left out the Wilderness.";
		}
		else if (!bossesOk)
		{
			notes += " I've left out bosses.";
		}
		return pick("For combat level " + combat + goal + ", try ", "Good fights for you" + goal + ": ",
			"At level " + combat + goal + ", I'd suggest ")
			+ join(names, 4) + "." + notes + offerToGuide(shown);
	}

	/** Expected Grand Exchange value of one kill's drops (rarity x price), from the drop tables we store. */
	long expectedLoot(SageKnowledge knowledge, SageKnowledge.Entry monster)
	{
		double total = 0;
		boolean members = toolbox.membersWorld();
		for (String[] drop : knowledge.dropsOf(monster.t))
		{
			if (!members && membersOnlyDrop(drop))
			{
				continue; // members-only drops don't appear on free worlds
			}
			double chance = SageKnowledge.chance(drop[1]);
			if (chance <= 0)
			{
				continue;
			}
			long price = toolbox.priceOf(drop[0]);
			if (price <= 0)
			{
				continue;
			}
			double amount = drop.length > 2 ? SageKnowledge.quantity(drop[2]) : 1;
			// Rare drops count for half: they make the average look better than a normal session feels
			double weight = chance < 1.0 / 200 ? 0.5 : 1;
			total += chance * amount * price * weight;
		}
		return Math.round(total);
	}

	/** Rough walking distance in tiles to the nearest spawn; underground maps are shifted back to the surface. */
	static int distanceTo(int[] here, List<int[]> points)
	{
		if (here == null || points == null || points.isEmpty())
		{
			return 100000;
		}
		int best = Integer.MAX_VALUE;
		for (int[] p : points)
		{
			int dy = surfaceY(p[1]) - surfaceY(here[1]);
			int d = Math.max(Math.abs(p[0] - here[0]), Math.abs(dy)) + (p[1] > 6400 == here[1] > 6400 ? 0 : 50); // stairs and tunnels take a while
			best = Math.min(best, d);
		}
		return best;
	}

	private static int surfaceY(int y)
	{
		return y > 9000 ? y - 6400 : y;
	}

	/** The Wilderness: by name, or by map position (surface and the dungeons beneath it). */
	private static boolean inWilderness(SageKnowledge.Area area)
	{
		if (area.n != null && area.n.toLowerCase(Locale.ROOT).matches(".*(wilderness|lava maze|bone yard|chaos temple|graveyard of shadows).*"))
		{
			return true;
		}
		if (area.p == null)
		{
			return false;
		}
		for (int[] p : area.p)
		{
			boolean surface = p[0] >= 2944 && p[0] <= 3392 && p[1] >= 3525 && p[1] <= 3970;
			boolean underground = p[0] >= 2944 && p[0] <= 3392 && p[1] >= 9920 && p[1] <= 10370;
			if (surface || underground)
			{
				return true;
			}
		}
		return false;
	}

	/** Remembers the recommended places (and what was said about each) and tells the player how to be guided there. */
	private String offerToGuide(Map<SageKnowledge.Entry, String> labelled)
	{
		List<SageKnowledge.Entry> places = new ArrayList<>(labelled.keySet());
		suggestedPlaces = places;
		suggestedLabels = new ArrayList<>(labelled.values());
		if (places.isEmpty())
		{
			return "";
		}
		lastTopic = places.get(0);
		if (places.size() == 1)
		{
			return pick(" Say \"take me there\" and I'll show you the way to " + places.get(0).t + ".",
				" Want to go? Just say \"take me there\" for " + places.get(0).t + ".",
				" Say the word (\"go\") and I'll mark the way to " + places.get(0).t + ".");
		}
		String first = places.get(0).t;
		String second = places.get(1).t;
		return pick(" Say \"take me there\" for " + first + ", or \"the second one\" for " + second + ".",
			" Pick one and I'll show the way: \"go\" for " + first + ", or name another, like \"" + second.toLowerCase(Locale.ROOT) + "\".",
			" Tell me which (\"1\", \"2\" or by name) and I'll mark the route.",
			" Fancy one? Say \"take me there\" for " + first + ", or \"2\" for " + second + ".");
	}

	/** A short reply that picks from the list rather than asking something new. */
	/** "take me to bryophyta" after a suggestion to visit Edgeville Dungeon: a page named outright wins. */
	private boolean namesSomethingElse(String text)
	{
		String named = NAVIGATE.matcher(text).replaceAll(" ").trim().replaceAll("^(the|a|an) ", "");
		SageKnowledge.Entry exact = named.isEmpty() || wiki == null ? null : wiki.named(named, e -> e.p != null && !e.p.isEmpty() || e.np);
		if (exact == null)
		{
			return false;
		}
		for (int i = 0; i < suggestedPlaces.size(); i++)
		{
			String label = i < suggestedLabels.size() ? SageKnowledge.normalize(suggestedLabels.get(i)) : "";
			if (suggestedPlaces.get(i).t.equals(exact.t) || label.contains(SageKnowledge.normalize(exact.t)))
			{
				return false;
			}
		}
		return true;
	}

	private static boolean looksLikeChoice(String text)
	{
		if (text.matches(".*\\b(nearest|closest|near|tips?|strategy|guide|drops?|level|weak|hitpoints|hp|worth|reward|rewards|better|stronger|vs|make|buy|sells?|who|what|whats|why|when|how|is|are|does|do)\\b.*"))
		{
			return false; // a new question that happens to name one of the suggestions
		}
		if (GO_THERE.matcher(text).matches() || CHOICE_VERBS.matcher(text).find())
		{
			return true;
		}
		return text.split(" ").length <= 5 && !QUESTION_START.matcher(text).find() && !PRICE_WORDS.matcher(text).find();
	}

	/**
	 * Which suggested place the player means: by position ("2nd", "number 2", "the last one", "the other one")
	 * or by name and description ("chickens", "the feather one", "hill giants"). -1 if it doesn't pick one.
	 */
	private int chooseSuggestion(String text)
	{
		if (namesSomethingElse(text))
		{
			return -1;
		}
		String t = " " + text + " ";
		if (t.matches(".*\\b(last|final|bottom)\\b.*"))
		{
			return suggestedPlaces.size() - 1;
		}
		if (t.matches(".*\\b(other one|the other|other place|other option)\\b.*") && suggestedPlaces.size() == 2)
		{
			return 1;
		}
		for (int i = 0; i < NUMBERS.length; i++)
		{
			for (String word : NUMBERS[i])
			{
				// "one" alone is too common ("that one"), so only count it with "number"/"option" or on its own
				if (word.equals("one") && !t.matches(".*\\b(number|option|no) one\\b.*") && !text.equals("one"))
				{
					continue;
				}
				if (t.contains(" " + word + " ") || t.contains(" #" + word + " "))
				{
					return i;
				}
			}
		}

		// By name: compare the player's words with each place's name, nicknames and description
		List<String> words = SageKnowledge.tokens(text);
		words.removeIf(w -> w.length() < 3 || w.matches("lets|ill|want|choose|pick|option|number|take|there|place|spot|please|sounds|good|go|with|try"));
		if (words.isEmpty())
		{
			return -1;
		}
		int best = -1;
		int bestHits = 0;
		for (int i = 0; i < suggestedPlaces.size(); i++)
		{
			SageKnowledge.Entry e = suggestedPlaces.get(i);
			StringBuilder about = new StringBuilder(e.t);
			if (e.a != null)
			{
				about.append(' ').append(String.join(" ", e.a));
			}
			if (i < suggestedLabels.size())
			{
				about.append(' ').append(suggestedLabels.get(i));
			}
			List<String> known = SageKnowledge.tokens(SageKnowledge.normalize(about.toString()));
			int hits = 0;
			for (String w : words)
			{
				for (String k : known)
				{
					if (k.equals(w) || SageKnowledge.closeEnough(k, w) || (w.length() >= 4 && k.startsWith(w)))
					{
						hits++;
						break;
					}
				}
			}
			if (hits > bestHits)
			{
				bestHits = hits;
				best = hits * 2 >= words.size() ? i : -1;
			}
		}
		return best;
	}

	// ================================================================ Small talk

	private String smallTalk(String text, SageKnowledge knowledge)
	{
		String name = toolbox == null ? null : toolbox.playerName();
		String you = name != null && random.nextInt(3) == 0 ? ", " + name : "";

		if (text.matches("^(hi|hello|hey|heya|hiya|howdy|greetings|sup|whats up|whats good|yo|hola|ello|oi|wassup|wsg)( there)?( (sage|aldric|sage aldric|wizard|old man|buddy|friend))?$"))
		{
			return pick(timeGreeting() + you + "! What would you like to know?", "Greetings, traveller" + you + "!",
				"Ah, hello again" + you + ". Ask me anything about Gielinor.", "Well met" + you + "! How can I help?");
		}
		if (text.matches("^good (morning|afternoon|evening|day)( to you)?$"))
		{
			return timeGreeting() + you + "! What brings you to me?";
		}
		if (text.matches("^(good night|night|nighty night|goodnight)$"))
		{
			return pick("Good night" + you + ". Rest those wrists!", "Sleep well, traveller. Gielinor will wait for you.");
		}
		if (text.matches(".*\\b(how are you|how is it going|how you doing|how ya doing|you good|you ok|hows life|how have you been|how do you do)\\b.*"))
		{
			return pick("Old, but my scrolls are in order. And you?", "Splendid, thank you! What can I look up for you?",
				"Never better. A wizard with a good library is a happy wizard.");
		}
		if (text.matches(".*\\b(what are you doing|whatcha doing|what you up to|what are you up to)\\b.*"))
		{
			return pick("Reading, as always. Nineteen thousand scrolls don't memorise themselves.", "Waiting for your next question!",
				"Polishing my staff and pondering the Edicts of Guthix.");
		}
		if (text.matches(".*\\b(who are you|what is your name|whats your name|your name|introduce yourself)\\b.*"))
		{
			return pick("I am Sage Aldric, keeper of the wiki-scrolls. What I have read, I can share.",
				"Sage Aldric, at your service. Librarian, guide and occasional comedian.");
		}
		if (text.matches(".*\\b(are you (real|an ai|a bot|a robot|human|alive|chatgpt|claude|a person)|is this a bot|you a bot)\\b.*"))
		{
			return pick("I'm a helper built into the Sage Mode plugin, not a real person. Offline, I answer from the OSRS Wiki and your own account; I can't think beyond my scrolls.",
				"Honestly? I'm part of the Sage Mode plugin, not a person. I know what's in my wiki scrolls and your account, nothing more.");
		}
		if (text.matches(".*\\b(who made you|who created you|who built you|where do you come from|where are you from)\\b.*"))
		{
			return pick("I was conjured by the Sage Mode plugin, with my scrolls copied from the OSRS Wiki (CC BY-NC-SA).",
				"The Sage Mode plugin brought me to life, and the OSRS Wiki (CC BY-NC-SA) filled my scrolls.");
		}
		if (text.matches(".*\\b(how old are you|your age)\\b.*"))
		{
			return pick("Older than the Wizards' Tower, younger than Guthix's naps.", "Let's just say I remember when Lumbridge had one cow.");
		}
		if (text.matches(".*\\b(where do you live|where is your home|your house)\\b.*"))
		{
			return pick("Wherever you summon me! Though I keep a cosy corner in the Wizards' Tower library.",
				"In the margins of my scrolls, mostly. And beside you, whenever you call.");
		}
		if (text.matches(".*\\bfavou?rite (skill|monster|quest|food|colou?r|place|item|spell|boss)\\b.*"))
		{
			return pick("Magic, naturally. Though I've a soft spot for a well-cooked lobster.",
				"Rune Mysteries. It's where it all began for wizards like me.", "Blue. It matches my robes.",
				"The Wizards' Tower library, of course. Quiet, warm, full of scrolls.");
		}
		if (text.matches(".*\\b(do you play|what level are you|your level|whats your combat|can you fight)\\b.*"))
		{
			return pick("I gave up questing after the Third Age. Too many stairs.", "Level 99 in Reading, if they ever add the skill.");
		}
		if (text.matches(".*\\b(i love you|love you|marry me|will you marry|date me)\\b.*"))
		{
			return pick("Flattered! But I'm married to my scrolls.", "My heart belongs to the library, traveller. But I'm glad to help you.");
		}
		if (text.matches(".*\\b(tired|sleepy|exhausted|my (hand|hands|wrist|wrists) hurts?|carpal|need a break|burnt out|burned out)\\b.*"))
		{
			return pick("Then rest, traveller. Stretch those wrists; the game will still be here.",
				"Even wizards need breaks. Step away for a few minutes, have some water, and come back fresh.");
		}
		if (text.matches(".*\\b(im sad|i am sad|feeling down|bad day|im upset|im stressed|stressed out|im lonely|feel bad)\\b.*"))
		{
			return pick("I'm sorry to hear that. Take it easy on yourself; a calm skilling session or a chat with a friend can help.",
				"That sounds hard. Be kind to yourself today, and if it's weighing on you, talk to someone you trust.");
		}
		if (text.matches(".*\\b(im happy|great day|im excited|feeling good|i did it|i got it)\\b.*"))
		{
			return pick("Wonderful! That calls for a celebration emote.", "Splendid news! Gz, traveller.");
		}
		if (text.matches(".*\\b(weather|is it raining|is it cold|is it sunny)\\b.*"))
		{
			return pick("Always fair in Lumbridge, snowy in the north, and roasting in the Kharidian Desert. Bring waterskins!",
				"Gielinor never rains on a quest, traveller. Well, except in Morytania.");
		}
		if (text.matches(".*\\b(what time is it|whats the time)\\b.*"))
		{
			return pick("By my candle, it's ", "My hourglass says ", "It's ") + LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a")) + ".";
		}
		if (text.matches(".*\\b(what day is it|whats the date|todays date|what is the date)\\b.*"))
		{
			return pick("Today is ", "It's ") + LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy")) + ".";
		}
		if (knowledge != null && !text.matches(".*\\b(something|fact) (about|on) \\w+.*") && text.matches(".*\\b(fun fact|random fact|did you know|teach me something|tell me something|surprise me|interesting fact|tell me a fact)\\b.*"))
		{
			return randomFact(knowledge);
		}
		if (text.matches(".*\\b(joke|make me laugh|something funny|be funny)\\b.*"))
		{
			return pick(JOKES);
		}
		if (knowledge != null && text.matches(".*\\btell me a (story|tale|legend)\\b.*"))
		{
			return pick("Gather round... ", "Ah, a tale. ", "Let me tell you something. ") + randomFact(knowledge);
		}
		if (text.matches("^(help|commands|what can you do|what do you know|how do (i|you) (use|work)|what can i ask|how does this work|what are you for)$"))
		{
			if (knowledge != null)
			{
				Set<String> ideas = new java.util.LinkedHashSet<>();
				for (int tries = 0; tries < 20 && ideas.size() < 4; tries++)
				{
					ideas.add(idea(knowledge));
				}
				return pick("Quests, monsters, items, places, your own account: ask away. ", "I know the wiki, and I know your account. ", "Plenty! ", "Whatever's on your mind about Gielinor. ")
					+ pick("For instance: ", "You could ask ", "Try me on ") + join(new ArrayList<>(ideas), 4) + "." + pick(" I can also guide you: \"take me to Lumbridge\".", " Or say \"take me to\" somewhere and I'll mark the path.", " Need a direction in life? Say \"give me a goal\".");
			}
			return pick("Ask me things like: ", "Try asking: ", "I can help with questions like: ") + "where is Hans? What drops dragon bones? Can I do Dragon Slayer? What should I kill? "
				+ "How much is a lobster worth? How much xp to 70 cooking? What's in my bank? Or say \"take me to Lumbridge\".";
		}
		if (text.matches("^(thanks|thank you|thank u|cheers|appreciate it|much appreciated|thanks a lot|thanks so much)$"))
		{
			return pick("You are most welcome. Knowledge shared is knowledge doubled.", "Any time" + you + "!",
				"Happy to help. Safe travels!", "My pleasure, traveller.");
		}
		if (text.matches("^(bye|goodbye|good bye|see you|see ya|later|farewell|peace|im off|im leaving|catch you later)$"))
		{
			return pick("Farewell, traveller. Mind the Wilderness.", "Until next time" + you + "!", "Safe travels!");
		}
		if (text.matches(".*\\b((you are|youre) (cool|great|awesome|the best|smart|wise|amazing|goated|helpful|funny)|good (bot|wizard|sage|job)|nice one|well done)\\b.*"))
		{
			return pick("Flattery! It has been a century since anyone said something kind to me. Thank you.",
				"You're too kind" + you + ".", "Ha! I'll have that engraved on my staff.");
		}
		if (text.matches("^(lol|lmao|lmfao|rofl|xd|ha|haha|hehe|kek|lul)$"))
		{
			return pick("Heh. Laughter keeps the beard white and the mind sharp.", "Glad I amuse you!", "Ho ho!");
		}
		// gamer and internet small talk
		if (text.matches("^(gg|ggs|good game|gg ez|ggez|gg wp|wp|well played)$"))
		{
			return pick("GG indeed! Another fine adventure.", "Well played, traveller.", "GG! On to the next one.");
		}
		if (text.matches("^(ez|easy|too easy|ez clap|ezpz|easy peasy)$"))
		{
			return pick("Easy for you, perhaps! The goblins would disagree.", "Ha! Confidence suits you.", "Too easy? Then aim higher next time.");
		}
		if (text.matches("^(rip|f|rip me|press f|big rip|i died|i just died|died)$"))
		{
			return pick("Rest in pieces. Death's Domain is a short walk from Lumbridge, at least.",
				"Oof. Gather your things and try again, traveller.", "F. We've all been there. Even me, once, to a chicken.");
		}
		if (text.matches("^(w|dub|big w|huge w|massive w|thats a w|ws)$"))
		{
			return pick("A W indeed! Well earned.", "Victory! I'll note it in my scrolls.", "Huge W, traveller.");
		}
		if (text.matches("^(l|big l|huge l|thats an l|massive l|took an l)$"))
		{
			return pick("An L today, a W tomorrow.", "Shake it off. Every adventurer takes a loss now and then.", "Ouch. Better luck next time!");
		}
		if (text.matches("^(afk|bye for now|one sec|hold on|wait|1 sec|one moment|hang on|give me a sec|let me a sec)$"))
		{
			return pick("Take your time. I'll be here.", "I'll keep the scrolls warm.", "No rush, traveller.");
		}
		if (text.matches("^(welcome back|im back|back|i am back|ive returned)$"))
		{
			return pick("Welcome back! What would you like to know?", "Ah, you've returned! Ask away.", "Good to see you again.");
		}
		if (text.matches("^(no problem|you are welcome|youre welcome|no worries|all good|dont mention it)$"))
		{
			return pick("Always a pleasure.", "Kind of you.", "Ha, the manners on you!");
		}
		if (text.matches("^(cap|thats cap|capping|you are capping|youre capping|stop capping|lies|liar|thats a lie)$"))
		{
			return pick("Cap? Never! I only repeat what's in my scrolls.", "I speak only truth, traveller. Blame the wiki if I'm wrong.");
		}
		if (text.matches("^(based|bussin|goated|fire|lit|dope|sick|valid|slaps|elite|clean|nuts|insane|crazy|wild)$"))
		{
			return pick("I'll take that as high praise.", "Splendid, isn't it?", "Glad you approve!", "Indeed, most excellent.");
		}
		if (text.matches("^(mid|meh|boring|trash advice|bad advice)$"))
		{
			return pick("Mid? I'll try harder, traveller.", "Tough crowd! Ask me something else and I'll do better.");
		}
		if (text.matches("^(bruh|bro|dude|bruv|mate|smh|ffs|omg|wtf|sheesh|yikes|oof|damn|dang|welp)$"))
		{
			return pick("Indeed.", "My thoughts exactly.", "Quite.", "Hmm. Anything I can help with?");
		}
		if (text.matches("^(sus|kind of sus|thats sus|very sus)$"))
		{
			return pick("Suspicious? Me? I'm an open book. Several thousand, in fact.", "Nothing sus here, just scrolls.");
		}
		if (text.matches("^(ok|okay|cool|nice|great|awesome|interesting|good to know|got it|i see|alright|sweet|neat|perfect|noted|true|fair|fair enough|word|bet|say less|sounds good|okey|kool|solid)$"))
		{
			return pick("Anything else you'd like to know?", "Glad to help.", "Indeed.", "What next, traveller?");
		}
		if (text.matches("^gz\\b.*"))
		{
			return pick("Gz indeed! Every level is a step toward wisdom.", "Gz! Onward to the next one.");
		}
		if (text.matches("^sit$"))
		{
			return pick("I have stood for three hundred years. I shall not sit now.", "Sit? Ha! Wizards don't do that emote.");
		}
		if (text.matches("^(are you there|you there|anyone there|still there)$"))
		{
			return pick("I'm here, traveller. Ask away.", "Right here! What do you need?", "Still here, scrolls at the ready.");
		}
		if (pendingChoices.isEmpty() && text.matches("^(no|nope|nah)$"))
		{
			return pick("Very well.", "As you wish.");
		}
		if (pendingChoices.isEmpty() && text.matches("^(yes|yeah|yep|yea|sure)$"))
		{
			return pick("Splendid. What would you like to know?", "Then ask away!");
		}
		return null;
	}

	private String timeGreeting()
	{
		int hour = LocalTime.now().getHour();
		return hour < 5 ? "Up late" : hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening";
	}

	private String randomFact(SageKnowledge knowledge)
	{
		List<SageKnowledge.Entry> all = knowledge.entries();
		for (int tries = 0; tries < 30 && !all.isEmpty(); tries++)
		{
			SageKnowledge.Entry e = all.get(random.nextInt(all.size()));
			if (e.s != null && e.s.length() > 60 && !"item".equals(e.k))
			{
				lastTopic = e;
				lastFact = Fact.SUMMARY;
				return pick("Did you know? ", "Here's one: ", "A fact from my scrolls: ") + e.s;
			}
		}
		return pick("My scrolls are shy today. Ask me about something specific!", "Hmm, nothing comes to mind. Ask me about something!");
	}

	// ================================================================ Helpers

	/** "You're trash" is aimed at the Sage; "is this item trash?" is a real question. */
	private static boolean isAimedAtSage(String text)
	{
		return text.split(" ").length <= 3 || text.matches(".*\\b(you|your|youre|sage|aldric|bot|wizard|old man)\\b.*");
	}

	private static void appendFact(StringBuilder out, String label, String value)
	{
		if (value != null && !value.isEmpty())
		{
			if (out.length() > 0)
			{
				out.append(' ');
			}
			out.append(label).append(": ").append(value);
			if (!value.matches(".*[.!?]$"))
			{
				out.append('.');
			}
		}
	}

	static Integer firstNumber(String text)
	{
		if (text == null)
		{
			return null;
		}
		Matcher m = Pattern.compile("\\d+").matcher(text);
		return m.find() ? Integer.parseInt(m.group()) : null;
	}


	private static String join(List<String> list, int max)
	{
		List<String> shown = list.subList(0, Math.min(max, list.size()));
		String text = String.join(", ", shown);
		return list.size() > max ? text + " and " + (list.size() - max) + " more" : text;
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
