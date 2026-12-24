package com.sagemode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Everything a player might ask about a skill. Each skill has one block in skills.json, all in the same format,
 * and each kind of question below works for every skill, so a new skill (or a correction) only needs the data.
 */
class SageSkills
{
	/** skills.json */
	static class Sheet
	{
		List<Skill> skills;
		List<Power> prayers;
		List<Power> spells;
	}

	static class Skill
	{
		String name;
		List<String> aliases;       // words that mean this skill
		List<String> verbs;         // what you do with it: "mine", "cook"
		boolean members;
		String does;
		String why;
		String start;
		String tools;
		String boosts;              // separated by ";", * for members
		String pet;
		String outfit;
		String guild;
		List<String> tips;
		List<List<Object>> unlocks; // [level, what, members]
	}

	/** A spell or prayer. */
	static class Power
	{
		int level;
		String name;
		String does;                // what a prayer does, or the runes a spell takes
		boolean members;
	}

	private static final String[] ALL = {"Attack", "Strength", "Defence", "Hitpoints", "Ranged", "Prayer", "Magic", "Runecraft", "Construction", "Agility", "Herblore", "Thieving",
		"Crafting", "Fletching", "Slayer", "Hunter", "Mining", "Smithing", "Fishing", "Cooking", "Firemaking", "Woodcutting", "Farming", "Sailing"};

	/** Experience for one of something: {word, skill, xp}. */
	private static final Object[][] XP_EACH = {
		{"copper", "Mining", 17.5}, {"tin", "Mining", 17.5}, {"iron ore", "Mining", 35.0}, {"iron", "Mining", 35.0}, {"silver", "Mining", 40.0}, {"coal", "Mining", 50.0}, {"gold", "Mining", 65.0},
		{"mithril", "Mining", 80.0}, {"adamantite", "Mining", 95.0}, {"runite", "Mining", 125.0},
		{"oak", "Woodcutting", 37.5}, {"willow", "Woodcutting", 67.5}, {"teak", "Woodcutting", 85.0}, {"maple", "Woodcutting", 100.0}, {"yew", "Woodcutting", 175.0}, {"magic", "Woodcutting", 250.0}, {"logs", "Woodcutting", 25.0}, {"trees", "Woodcutting", 25.0},
		{"shrimp", "Fishing", 10.0}, {"sardine", "Fishing", 20.0}, {"herring", "Fishing", 30.0}, {"anchov", "Fishing", 40.0}, {"trout", "Fishing", 50.0}, {"pike", "Fishing", 60.0}, {"salmon", "Fishing", 70.0},
		{"tuna", "Fishing", 80.0}, {"lobster", "Fishing", 90.0}, {"swordfish", "Fishing", 100.0}, {"monkfish", "Fishing", 120.0}, {"shark", "Fishing", 110.0},
		{"dragon bones", "Prayer", 72.0}, {"big bones", "Prayer", 15.0}, {"bones", "Prayer", 4.5},
		{"oak", "Firemaking", 60.0}, {"willow", "Firemaking", 90.0}, {"maple", "Firemaking", 135.0}, {"yew", "Firemaking", 202.5}, {"logs", "Firemaking", 40.0},
	};

	/** Slayer masters: {name, place, combat level, extra}. */
	private static final Object[][] MASTERS = {{"Turael", "Burthorpe", 3, ""}, {"Mazchna", "Canifis", 20, ""}, {"Vannaka", "Edgeville Dungeon", 40, ""}, {"Chaeldar", "Zanaris", 70, ""},
		{"Nieve", "the Gnome Stronghold", 85, ""}, {"Duradel", "Shilo Village", 100, " and 50 Slayer"}};

	private final SageChat chat;
	private volatile Sheet sheet;
	private SageKnowledge wiki;
	private SageChat.Toolbox me;
	final Map<SageKnowledge.Entry, String> places = new LinkedHashMap<>();
	SageKnowledge.Entry topic;

	SageSkills(SageChat chat)
	{
		this.chat = chat;
	}

	void setSheet(Sheet sheet)
	{
		this.sheet = sheet;
	}

	private static Pattern p(String regex)
	{
		return Pattern.compile(regex);
	}

	private static String pick(String... options)
	{
		return Say.pick(options);
	}

	private boolean members()
	{
		return me.membersWorld();
	}

	private int level(String skill)
	{
		Integer l = me.level(skill);
		return l == null ? 1 : l;
	}

	// ================================================================ Kinds of question, the same for every skill

	private static final String S = "SKILL";
	private static final Pattern CAPE = p("\\b(cape|skillcape|skill cape)\\b");
	private static final Pattern PET = p("\\bpet\\b");
	private static final Pattern OUTFIT = p("\\b(outfit|clothes|costume|xp set|bonus set|skilling set)\\b");
	private static final Pattern GUILD = p("\\bguild\\b");
	private static final Pattern BOOST = p("\\b(boosts?|boosted|boosting|temporar\\w+|potions?|pies?|beers?|brews?|what (?:raises|increases) my|visible)\\b");
	private static final Pattern XP_HAVE = p("how much xp (?:do i have|have i got|i have|have i)");
	private static final Pattern XP_GOOD = p("\\b(fast|fastest|best|good|quick|quickest|most|highest|more|decent|gain|easy|easiest|max|afk|great|cheap|cheapest) (?:\\w+ )?(?:SKILL )?(?:xp|exp|experience)\\b|\\bxp (?:rates?|per hour|an hour|method|farm)\\b");
	private static final Pattern XP_TO = p("\\b(xp|experience|how far|how close|how long|how many levels|when will i|when do i|how much (?:more|longer)|time to|until|till|remaining|left)\\b");
	private static final Pattern MY_LEVEL = p("^(?:whats |what is |what |show |show me |check |tell me |how is |hows |view |see |wheres )*(?:my |current |me my |our )*(?:level |lvl )*SKILL(?: level| levels| lvl| stat| skill)?(?: is| at)?(?: at| now| right now| currently| looking| doing)*$");
	private static final Pattern MY_LEVEL_2 = p("\\b(?:what level (?:am i|is my|my)|what SKILL (?:level|lvl) (?:am i|do i have|have i got)|what is my SKILL at|how (?:high|good|low|bad) (?:is my|am i(?: at)?)|whats my level (?:in|for|of)|my level (?:in|for)|what (?:is|am) i at in|am i (?:good|bad|decent|high) (?:at|in)|is my SKILL (?:good|bad|high|low|decent|ok))\\b");
	private static final Pattern UNLOCK = p("\\b(unlocks?|unlocked|milestones?|what (?:comes|is) next|whats next|whats new|next (?:thing|upgrade|tier|big)|what (?:does|do|will) (?:level )?\\d+ .*(?:give|get|do|unlock|let)|what (?:do|can|will) i (?:get|do|use|make|wear|have|expect) (?:at|with|for|once i hit|when i hit) (?:level )?\\d+|whats (?:at|so good about|good about) (?:level )?\\d+|what happens at|perks?|rewards?)\\b");
	private static final Pattern CAN_DO = p("\\bwhat (?:can|could) i\\b|\\bwhat am i able to\\b|\\bwhat (?:things|stuff|items) can i\\b|\\boptions for SKILL\\b");
	private static final Pattern MONEY = p("\\b(money|gp|gold|profit|profitable|profits|cash|rich|coins|income|bank)\\b");
	private static final Pattern QUEST = p("\\bquests?\\b");
	private static final Pattern FREE = p("\\b(?:is|can|are|does|do) .*\\b(f2p|p2p|members?|membership|free to play|free players?|free worlds?|free)\\b|^SKILL (?:members|f2p|free to play)(?: only)?$|\\bneed (?:members|membership)\\b");
	private static final Pattern TOOLS = p("\\b(tools?|equipment|supplies|items?|materials|inventory|setup|what do i (?:need|bring|use|wear)|what should i (?:bring|use|wear|have)|what (?:pickaxe|axe|rod|net|knife|gear|weapon|food)|need for|need to (?:train|start|do)|requirements?|required|best (?:pickaxe|axe|gear|weapon|setup))\\b");
	private static final Pattern START = p("\\b(start|started|starting|begin|beginning|beginners?|first|from scratch|from level 1|level 1|noob|new to|get into|getting into|1 to \\d+|early)\\b");
	private static final Pattern WHY = p("\\b(why|worth|worth it|point|pointless|useful|useless|good for|benefits?|purpose|matter|important|should i (?:train|care|bother|level|get|do)|use of|bother)\\b");
	private static final Pattern WHAT_IS = p("^(?:whats|what is|what are|what|explain|define|describe|tell me about|info on|information on|about|how does|what does|what do) (?:the |a )?(?:SKILL)(?: skill)?(?: work| works| do| does| mean| increase| affect| give| about| for| all about)*$|\\bwhat is SKILL\\b|\\bhow does (?:the )?SKILL(?: skill)? work\\b|\\bwhat does (?:training |levell?ing )?SKILL do\\b");
	private static final Pattern MAX = p("\\b(max|maximum|highest|cap) (?:SKILL )?level\\b|\\bhow high can\\b");
	private static final Pattern COMBAT_TOO = p("\\b(?:affect|raise|increase|count towards|add to|change|part of|help)\\b.*\\bcombat(?: level)?\\b");
	private static final Pattern TIP = p("\\b(tips?|tricks?|advice|mistakes?|secrets?|pointers)\\b");
	private static final Pattern LAZY = p("\\b(afk|lazy|relaxed|relaxing|chill|low effort|easy|easiest|semi afk|while working|wrists?|less clicks?|less clicking|low intensity|click less)\\b");
	private static final Pattern FAST = p("\\b(fast|fastest|quick|quickest|speed|efficient|asap|power ?level|best xp|quickly)\\b");
	private static final Pattern CHEAP = p("\\b(cheap|cheapest|cheaply|free|budget|without spending|no money|low cost)\\b");
	private static final Pattern NUMBER = p("\\b(\\d{1,2})\\b");

	/** An answer about a skill, or null if the question isn't about one. */
	String answer(String text, SageKnowledge knowledge, SageChat.Toolbox toolbox)
	{
		places.clear();
		topic = null;
		wiki = knowledge;
		me = toolbox;
		if (sheet == null || me == null || wiki == null)
		{
			return null;
		}
		String found = overall(text);
		found = found != null ? found : slayerMaster(text);
		found = found != null ? found : powers(text);
		found = found != null ? found : countTo(text);
		found = found != null ? found : levelFor(text);
		found = found != null ? found : whatToDo(text);
		if (found != null)
		{
			return found;
		}
		for (Skill skill : sheet.skills)
		{
			String t = withSkill(text, skill);
			if (t != null)
			{
				return about(skill, t, text);
			}
		}
		return null;
	}

	/** The text with the skill's name swapped for SKILL, or null if it's not about the skill ("strength potion"). */
	private String withSkill(String text, Skill skill)
	{
		for (String alias : skill.aliases)
		{
			Matcher m = p("\\b" + alias + "\\b").matcher(text);
			if (!m.find())
			{
				continue;
			}
			if (partOfName(text, alias))
			{
				return null;
			}
			return m.replaceAll(S);
		}
		return null;
	}

	/** "magic shortbow", "cooking gauntlets" and "attack potion" are things, not skills. */
	private boolean partOfName(String text, String alias)
	{
		if (alias.startsWith("slayer") && text.matches(".*\\b(?:dragon|demon|vampyre|vampire) slayer\\b.*"))
		{
			return true; // the quests
		}
		String[] words = text.split(" ");
		for (int from = 0; from < words.length; from++)
		{
			for (int to = Math.min(words.length, from + 5); to >= from + 2; to--)
			{
				List<String> part = Arrays.asList(words).subList(from, to);
				if (!part.contains(alias) || part.stream().anyMatch(w -> w.matches("my|to|the|a|for|in|level|levels|how|what|best|training|train|guide|xp|skill|of|at|is|and|cape|\\d+|help|with|on|fast|fastest|good|tips|get|do|i|free|play|members|only|boost|boosts|quests")))
				{
					continue;
				}
				String phrase = String.join(" ", part);
				SageKnowledge.Entry e = wiki.named(phrase, x -> !"topic".equals(x.k));
				if (e != null)
				{
					return true;
				}
			}
		}
		return text.matches(".*\\b" + alias + " (?:styles?|speed|range|bonus|animation|options?|trees?|logs?|rods?|nets?|spots?|bait|rocks?|picks?|gloves|boots|body|chaps|coif|potions?|pot|amulet|rune|runes|master|masters|task|tasks|helmet|helm|ring|book|books|carpet|gauntlets|hat|robes?|staff|points?)\\b.*")
			&& !BOOST.matcher(text).find() && !text.matches(".*\\b(train|level up|xp)\\b.*");
	}

	private String about(Skill s, String t, String original)
	{
		String name = s.name;
		int have = level(name);
		Matcher n = NUMBER.matcher(t);
		Integer number = null;
		while (n.find())
		{
			number = Integer.valueOf(n.group(1)); // the last one: "from 49 to 60"
		}
		number = number != null && number >= 1 && number <= 99 ? number : null;

		if (CAPE.matcher(t).find())
		{
			SageKnowledge.Entry cape = wiki.named(name + " cape", x -> "item".equals(x.k));
			cape = cape != null ? cape : wiki.named(name.substring(0, Math.min(9, name.length())) + ". cape", x -> "item".equals(x.k));
			topic = cape;
			String left = have >= 99 ? pick(" And you've earned it!", " You're 99, so go and get yours.") : pick(" You're " + have + ", so " + (99 - have) + " levels to go.", " At " + have + " " + name + ", you've a way to go yet.");
			return (cape == null || cape.s == null ? "Reach 99 " + name + " and you can buy the " + name + " cape for 99,000 coins." : chat.tell(cape)) + left;
		}
		if (PET.matcher(t).find())
		{
			if (s.pet.isEmpty())
			{
				return pick(name + " has no pet of its own.", "No pet for " + name + ", I'm afraid.");
			}
			SageKnowledge.Entry pet = wiki.byTitle(s.pet);
			topic = pet;
			return pick("The " + name + " pet is the " + s.pet + ". ", "You're after the " + s.pet + ". ", "That's the " + s.pet + "! ")
				+ pick("It's a rare find while training, and your odds improve with your level.", "It turns up at random while you train.", "Pure luck: just keep training.") + membersNote(true);
		}
		if (OUTFIT.matcher(t).find() && !s.outfit.isEmpty())
		{
			return pick("The " + clean(s.outfit) + " is the one for " + name + ".", "For " + name + ", look for the " + clean(s.outfit) + ".", "Ah, the " + clean(s.outfit) + ". It helps with " + name + ".") + membersNote(true);
		}
		if (GUILD.matcher(t).find())
		{
			if (s.guild.isEmpty())
			{
				return pick("There's no guild for " + name + ".", name + " never got a guild.");
			}
			SageKnowledge.Entry guild = wiki.byTitle(s.guild);
			if (guild != null)
			{
				topic = guild;
				if (guild.p != null && !guild.p.isEmpty())
				{
					places.put(guild, guild.t);
				}
				return chat.tell(guild);
			}
		}
		if (XP_HAVE.matcher(t).find())
		{
			long xp = Math.max(0, xpFor(have + 1) - Math.max(0, me.xpNeeded(name, have + 1)));
			return pick("You have " + num(xp) + " " + name + " xp.", num(xp) + " " + name + " xp, which makes you level " + have + ".", "By my count, " + num(xp) + " xp in " + name + ".");
		}
		boolean trainish = t.matches(".*\\b(train|training|trained|level up|levell?ing|grind|grinding|raise|improve|get better|method|methods|guide|spots?|route|plan|help|better at|afk|fastest|quickest|best way|good way|easiest|get to|get my|get \\d+|road to|work on|power ?level|sucks|low|bad|stuck|gain)\\b.*");
		if (BOOST.matcher(t).find() && !trainish)
		{
			return boosts(s);
		}
		if (MAX.matcher(t).find())
		{
			return pick("99 is the highest " + name + " level.", "It tops out at 99, like every skill.", "99, then a cape and bragging rights.") + (have < 99 ? pick(" You're " + have + ".", " " + (99 - have) + " to go for you.") : " And you're there!");
		}
		if (!QUEST.matcher(t).find() && (!XP_GOOD.matcher(t).find() || t.matches(".*\\bhow (?:much|many) more xp\\b.*")) && XP_TO.matcher(t).find() && (!TOOLS.matcher(t).find() || t.matches(".*\\b(how much|how many)\\b.*\\bxp\\b.*")))
		{
			return xpTo(s, number, have, t);
		}
		if (MY_LEVEL_2.matcher(t).find() || MY_LEVEL.matcher(t).matches() && t.matches(".*\\b(my|level|lvl|stat|current)\\b.*") && !t.matches(".*\\blevels\\b.*"))
		{
			String now = me.skillLevel(name);
			return now == null ? null : now + next(s, have);
		}
		if (COMBAT_TOO.matcher(t).find())
		{
			boolean combat = name.matches("Attack|Strength|Defence|Hitpoints|Ranged|Prayer|Magic");
			return combat ? pick("Yes, " + name + " counts towards your combat level.", "It does! " + name + " is part of your combat level.") + (name.matches("Attack|Strength|Ranged|Magic") ? " Only your strongest style counts: melee, Ranged or Magic." : "")
				: pick("No, " + name + " doesn't touch your combat level.", name + " has no effect on combat level, so train away.");
		}
		if (MONEY.matcher(t).find() && !t.matches(".*\\b(without|no money|cheap).*"))
		{
			String money = money(s);
			if (money != null)
			{
				return money;
			}
		}
		if (QUEST.matcher(t).find())
		{
			return quests(s);
		}
		if (UNLOCK.matcher(t).find() || CAN_DO.matcher(t).find())
		{
			return unlocks(s, number, have, CAN_DO.matcher(t).find() && !t.matches(".*\\b(next|unlock)\\b.*"));
		}
		if (FREE.matcher(t).find() && !trainish)
		{
			return s.members ? pick(name + " is for members only.", "You'll need membership for " + name + ".", "Members only, " + name + " is.") : pick("Free players can train " + name + ", all the way to 99.", name + " is open to everyone.", "No membership needed for " + name + ".")
				+ pick(" Members do get extra methods.", " Some of the faster methods are for members, though.");
		}
		if (WHAT_IS.matcher(t).find())
		{
			SageKnowledge.Entry page = wiki.byTitle(name);
			topic = page;
			return Say.chance(0.5) || page == null || page.s == null ? s.does + " " + s.why : s.does + " " + chat.tell(page);
		}
		if (WHY.matcher(t).find() && !t.matches(".*\\b(best|fastest|how do i|where should|what should|how should|which)\\b.*"))
		{
			return pick("Oh yes. ", "I'd say so. ", "Absolutely. ", "It earns its keep. ", "Here's the case for it: ") + s.does + " " + s.why + pick(" You're " + have + " at the moment.", " You've got " + have + " so far.", "");
		}
		if (START.matcher(t).find() && (have < 20 || !trainish && !t.matches(".*\\b1 to \\d+.*")))
		{
			return pick("To get going: ", "First steps: ", "Here's how I'd begin: ", "") + s.start + pick(" What to bring: ", " You'll need: ") + s.tools.substring(0, 1).toLowerCase(Locale.ROOT) + s.tools.substring(1) + (have >= 20 ? pick(" You're past that already, mind: level " + have + ".", " Though at " + have + " you're no beginner!") : "") + membersNote(s.members);
		}
		if (TOOLS.matcher(t).find() && !t.matches(".*\\b(best way|fastest way)\\b.*"))
		{
			return pick("For " + name + ": ", "You'll want this: ", "Pack for " + name + ": ", "") + s.tools + bestTool(s, have);
		}
		if (TIP.matcher(t).find())
		{
			List<String> tips = new ArrayList<>(s.tips);
			Collections.shuffle(tips);
			String first = tips.get(0) + (tips.size() > 1 ? " " + tips.get(1) : "");
			return pick("A few tips from an old hand. ", "Listen well. ", "Here's what I'd tell my own apprentice. ", "") + first + pick(" You're level " + have + " now.", " Not bad for your " + have + " " + name + ".") + train(s, null, have, t, true);
		}
		return train(s, number, have, t, false);
	}

	// ================================================================ Answers

	private static String clean(String s)
	{
		return s.replace("*", "").trim();
	}

	private static String num(long n)
	{
		return String.format("%,d", n);
	}

	private String membersNote(boolean needs)
	{
		return needs && !members() ? pick(" (That's members only.)", " You'd need a members world for it.", " It's for members, mind.") : "";
	}

	static long xpFor(int level)
	{
		double points = 0;
		for (int i = 1; i < level; i++)
		{
			points += Math.floor(i + 300 * Math.pow(2, i / 7.0));
		}
		return (long) Math.floor(points / 4);
	}

	private String xpTo(Skill s, Integer number, int have, String t)
	{
		int goal = number != null ? number : Math.min(99, have + 1);
		if (goal <= have)
		{
			return number == null ? pick("You're 99 already! There's nowhere left to go.", "Maxed! Go and buy the cape.")
				: pick("You're already past that: " + have + " " + s.name + ".", "Done and dusted. You're " + have + ".", "You passed " + goal + " a while ago; you're " + have + " " + s.name + " now.");
		}
		long left = me.xpNeeded(s.name, goal);
		String out = left <= 0 ? me.xpToLevel(s.name, goal)
			: pick(num(left) + " xp to go for " + goal + " " + s.name + ".", "You need " + num(left) + " more xp to reach " + goal + " " + s.name + ".", "From " + have + " to " + goal + " " + s.name + " is another " + num(left) + " xp.",
				goal + " " + s.name + "? That's " + num(left) + " xp away.");
		if (t.matches(".*\\b(how long|when|time)\\b.*"))
		{
			out += pick(" How long that takes depends on you!", " I can't time you, but that's the distance.", " The clock's up to you.");
		}
		List<String> each = new ArrayList<>();
		for (Object[] x : XP_EACH)
		{
			if (x[1].equals(s.name) && !((String) x[0]).matches("copper|tin|logs|trees|sardine|herring|anchov|pike") && need(s, (String) x[0]) <= have)
			{
				each.add(num((long) Math.ceil(left / (double) x[2])) + " " + plural((String) x[0]));
			}
		}
		if (left > 0 && !each.isEmpty())
		{
			out += pick(" That's about " + each.get(each.size() - 1) + ".", " Think of it as " + each.get(each.size() - 1) + ".", " Or, put another way, " + each.get(each.size() - 1) + ".");
		}
		return out;
	}

	private static String plural(String w)
	{
		return w.endsWith("s") || w.matches("salmon|tuna|iron|coal|gold|silver|mithril|adamantite|runite|trout|swordfish|iron ore|shrimp") ? w : w + "s";
	}

	/** The level a skill's sheet gives for something, or 100 if it isn't listed. */
	private static int need(Skill s, String what)
	{
		for (List<Object> u : s.unlocks)
		{
			if (u.get(1).toString().toLowerCase(Locale.ROOT).contains(what))
			{
				return ((Number) u.get(0)).intValue();
			}
		}
		return what.equals("bones") || what.equals("big bones") ? 1 : 100;
	}

	private String next(Skill s, int have)
	{
		if (have >= 99)
		{
			return pick(" Maxed!", " As high as it goes. Splendid.");
		}
		List<Object> up = upcoming(s, have);
		return up == null ? pick(" Not bad at all.", " Keep at it!") : pick(" Next up: ", " Your next milestone: ", " Keep going: ") + up.get(1) + " at " + ((Number) up.get(0)).intValue() + ".";
	}

	private boolean usable(List<Object> unlock)
	{
		return members() || !Boolean.TRUE.equals(unlock.get(2));
	}

	private List<Object> upcoming(Skill s, int have)
	{
		for (List<Object> u : s.unlocks)
		{
			if (((Number) u.get(0)).intValue() > have && (usable(u) || s.members))
			{
				return u;
			}
		}
		return null;
	}

	private String unlocks(Skill s, Integer number, int have, boolean canDo)
	{
		int at = number != null ? number : have;
		List<List<Object>> before = new ArrayList<>();
		List<List<Object>> after = new ArrayList<>();
		for (List<Object> u : s.unlocks)
		{
			if (usable(u) || s.members)
			{
				(((Number) u.get(0)).intValue() <= at ? before : after).add(u);
			}
		}
		StringBuilder out = new StringBuilder();
		if (!before.isEmpty() && (number != null || canDo))
		{
			List<String> last = before.subList(Math.max(0, before.size() - 4), before.size()).stream().map(u -> u.get(1) + " (" + ((Number) u.get(0)).intValue() + ")").collect(Collectors.toList());
			Collections.reverse(last);
			out.append(pick("At " + at + " " + s.name + " you have ", at + " " + s.name + " covers ", "With " + at + " " + s.name + ": ", "By " + at + " " + s.name + " you've got ")).append(SageExpert.list(last, "and")).append(". ");
		}
		if (!after.isEmpty())
		{
			List<String> coming = after.stream().limit(3).map(u -> u.get(1) + " at " + ((Number) u.get(0)).intValue()).collect(Collectors.toList());
			out.append(number == null && !canDo ? pick("Coming up in " + s.name + ": ", "Next for you in " + s.name + ": ", "From " + have + " " + s.name + ", look forward to ") : pick("After that: ", "Next: ", "Then comes ")).append(SageExpert.list(coming, "and")).append(".");
		}
		else if (out.length() == 0 || number == null)
		{
			out.append(pick("You've unlocked everything big in " + s.name + ".", "Nothing major left in " + s.name + " but the cape."));
		}
		return out.toString().trim() + membersNote(s.members);
	}

	private String boosts(Skill s)
	{
		List<String> free = new ArrayList<>();
		List<String> paid = new ArrayList<>();
		for (String b : s.boosts.split(";"))
		{
			if (!b.trim().isEmpty())
			{
				(b.trim().endsWith("*") || s.members ? paid : free).add(clean(b));
			}
		}
		if (free.isEmpty() && paid.isEmpty())
		{
			return pick("I don't know of anything that boosts " + s.name + ".", "My scrolls list no boost for " + s.name + ".");
		}
		String out = free.isEmpty() ? pick("On free worlds, nothing much boosts " + s.name + ".", "No free-to-play boost for " + s.name + " that I know of.") : pick("To boost " + s.name + ": ", "For a temporary lift in " + s.name + ", try ", "These raise " + s.name + " for a while: ") + SageExpert.list(free, "or") + ".";
		return members() && s.members ? pick("To boost " + s.name + ": ", "For a temporary lift in " + s.name + ", try ") + SageExpert.list(paid, "or") + "."
			: out + (paid.isEmpty() ? "" : pick(" Members also get ", " With membership there's also ") + SageExpert.list(paid, "and") + ".");
	}

	private String money(Skill s)
	{
		List<Object[]> best = new ArrayList<>();
		for (SageKnowledge.MoneyGuide g : wiki.moneyGuides())
		{
			boolean about = g.skills != null && g.skills.containsKey(s.name) || s.verbs.stream().anyMatch(v -> !v.isEmpty() && g.t.toLowerCase(Locale.ROOT).startsWith(v.substring(0, Math.max(3, v.length() - 1))));
			if (!about || g.m && !members() || !SageGuides.meetsRequirements(me, g))
			{
				continue;
			}
			double spent = SageGuides.perHour(me, g.in, true);
			double made = SageGuides.perHour(me, g.out, false) - spent;
			if (spent >= 0 && made > 0)
			{
				best.add(new Object[]{g, Math.round(made)});
			}
		}
		if (best.isEmpty())
		{
			return pick("I don't see a good earner in " + s.name + " at your level on this world. ", s.name + " won't make you rich just yet. ") + s.why;
		}
		best.sort((a, b) -> Long.compare((long) b[1], (long) a[1]));
		List<String> lines = new ArrayList<>();
		for (Object[] b : best.subList(0, Math.min(3, best.size())))
		{
			SageKnowledge.MoneyGuide g = (SageKnowledge.MoneyGuide) b[0];
			lines.add(g.t + " (about " + SageGuides.shortGp((long) b[1]) + " an hour" + (g.w ? ", Wilderness" : "") + ")");
		}
		return pick("With your " + s.name + ", the wiki's guides favour ", "Best earners for your " + s.name + ": ", s.name + " can pay! Try ") + SageExpert.list(lines, "or") + ".";
	}

	private String quests(Skill s)
	{
		List<Object[]> found = new ArrayList<>();
		Pattern line = p("([\\d,]{2,}) " + s.name + " (?:experience|xp)");
		for (SageKnowledge.Entry q : wiki.entries())
		{
			if (!"quest".equals(q.k) || q.rw == null || Boolean.TRUE.equals(me.questDone(q.t)) || !members() && SageChat.membersOnly(q))
			{
				continue;
			}
			for (String reward : q.rw)
			{
				Matcher m = line.matcher(reward);
				if (m.find())
				{
					found.add(new Object[]{q, Long.parseLong(m.group(1).replace(",", ""))});
					break;
				}
			}
		}
		if (found.isEmpty())
		{
			return pick("No unfinished quest gives " + s.name + " xp on this world, as far as I can see.", "I can't find a quest left for you with a " + s.name + " reward here.");
		}
		found.sort((a, b) -> Long.compare((long) b[1], (long) a[1]));
		topic = (SageKnowledge.Entry) found.get(0)[0];
		return pick("Quests with " + s.name + " xp you haven't done: ", "For " + s.name + " xp, there's ", "These still owe you " + s.name + " xp: ")
			+ SageExpert.list(found.stream().limit(4).map(q -> ((SageKnowledge.Entry) q[0]).t + " (" + num((long) q[1]) + ")").collect(Collectors.toList()), "and") + ".";
	}

	/** The best pickaxe or axe for the player's level. */
	private String bestTool(Skill s, int have)
	{
		String kind = s.name.equals("Mining") ? "pickaxe" : s.name.equals("Woodcutting") ? "axe" : null;
		if (kind == null)
		{
			return "";
		}
		String metal = have >= 41 ? "rune" : have >= 31 ? "adamant" : have >= 21 ? "mithril" : have >= 6 ? "steel" : "bronze or iron";
		return pick(" At " + have + " you can use a " + metal + " " + kind + ".", " With " + have + " " + s.name + ", that means a " + metal + " " + kind + ".") + (have >= 61 && members() ? " A dragon one is better still." : "");
	}

	private String train(Skill s, Integer goal, int have, String t, boolean brief)
	{
		if (brief)
		{
			return "";
		}
		StringBuilder out = new StringBuilder();
		boolean locked = s.members && !members();
		if (locked)
		{
			out.append(pick(s.name + " needs a members world. For when you're on one: ", "You can't train " + s.name + " on a free world, but here's the plan for later. ", "That's a members skill. Next time you're subscribed: "));
		}
		if (s.name.equals("Hitpoints"))
		{
			return pick("At level " + have + ": ", "You're " + have + " " + s.name + ". ") + s.start + " " + tip(s);
		}
		String plan = locked ? null : SageGuides.trainingPlan(me, s.name, wiki, places);
		if (plan == null)
		{
			List<Object> now = null;
			for (List<Object> u : s.unlocks)
			{
				if (((Number) u.get(0)).intValue() <= have)
				{
					now = u;
				}
			}
			List<Object> then = upcoming(s, have);
			plan = have <= 5 ? s.start : pick("At level " + have + ", go for ", "At " + have + " " + s.name + ", your best step is ", "With " + have + " " + s.name + ", try ") + (now == null ? s.start : now.get(1)) + "."
				+ (then == null ? "" : pick(" Then ", " After that, ") + then.get(1) + " at " + ((Number) then.get(0)).intValue() + ".");
		}
		out.append(plan);
		if (LAZY.matcher(t).find())
		{
			out.append(pick(" For the lazy way, pick whatever keeps you busy longest per click.", " Want fewer clicks? Favour slower, longer actions over fast ones."));
		}
		if (CHEAP.matcher(t).find())
		{
			out.append(pick(" To keep it cheap, gather your own supplies.", " Gather what you use and it costs you nothing."));
		}
		if (FAST.matcher(t).find() || Say.chance(0.7) || LAZY.matcher(t).find())
		{
			out.append(' ').append(tip(s));
		}
		if (goal != null && goal > have)
		{
			long left = me.xpNeeded(s.name, goal);
			if (left > 0)
			{
				out.append(pick(" " + goal + " is " + num(left) + " xp away.", " That's " + num(left) + " xp to " + goal + ".", " You'll need " + num(left) + " xp for " + goal + "."));
			}
		}
		return out.toString().replaceAll("\\s{2,}", " ");
	}

	private static String tip(Skill s)
	{
		return s.tips.get(Say.number(s.tips.size()));
	}

	// ================================================================ "What level to cook lobster", "can I mine mithril"

	private static final Pattern LEVEL_FOR = p("\\b(?:what|which|how high|how much) (?:SKILL )?(?:\\w+ )?(?:level|lvl)\\b.*|\\bwhen can i\\b.*|^can i \\w+ .*|\\blevel (?:for|to|needed|required)\\b.*|\\bhow much \\w+ (?:do i need|for)\\b.*");

	private String levelFor(String text)
	{
		if (!LEVEL_FOR.matcher(text).find() || text.matches(".*\\b(wear|wield|equip|quest|xp|armou?r|kill|fight|beat|combat level|platebody|scimitar|sword)\\b.*") && !text.matches(".*\\b(smith|smithing|make|craft|fletch)\\b.*"))
		{
			return null;
		}
		for (Skill s : sheet.skills)
		{
			String verb = null;
			for (String v : s.verbs)
			{
				verb = !v.isEmpty() && p("\\b" + v + "(?:ing|s)?\\b").matcher(text).find() ? v : verb;
			}
			boolean named = s.aliases.stream().anyMatch(a -> p("\\b" + a + "\\b").matcher(text).find());
			if (verb == null && !named && !(s.name.equals("Smithing") && text.contains("smithing")))
			{
				continue;
			}
			String what = text.replaceAll("\\b(what|which|how|high|much|level|levels|lvl|do|does|i|you|need|needed|required|is|are|to|for|at|can|when|will|be|able|the|a|an|my|have|must|before|start|ing|it|take|takes|now|yet)\\b", " ");
			for (String a : s.aliases)
			{
				what = what.replaceAll("\\b" + a + "\\b", " ");
			}
			for (String v : s.verbs)
			{
				what = v.isEmpty() ? what : what.replaceAll("\\b" + v + "(?:ing|s)?\\b", " ");
			}
			what = what.replaceAll("\\s+", " ").trim();
			if (what.isEmpty() || what.matches("\\d+"))
			{
				continue;
			}
			Integer need = null;
			String label = what;
			SageKnowledge.Entry item = wiki.named(what, e -> e.r != null);
			item = item == null && s.name.equals("Smithing") ? wiki.named(what + " bar", e -> e.r != null) : item;
			if (item != null)
			{
				for (SageKnowledge.Recipe r : item.r)
				{
					if (r.s != null && r.s.containsKey(s.name) && (need == null || !r.mem))
					{
						need = need == null ? r.s.get(s.name) : Math.min(need, r.s.get(s.name));
						label = item.t.toLowerCase(Locale.ROOT);
						topic = item;
					}
				}
			}
			if (need == null)
			{
				String stem = what.replaceAll("(?:ies|es|s)$", "").replaceAll("\\b(ore|ores|rock|rocks|tree|trees|logs?|spots?|raw)\\b", "").trim();
				stem = stem.equals("rune") && s.name.equals("Mining") ? "runite" : stem;
				for (List<Object> u : s.unlocks)
				{
					if (stem.length() > 2 && u.get(1).toString().toLowerCase(Locale.ROOT).contains(stem))
					{
						need = ((Number) u.get(0)).intValue();
						label = u.get(1).toString();
						break;
					}
				}
			}
			if (need == null)
			{
				continue;
			}
			int have = level(s.name);
			String it = Character.toUpperCase(label.charAt(0)) + label.substring(1);
			return have >= need
				? pick("Yes, you can: ", "You're set. ", "No trouble for you. ", "You're past that. ") + pick(it + " needs " + need + " " + s.name + " and you have " + have + ".", need + " " + s.name + " for " + label + "; you're " + have + ".")
				: pick("Not yet. ", "Soon! ", "A little more training first. ") + pick(it + " needs " + need + " " + s.name + " and you're " + have + ".", need + " " + s.name + " is the mark, and you're at " + have + ".") + distance(s.name, need);
		}
		return null;
	}

	private String distance(String skill, int goal)
	{
		long left = me.xpNeeded(skill, goal);
		return left > 0 ? pick(" That's " + num(left) + " xp to go.", " " + num(left) + " xp away.", "") : "";
	}

	// ================================================================ "What should I mine", "best agility course"

	private String whatToDo(String text)
	{
		Matcher m = p("\\b(?:what|which) (?:\\w+ )?(?:should|can|could|do) i (?:be )?(\\w+?)(?:ing)?(?: now| next| at my level| for xp| first| right now| f2p)?$|\\bbest (?:thing )?(?:to )?(\\w+)(?: course| target| crop| creature)?(?: for me| at my level| to (?:do|use|steal|hunt|plant|grow|burn))?$").matcher(text);
		String verb = null;
		if (m.find())
		{
			verb = m.group(1) != null ? m.group(1) : m.group(2);
		}
		if (text.matches(".*\\bagility course\\b.*") && !text.matches(".*\\b(where is|the \\w+ agility course)\\b.*"))
		{
			verb = "run";
		}
		if (text.matches(".*\\b(what|which) bones\\b.*"))
		{
			return pick("The biggest you can get cheaply. ", "Big bones, if you can: 15 xp each against 4.5 for plain ones. ", "Go big: ") + pick("Hill giants, moss giants and ice giants all drop big bones.", "Any giant will supply you with big bones.") + (members() ? " Dragon bones are 72 xp each." : "");
		}
		if (verb == null || verb.length() < 3)
		{
			return null;
		}
		for (Skill s : sheet.skills)
		{
			for (String v : s.verbs)
			{
				if (v.isEmpty() || !v.equals(verb) && !v.equals(verb + "e"))
				{
					continue;
				}
				int have = level(s.name);
				List<List<Object>> open = s.unlocks.stream().filter(u -> ((Number) u.get(0)).intValue() <= have && (usable(u) || s.members)).collect(Collectors.toList());
				if (open.isEmpty())
				{
					return null;
				}
				List<Object> best = open.get(open.size() - 1);
				List<Object> up = upcoming(s, have);
				return pick("At " + have + " " + s.name + ", ", "You're " + have + " " + s.name + ", so ", "For your " + have + " " + s.name + ": ") + best.get(1) + pick(" is the top of your range", " would be my pick", " is the best you've unlocked") + "."
					+ (open.size() > 2 ? pick(" For something easier, ", " Or drop back to ") + open.get(open.size() - 2).get(1) + "." : "")
					+ (up == null ? "" : pick(" Next is ", " Then ") + up.get(1) + " at " + ((Number) up.get(0)).intValue() + ".") + membersNote(s.members);
			}
		}
		return null;
	}

	// ================================================================ Spells and prayers

	private String powers(String text)
	{
		boolean spellTalk = text.matches(".*\\b(spells?|cast|runes for|what runes|runes do i need|teleport|teleports|teleporting|alch|alchemy|enchant|superheat|telegrab|strike|bolt|blast|wave|surge)\\b.*");
		boolean prayerTalk = text.matches(".*\\b(prayers?|protect|piety|chivalry|smite|rigour|augury|redemption|retribution|preserve|steel skin|ultimate strength|eagle eye|mystic might|thick skin)\\b.*");
		if (!spellTalk && !prayerTalk)
		{
			return null;
		}
		String asked = text.replaceAll("\\bhigh (?:level )?(?:alch|alchemy)\\b", "high level alchemy").replaceAll("\\blow (?:level )?(?:alch|alchemy)\\b", "low level alchemy")
			.replaceAll("\\b(?:pro|protect|protection)(?: from)? (?:melee|meele)\\b", "protect from melee").replaceAll("\\b(?:pro|protect|protection)(?: from)? (?:ranged|missiles|missles|arrows)\\b", "protect from missiles")
			.replaceAll("\\b(?:pro|protect|protection)(?: from)? (?:magic|mage)\\b", "protect from magic").replaceAll("\\b(varrock|lumbridge|falador|camelot|ardougne|trollheim|watchtower) (?:tele|tp)\\b", "$1 teleport")
			.replaceAll("\\bteleport (?:me )?(?:back )?to (?:the )?(varrock|lumbridge|falador|camelot|ardougne|trollheim|watchtower)\\b", "$1 teleport").replaceAll("\\bsuperheat\\b(?! item)", "superheat item")
			.replaceAll("^(?:what is |how do i |whats )?(?:alch|alchemy|alching)$", "$0 high level alchemy");
		Power named = null;
		boolean prayer = false;
		for (Power x : sheet.spells)
		{
			named = asked.contains(x.name.toLowerCase(Locale.ROOT)) && (named == null || x.name.length() > named.name.length()) ? x : named;
		}
		for (Power x : sheet.prayers)
		{
			if (asked.contains(x.name.toLowerCase(Locale.ROOT)))
			{
				named = x;
				prayer = true;
			}
		}
		if (named != null)
		{
			String skill = prayer ? "Prayer" : "Magic";
			int have = level(skill);
			String you = have >= named.level ? pick(" You can use it already.", " You've got the level for it.", " You're " + have + ", so go ahead.") : pick(" You're " + have + ", so not yet.", " You need " + (named.level - have) + " more levels.") + distance(skill, named.level);
			String extra = named.name.endsWith("Alchemy") ? pick(" It turns an item into gold.", " Cast it on an item and it becomes coins.") : "";
			return (prayer ? pick(named.name + " (" + named.level + " Prayer) " + verbless(named.does) + ".", "At " + named.level + " Prayer you get " + named.name + ". It " + verbless(named.does) + ".")
				: pick(named.name + " takes " + named.level + " Magic and " + SageExpert.list(Arrays.asList(named.does.split(", ")), "and") + " runes.", "For " + named.name + " you need " + SageExpert.list(Arrays.asList(named.does.split(", ")), "and") + " runes, at " + named.level + " Magic.",
					named.level + " Magic. The runes: " + SageExpert.list(Arrays.asList(named.does.split(", ")), "and") + ".")) + extra + you + membersNote(named.members);
		}
		if (prayerTalk && text.matches(".*\\b(what|which|best|my|available|unlocked|list)\\b.*\\bprayers?\\b.*") && !text.matches(".*\\b(point|points|potion|potions|bones|xp|train|level|lvl|boosts?|raises|gear|tools?|outfit|bring|unlocks?|cape|guild|\\d+)\\b.*|^(?:what is|whats|what does) (?:a |the )?prayers?(?: do| mean| skill)?$"))
		{
			return powerList(sheet.prayers, "Prayer", "prayers");
		}
		if (spellTalk && text.matches(".*\\bteleport\\w*\\b.*") && !text.matches(".*\\b(wilderness|tablet|tab|jewell?ery|item)\\b.*"))
		{
			List<Power> ports = sheet.spells.stream().filter(x -> x.name.endsWith("Teleport") && (members() || !x.members)).collect(Collectors.toList());
			int have = level("Magic");
			List<String> can = ports.stream().filter(x -> x.level <= have).map(x -> x.name.replace(" Teleport", "") + " (" + x.level + ")").collect(Collectors.toList());
			return pick("Open your spellbook and pick a teleport. ", "Teleports live in your spellbook. ", "With runes and the right Magic level. ") + (can.isEmpty() ? "Varrock comes first, at 25 Magic." : pick("Yours: ", "You can cast ", "At " + have + " Magic you have ") + SageExpert.list(can, "and") + ".")
				+ pick(" The home teleport to Lumbridge is always free.", " And Home Teleport to Lumbridge costs nothing.");
		}
		if (spellTalk && text.matches(".*\\b(what|which|best|strongest|good|available|my)\\b.*\\bspells?\\b.*"))
		{
			return powerList(sheet.spells, "Magic", "spells");
		}
		return null;
	}

	private static String verbless(String does)
	{
		return does.startsWith("+") ? "gives " + does : does.replace("boosted stats last", "makes boosted stats last").replace("hitpoints recover", "makes hitpoints recover");
	}

	private String powerList(List<Power> all, String skill, String word)
	{
		int have = level(skill);
		List<Power> can = all.stream().filter(x -> x.level <= have && (members() || !x.members)).sorted(Comparator.comparingInt(x -> -x.level)).collect(Collectors.toList());
		if (can.isEmpty())
		{
			return pick("None yet. Train a little " + skill + " first.", "You haven't unlocked any " + word + " yet.");
		}
		Power up = all.stream().filter(x -> x.level > have && (members() || !x.members)).min(Comparator.comparingInt(x -> x.level)).orElse(null);
		String best = "";
		if (word.equals("spells"))
		{
			Power attack = can.stream().filter(x -> x.name.matches(".*(Strike|Bolt|Blast|Wave|Surge)")).findFirst().orElse(null);
			best = attack == null ? "" : pick("Your strongest attack spell is " + attack.name + " (" + attack.does + "). ", attack.name + " hits hardest at your level. ");
		}
		return best + pick("At " + have + " " + skill + " your best " + word + " are ", "Your top " + word + ": ", "You've unlocked " + can.size() + " " + word + ", including ") + SageExpert.list(can.stream().limit(5).map(x -> x.name + " (" + x.level + ")").collect(Collectors.toList()), "and") + "."
			+ (up == null ? "" : pick(" Next: ", " Coming up: ") + up.name + " at " + up.level + ".");
	}

	// ================================================================ "How many lobsters to 60 fishing"

	private String countTo(String text)
	{
		Matcher m = p("\\bhow many (.+?) (?:to|until|till|for|before|do i need)\\b(.*)").matcher(text);
		if (!m.find())
		{
			return null;
		}
		String what = m.group(1);
		String rest = m.group(2);
		for (Object[] x : XP_EACH)
		{
			Skill s = sheet.skills.stream().filter(k -> k.name.equals(x[1])).findFirst().orElse(null);
			if (s == null || !what.contains((String) x[0]) || s.aliases.stream().noneMatch(a -> p("\\b" + a + "\\b").matcher(rest).find()))
			{
				continue;
			}
			Matcher n = NUMBER.matcher(rest);
			int have = level(s.name);
			int goal = n.find() ? Integer.parseInt(n.group(1)) : have + 1;
			long left = me.xpNeeded(s.name, goal);
			if (left <= 0)
			{
				return pick("None! You're already " + have + " " + s.name + ".", "Zero. You passed " + goal + " already.");
			}
			long count = (long) Math.ceil(left / (double) x[2]);
			return pick("About " + num(count) + ".", num(count) + ", give or take.", "Roughly " + num(count) + " " + what + ".") + pick(" They're " + x[2] + " xp each, and you need " + num(left) + ".", " That's " + num(left) + " xp to " + goal + " " + s.name + " at " + x[2] + " each.");
		}
		return null;
	}

	// ================================================================ The whole account

	private String overall(String text)
	{
		if (text.matches("^(?:show |show me |what are |whats |what is |check |list |view |tell me )*(?:all )?my (?:stats|levels|skills|skill levels|levels and xp)$|^(?:stats|my stats|levels|skills)$"))
		{
			List<String> all = new ArrayList<>();
			for (String s : ALL)
			{
				all.add(s + " " + level(s));
			}
			return pick("Combat " + me.combatLevel() + ", total " + me.totalLevel() + ". ", "You're combat " + me.combatLevel() + " with " + me.totalLevel() + " total. ") + String.join(", ", all) + ".";
		}
		boolean highest = text.matches(".*\\b(highest|best|strongest|top) (skill|stat|level|skills|stats)\\b.*") && text.matches(".*\\b(my|i|me)\\b.*") && !text.matches(".*\\b(money|xp|gp|train)\\b.*");
		boolean lowest = text.matches(".*\\b(lowest|worst|weakest) (skill|stat|level|skills|stats)\\b.*");
		if (highest || lowest)
		{
			List<String> order = new ArrayList<>();
			for (String s : ALL)
			{
				if (members() || highest || !isMembers(s))
				{
					order.add(s);
				}
			}
			order.sort(Comparator.comparingInt(s -> highest ? -level(s) : level(s)));
			List<String> three = order.stream().limit(3).map(s -> s + " (" + level(s) + ")").collect(Collectors.toList());
			return highest ? pick("Your pride and joy: ", "Top of the pile: ", "You're best at ") + SageExpert.list(three, "and") + "." : pick("Your lowest are ", "These need some love: ", "Bringing up the rear: ") + SageExpert.list(three, "and") + "." + pick(" Early levels come fast, so they're quick wins.", " A few minutes in each goes a long way.");
		}
		if (text.matches(".*\\b(clos\\w+|near\\w*|nearly|almost)\\b.*\\b(level|levels|levell?ing|level up)\\b.*") && !text.matches(".*\\bcombat\\b.*") || text.matches("^(?:when do i level up|when will i level(?: up)?|whats my next level|next level|next level up)$"))
		{
			String best = null;
			long left = Long.MAX_VALUE;
			for (String s : ALL)
			{
				long x = level(s) < 99 && (members() || !isMembers(s)) ? me.xpNeeded(s, level(s) + 1) : -1;
				if (x > 0 && x < left)
				{
					left = x;
					best = s;
				}
			}
			return best == null ? null : pick("Closest is " + best + ": " + num(left) + " xp to " + (level(best) + 1) + ".", best + " will be next, just " + num(left) + " xp from " + (level(best) + 1) + ".", "Give " + best + " another " + num(left) + " xp and you'll hear fireworks.");
		}
		if (text.matches(".*\\bnext combat level\\b.*|.*\\bcombat level up\\b.*|.*\\braise my combat level\\b.*|.*\\bincrease my combat level\\b.*"))
		{
			return combatUp();
		}
		if (text.matches(".*\\b(rate|judge|review|roast|thoughts on|think of|how is|hows) my (?:account|stats|levels|progress|build)\\b.*|^(?:how am i doing|am i doing (?:good|well|ok|okay)|how good (?:am i|is my account)|help me with my account)$"))
		{
			List<String> order = new ArrayList<>(Arrays.asList(ALL));
			order.sort(Comparator.comparingInt(s -> -level(s)));
			String weak = null;
			for (String s : ALL)
			{
				weak = (members() || !isMembers(s)) && (weak == null || level(s) < level(weak)) ? s : weak;
			}
			return pick("Combat " + me.combatLevel() + ", total level " + me.totalLevel() + ": ", "Let me look you over. Combat " + me.combatLevel() + ", " + me.totalLevel() + " total. ") + pick("a proper adventurer. ", "you've put the hours in. ", "respectable! ")
				+ pick("Your " + order.get(0) + " (" + level(order.get(0)) + ") stands out. ", "I admire that " + level(order.get(0)) + " " + order.get(0) + ". ") + pick(weak + " at " + level(weak) + " could use some attention.", "I'd give " + weak + " a little love; it's only " + level(weak) + ".");
		}
		return null;
	}

	private boolean isMembers(String skill)
	{
		return sheet.skills.stream().anyMatch(s -> s.name.equals(skill) && s.members);
	}

	/** Which levels would bring the next combat level. */
	private String combatUp()
	{
		String[] skills = {"Attack", "Strength", "Defence", "Hitpoints", "Ranged", "Magic", "Prayer"};
		int now = (int) combat(null, 0);
		List<String> ways = new ArrayList<>();
		for (String s : skills)
		{
			for (int add = 1; add <= 12 && level(s) + add <= 99; add++)
			{
				if ((int) combat(s, add) > now)
				{
					ways.add(add + " " + s);
					break;
				}
			}
		}
		ways.sort(Comparator.comparingInt(w -> Integer.parseInt(w.substring(0, w.indexOf(' ')))));
		return pick("You're combat level " + now + ". ", "Combat " + now + " now. ") + pick("Any of these would bring the next: ", "To go up, gain one of these: ", "The next level takes either ") + SageExpert.list(ways.stream().limit(4).map(w -> w + (w.startsWith("1 ") ? " level" : " levels")).collect(Collectors.toList()), "or") + ".";
	}

	private double combat(String plus, int add)
	{
		Map<String, Integer> l = new HashMap<>();
		for (String s : new String[]{"Attack", "Strength", "Defence", "Hitpoints", "Ranged", "Magic", "Prayer"})
		{
			l.put(s, level(s) + (s.equals(plus) ? add : 0));
		}
		double base = 0.25 * (l.get("Defence") + l.get("Hitpoints") + l.get("Prayer") / 2);
		double melee = 0.325 * (l.get("Attack") + l.get("Strength"));
		double ranged = 0.325 * (l.get("Ranged") * 3 / 2);
		double magic = 0.325 * (l.get("Magic") * 3 / 2);
		return base + Math.max(melee, Math.max(ranged, magic));
	}

	private String slayerMaster(String text)
	{
		if (!text.matches(".*\\bslayer (?:master|masters|task|tasks|assignment)\\b.*") || text.matches(".*\\b(what is a slayer (?:task|master)|cape)\\b.*"))
		{
			return null;
		}
		int cb = me.combatLevel();
		Object[] best = MASTERS[0];
		for (Object[] m : MASTERS)
		{
			if (cb >= (int) m[2] && (m[3].equals("") || level("Slayer") >= 50))
			{
				best = m;
			}
		}
		SageKnowledge.Entry e = wiki.byTitle((String) best[0]);
		if (e != null && e.p != null && !e.p.isEmpty())
		{
			places.put(e, e.t);
		}
		Object[] up = null;
		for (Object[] m : MASTERS)
		{
			up = up == null && cb < (int) m[2] ? m : up;
		}
		return pick("At combat " + cb + ", go to " + best[0] + " in " + best[1] + ".", best[0] + " in " + best[1] + " is your best master for now.", "Ask " + best[0] + " in " + best[1] + " for a task.")
			+ (up == null ? "" : pick(" At " + up[2] + " combat" + up[3] + " you can move up to " + up[0] + ".", " " + up[0] + " comes next, at " + up[2] + " combat" + up[3] + ".")) + membersNote(true);
	}
}
