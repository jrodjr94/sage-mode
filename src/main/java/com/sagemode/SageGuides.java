package com.sagemode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sage Aldric's progression advice: money-making methods and training routes that suit the player's
 * levels and world type. The routes are commonly used, well-established spots; prices come live from
 * the Grand Exchange through the {@link SageChat.Toolbox}.
 */
final class SageGuides
{

	private static String pick(String... options)
	{
		return Say.pick(options);
	}

	private SageGuides()
	{
	}

	// ================================================================ Money methods (gathering and skilling)

	/** A way to make money without fighting: what to do, the level needed, and what you sell. */
	private static final class MoneyMethod
	{
		final String what;
		final String skill;   // null if no level needed
		final int level;
		final boolean members;
		final String sells;   // item priced on the Grand Exchange
		final String where;
		final String[] places;  // wiki titles to guide the player to, tried in order

		MoneyMethod(String what, String skill, int level, boolean members, String sells, String where, String... places)
		{
			this.what = what;
			this.skill = skill;
			this.level = level;
			this.members = members;
			this.sells = sells;
			this.where = where;
			this.places = places;
		}
	}

	private static final MoneyMethod[] MONEY = {
		new MoneyMethod("Collecting cowhides", null, 1, false, "Cowhide", "the cow fields east of Lumbridge", "Cow", "Lumbridge"),
		new MoneyMethod("Killing chickens for feathers", null, 1, false, "Feather", "the chicken pens around Lumbridge", "Chicken", "Lumbridge"),
		new MoneyMethod("Mining iron ore", "Mining", 15, false, "Iron ore", "Al Kharid or the south-east Varrock mine", "Al Kharid", "Varrock"),
		new MoneyMethod("Fly fishing trout and salmon", "Fishing", 20, false, "Raw salmon", "Barbarian Village", "Barbarian Village"),
		new MoneyMethod("Mining coal", "Mining", 30, false, "Coal", "the Barbarian Village mine", "Barbarian Village"),
		new MoneyMethod("Chopping willow logs", "Woodcutting", 30, false, "Willow logs", "Draynor Village", "Draynor Village"),
		new MoneyMethod("Telegrabbing Wines of Zamorak", "Magic", 33, false, "Wine of zamorak", "the Chaos Temple near Goblin Village", "Chaos Temple (Asgarnia)", "Goblin Village"),
		new MoneyMethod("Catching lobsters", "Fishing", 40, false, "Raw lobster", "Musa Point on Karamja", "Musa Point", "Karamja"),
		new MoneyMethod("Harpooning swordfish", "Fishing", 50, false, "Raw swordfish", "Musa Point on Karamja", "Musa Point", "Karamja"),
		new MoneyMethod("Chopping yew logs", "Woodcutting", 60, false, "Yew logs", "Edgeville or Falador", "Edgeville", "Falador"),
		new MoneyMethod("Picking flax", null, 1, true, "Flax", "the flax field south of Seers' Village", "Seers' Village"),
		new MoneyMethod("Spinning flax into bow strings", "Crafting", 10, true, "Bow string", "the spinning wheel in Seers' Village", "Seers' Village"),
	};

	// ================================================================ Training routes

	/** One stretch of a training route: levels from-to, what to do, and where. */
	private static final class Step
	{
		final int from;
		final int to;
		final String what;
		final String where;
		final String[] places;  // wiki titles to guide the player to, tried in order

		Step(int from, int to, String what, String where, String... places)
		{
			this.from = from;
			this.to = to;
			this.what = what;
			this.where = where;
			this.places = places;
		}
	}

	private static final Step[] MELEE_FREE = {
		new Step(1, 10, "kill chickens and cows", "around Lumbridge", "Cow", "Chicken", "Lumbridge"),
		new Step(10, 20, "fight goblins and Al Kharid warriors", "east of Lumbridge and in Al Kharid palace", "Al Kharid warrior", "Goblin", "Al Kharid"),
		new Step(20, 30, "fight barbarians or flesh crawlers", "in Barbarian Village or the Stronghold of Security", "Barbarian Village", "Stronghold of Security"),
		new Step(30, 40, "fight hill giants", "in Edgeville Dungeon (a brass key gives a shortcut)", "Hill Giant", "Edgeville Dungeon"),
		new Step(40, 60, "fight moss giants", "in the Varrock Sewers", "Moss giant", "Varrock Sewers"),
		new Step(60, 99, "fight ogress warriors", "at Corsair Cove, after The Corsair Curse", "Ogress Warrior", "Corsair Cove"),
	};
	private static final Step[] MELEE_MEMBERS = {
		new Step(1, 40, "fight sand crabs", "on the Hosidius coast in Great Kourend", "Sand Crab", "Hosidius"),
		new Step(40, 60, "fight sand crabs or ammonite crabs", "in Hosidius, or on Fossil Island after Bone Voyage", "Sand Crab", "Hosidius"),
		new Step(60, 99, "do Slayer tasks or the Nightmare Zone", "(any Slayer master; the Nightmare Zone in Yanille needs several quests)"),
	};
	private static final Step[] FISHING = {
		new Step(1, 20, "net shrimp and anchovies", "in Lumbridge Swamp or Draynor Village", "Draynor Village", "Lumbridge"),
		new Step(20, 40, "fly fish trout and salmon (fly fishing rod and feathers)", "at Barbarian Village", "Barbarian Village"),
		new Step(40, 99, "catch lobsters with a lobster pot", "at Musa Point on Karamja", "Musa Point", "Karamja"),
	};
	private static final Step[] WOODCUTTING = {
		new Step(1, 15, "chop regular trees", "almost anywhere, e.g. around Lumbridge", "Lumbridge"),
		new Step(15, 30, "chop oak trees", "in Draynor Village or west of Varrock", "Draynor Village", "Varrock"),
		new Step(30, 60, "chop willow trees", "in Draynor Village", "Draynor Village"),
		new Step(60, 99, "chop yew trees", "in Edgeville or Falador", "Edgeville", "Falador"),
	};
	private static final Step[] MINING = {
		new Step(1, 15, "mine copper and tin", "in Lumbridge Swamp or the south-east Varrock mine", "Lumbridge", "Varrock"),
		new Step(15, 99, "mine iron ore, dropping it for speed", "in Al Kharid or the south-east Varrock mine", "Al Kharid", "Varrock"),
	};
	private static final Step[] COOKING = {
		new Step(1, 99, "cook the fish you catch, moving up as your Fishing grows", "on a range, like the one in Lumbridge Castle", "Lumbridge"),
	};
	private static final Step[] FIREMAKING = {
		new Step(1, 15, "burn regular logs", "in any open space, like the Grand Exchange", "Grand Exchange", "Varrock"),
		new Step(15, 30, "burn oak logs", "in any open space"),
		new Step(30, 99, "burn willow logs (maple logs from 45 on members)", "in any open space"),
	};
	private static final Step[] SMITHING = {
		new Step(1, 99, "smelt bars and smith items, starting with bronze and moving up a metal as you can",
			"at the Al Kharid or Edgeville furnace and the west Varrock anvils"),
	};
	private static final Step[] PRAYER = {
		new Step(1, 99, "bury bones; big bones from hill giants give much faster xp", ""),
	};
	private static final Step[] CRAFTING = {
		new Step(1, 20, "make leather items from tanned cowhides", "(the tanner is in Al Kharid)", "Al Kharid"),
		new Step(20, 99, "make gold jewellery, then gem jewellery", "at the Edgeville or Al Kharid furnace", "Edgeville", "Al Kharid"),
	};
	private static final Step[] RUNECRAFT = {
		new Step(1, 99, "craft runes from rune essence (Rune Mysteries unlocks Runecraft)", "starting at the Air altar south of Falador", "Falador"),
	};

	// ================================================================ Milestones

	/** Gear milestones for Attack (weapons) and Defence (armour). */
	private static final Object[][] MILESTONES = {
		{5, "steel"}, {10, "black"}, {20, "mithril"}, {30, "adamant"}, {40, "rune"}, {60, "dragon"},
	};

	// ================================================================ Answers

	/** "How do I make money?" for this player: what they can do now, plus what to train next. */
	static String moneyPlan(SageChat.Toolbox toolbox, String combatSuggestion, java.util.Map<SageKnowledge.Entry, String> fightPlaces,
		SageKnowledge knowledge, java.util.Map<SageKnowledge.Entry, String> places, boolean fightsOnly)
	{
		int combat = toolbox.combatLevel();
		boolean members = toolbox.membersWorld();

		List<String> methods = new ArrayList<>();
		List<String> fromGuides = guideMethods(toolbox, knowledge, places, fightsOnly);
		if (!fromGuides.isEmpty())
		{
			methods.addAll(fromGuides);
			combatSuggestion = null; // the wiki's guides already cover the best fights, with real profit figures
		}
		List<long[]> order = new ArrayList<>();
		for (int i = 0; i < MONEY.length && fromGuides.isEmpty() && !(fightsOnly && combatSuggestion != null); i++)
		{
			MoneyMethod m = MONEY[i];
			if (m.members && !members)
			{
				continue;
			}
			Integer have = m.skill == null ? null : toolbox.level(m.skill);
			if (m.skill != null && (have == null || have < m.level))
			{
				continue;
			}
			order.add(new long[]{i, toolbox.priceOf(m.sells)});
		}
		order.sort((a, b) -> Long.compare(b[1], a[1])); // best-selling first
		for (long[] o : order.subList(0, Math.min(3, order.size())))
		{
			MoneyMethod m = MONEY[(int) o[0]];
			addPlace(knowledge, places, m.places, m.what + " " + m.sells + " " + m.where);
			String price = o[1] > 0 ? ", about " + String.format("%,d", o[1]) + " gp each" : "";
			methods.add(m.what + " (" + m.where + price + ")");
		}

		StringBuilder out = new StringBuilder();
		if (combat < 20)
		{
			out.append(pick("At combat level " + combat + ", big monsters and bosses are a way off, so start simple. ",
				"You're just starting out at combat " + combat + ", so let's keep it simple and safe. ",
				"Bosses can wait! At combat " + combat + ", the easy money is in gathering. "));
		}
		if (!methods.isEmpty())
		{
			out.append(fromGuides.isEmpty()
				? pick("Money you can make now: ", "Good earners for you: ", "With your levels, try: ",
					"Here's what pays for you right now: ")
				: pick("From the wiki's money making guides, you can do: ", "The wiki's guides say these pay best for you: ",
					"Going by the wiki's money making guides: ", "Best earners in the wiki's guides that fit you: "))
				.append(String.join("; ", methods)).append(". ");
		}
		if (combat >= 20 && combatSuggestion != null)
		{
			out.append(combatSuggestion).append(' ');
			for (java.util.Map.Entry<SageKnowledge.Entry, String> fight : fightPlaces.entrySet())
			{
				places.putIfAbsent(fight.getKey(), fight.getValue());
			}
		}
		out.append(nextMilestone(toolbox, knowledge, places));
		if (!members)
		{
			out.append(" (Free-to-play only, since you're on a free world.)");
		}
		return out.toString().trim();
	}

	/**
	 * The best methods from the wiki's money making guides that this player can do right now: members only
	 * on members worlds, skill and quest requirements met, ranked by profit an hour at current prices.
	 */
	static List<String> guideMethods(SageChat.Toolbox toolbox, SageKnowledge knowledge, java.util.Map<SageKnowledge.Entry, String> places,
		boolean fightsOnly)
	{
		List<String> out = new ArrayList<>();
		if (knowledge == null || knowledge.moneyGuides().isEmpty())
		{
			return out;
		}
		boolean members = toolbox.membersWorld();
		List<Object[]> ranked = new ArrayList<>();
		for (SageKnowledge.MoneyGuide g : knowledge.moneyGuides())
		{
			boolean fight = g.c != null && g.c.toLowerCase(Locale.ROOT).contains("combat");
			if (g.m && !members || fightsOnly && !fight || !meetsRequirements(toolbox, g))
			{
				continue;
			}
			double made = perHour(toolbox, g.out, false);
			double spent = perHour(toolbox, g.in, true);
			if (made > spent && spent >= 0)
			{
				ranked.add(new Object[]{g, Math.round(made - spent), Math.round(spent)});
			}
		}
		ranked.sort((a, b) -> Long.compare((long) b[1], (long) a[1]));
		// Always the best one, plus two others from the runners-up, so the advice isn't the same three every time
		List<Object[]> shown = new ArrayList<>(ranked.subList(0, Math.min(1, ranked.size())));
		List<Object[]> others = new ArrayList<>();
		for (Object[] r : ranked.subList(shown.size(), Math.min(8, ranked.size())))
		{
			if ((long) r[1] * 6 >= (long) ranked.get(0)[1] || others.size() < 2)
			{
				others.add(r);
			}
		}
		java.util.Collections.shuffle(others);
		others = new ArrayList<>(others.subList(0, Math.min(2, others.size())));
		others.sort((a, b) -> Long.compare((long) b[1], (long) a[1]));
		shown.addAll(others);
		List<String> noPlace = new ArrayList<>();
		for (Object[] r : shown)
		{
			SageKnowledge.MoneyGuide g = (SageKnowledge.MoneyGuide) r[0];
			SageKnowledge.Entry place = null;
			SageKnowledge.Entry monster = null;
			for (String link : g.links == null ? java.util.Collections.<String>emptyList() : g.links)
			{
				SageKnowledge.Entry e = knowledge.byTitle(link);
				if (e == null || e.p == null || e.p.isEmpty())
				{
					continue;
				}
				place = place == null && "place".equals(e.k) ? e : place;
				monster = monster == null && "monster".equals(e.k) && g.t.toLowerCase(Locale.ROOT).contains(e.t.toLowerCase(Locale.ROOT)) ? e : monster;
			}
			long supplies = (long) r[2];
			String line = g.t + " (about " + shortGp((long) r[1]) + " an hour" + (place != null ? ", " + place.t : "") + (g.w ? ", takes you into the Wilderness" : "")
				+ (supplies >= 20_000 ? ", but you'd need about " + shortGp(supplies) + " of supplies an hour" : "") + ")";
			// One destination per method, in the order they're listed, so "the 2nd one" means the second method
			SageKnowledge.Entry target = monster != null ? monster : place;
			if (target == null || places.containsKey(target))
			{
				noPlace.add(line);
			}
			else
			{
				places.put(target, g.t);
				out.add(line);
			}
		}
		out.addAll(noPlace);
		return out;
	}

	static boolean meetsRequirements(SageChat.Toolbox toolbox, SageKnowledge.MoneyGuide g)
	{
		if (g.skills != null)
		{
			for (java.util.Map.Entry<String, Integer> need : g.skills.entrySet())
			{
				Integer have = need.getKey().equals("Combat") ? Integer.valueOf(toolbox.combatLevel()) : toolbox.level(need.getKey());
				if (have == null || need.getValue() == null || have < need.getValue())
				{
					return false;
				}
			}
		}
		if (g.quests != null)
		{
			for (String quest : g.quests)
			{
				if (Boolean.FALSE.equals(toolbox.questDone(quest)))
				{
					return false;
				}
			}
		}
		return true;
	}

	/**
	 * Value of [item, amount, own value] rows at current prices. Selling pays the Grand Exchange's 2% tax.
	 * For supplies, returns -1 if any price is unknown, since a missing cost would flatter the method.
	 */
	static double perHour(SageChat.Toolbox toolbox, List<List<Object>> rows, boolean supplies)
	{
		double total = 0;
		if (rows == null)
		{
			return 0;
		}
		for (List<Object> row : rows)
		{
			if (row.size() < 2 || row.get(0) == null || !(row.get(1) instanceof Number))
			{
				continue;
			}
			String item = row.get(0).toString();
			double amount = ((Number) row.get(1)).doubleValue();
			boolean ownValue = row.size() > 2 && row.get(2) instanceof Number;
			boolean coins = item.equalsIgnoreCase("coins");
			double price = ownValue ? ((Number) row.get(2)).doubleValue() : coins ? 1 : toolbox.priceOf(item);
			if (price < 0 || price == 0 && !ownValue)
			{
				if (supplies)
				{
					return -1;
				}
				continue;
			}
			total += amount * price * (supplies || ownValue || coins ? 1 : 0.98);
		}
		return total;
	}

	/** 60283 -> "60k", 1_250_000 -> "1.3m" */
	static String shortGp(long gp)
	{
		if (gp >= 1_000_000)
		{
			return String.format("%.1fm", gp / 1_000_000.0).replace(".0m", "m");
		}
		if (gp >= 10_000)
		{
			return (gp / 1000) + "k";
		}
		return String.format("%,d", gp) + " gp";
	}

	/** The next gear milestone, and the training spot for the player's current melee level. */
	static String nextMilestone(SageChat.Toolbox toolbox, SageKnowledge knowledge, java.util.Map<SageKnowledge.Entry, String> places)
	{
		int attack = levelOf(toolbox, "Attack");
		int strength = levelOf(toolbox, "Strength");
		int defence = levelOf(toolbox, "Defence");
		int lowest = Math.min(attack, defence);
		for (Object[] m : MILESTONES)
		{
			int level = (int) m[0];
			if (lowest < level && (!"dragon".equals(m[1]) || toolbox.membersWorld()))
			{
				Step step = stepFor(toolbox.membersWorld() ? MELEE_MEMBERS : MELEE_FREE, lowest);
				if (step != null)
				{
					addPlace(knowledge, places, step.places, step.what + " " + step.where);
				}
				return pick("Next goal: ", "Your next milestone: ", "Aim for this next: ")
					+ "Attack and Defence " + level + " for " + m[1] + " gear (you're at " + attack
					+ " Attack, " + strength + " Strength, " + defence + " Defence)."
					+ (step != null ? pick(" To get there, ", " The quickest way: ", " Meanwhile, ") + phrase(step) + "." : "");
			}
		}
		if (!toolbox.membersWorld())
		{
			return "You can wear rune, the best free-to-play gear. Raise Strength and Hitpoints for faster kills.";
		}
		return "Your melee stats are strong. Slayer tasks are a great next step for both xp and money.";
	}

	/** False if the section says it needs a quest the player hasn't finished. */
	private static boolean open(SageChat.Toolbox toolbox, SageKnowledge knowledge, SageKnowledge.GuideStep step)
	{
		if (step.links == null || step.s == null || !step.s.matches("(?i).*(complet|requires?|finish).*"))
		{
			return true;
		}
		for (String link : step.links)
		{
			SageKnowledge.Entry e = knowledge.byTitle(link);
			if (e != null && "quest".equals(e.k) && Boolean.FALSE.equals(toolbox.questDone(e.t)))
			{
				return false;
			}
		}
		return true;
	}

	/** Training advice from the wiki's guide for the skill: the section for the player's level and the next one. */
	private static String wikiTraining(SageChat.Toolbox toolbox, String skill, SageKnowledge knowledge,
		java.util.Map<SageKnowledge.Entry, String> places)
	{
		if (knowledge == null || skill == null || skill.isEmpty())
		{
			return null;
		}
		boolean melee = skill.matches("Attack|Strength|Defence|Combat");
		SageKnowledge.TrainingGuide guide = knowledge.trainingGuide(melee ? "Melee" : skill, toolbox.membersWorld());
		if (guide == null && melee)
		{
			guide = knowledge.trainingGuide(skill, toolbox.membersWorld());
		}
		if (guide == null || guide.steps.size() < 3) // too thin to be a plan
		{
			return null;
		}
		int level = skill.equals("Combat")
			? Math.min(levelOf(toolbox, "Attack"), Math.min(levelOf(toolbox, "Strength"), levelOf(toolbox, "Defence")))
			: levelOf(toolbox, skill);
		SageKnowledge.GuideStep now = null;
		for (SageKnowledge.GuideStep step : guide.steps)
		{
			// Sections overlap; the one that starts latest, then the narrowest, is the most specific
			if (step.from <= level && level < step.to && open(toolbox, knowledge, step)
				&& (now == null || step.from > now.from || step.from == now.from && step.to < now.to))
			{
				now = step;
			}
		}
		SageKnowledge.GuideStep next = null;
		for (SageKnowledge.GuideStep step : guide.steps)
		{
			if (now != null && step.from > level && open(toolbox, knowledge, step) && (next == null || step.from < next.from))
			{
				next = step;
			}
		}
		if (now == null)
		{
			return null;
		}
		for (SageKnowledge.GuideStep step : next == null ? new SageKnowledge.GuideStep[]{now} : new SageKnowledge.GuideStep[]{now, next})
		{
			if (step.links != null)
			{
				SageKnowledge.Entry spot = null;
				for (String link : step.links)
				{
					SageKnowledge.Entry e = knowledge.byTitle(link);
					if (e == null || e.p == null || e.p.isEmpty())
					{
						continue;
					}
					if ("place".equals(e.k))
					{
						spot = e;
						break;
					}
					// A monster is only the destination if the section is about it, not just one that roams nearby
					if (spot == null && "monster".equals(e.k) && step.h.toLowerCase(Locale.ROOT).contains(e.t.toLowerCase(Locale.ROOT)))
					{
						spot = e;
					}
				}
				if (spot != null)
				{
					places.putIfAbsent(spot, step.h);
				}
			}
		}
		String name = skill.equals("Combat") ? "combat" : skill;
		StringBuilder out = new StringBuilder(pick(
			"The wiki's " + guide.t + " guide says, for level " + level + " " + name + ": ",
			"From the wiki's " + guide.t + " guide (you're " + level + " " + name + "): ",
			"Going by the wiki's " + guide.t + " guide, at " + level + " " + name + ": "));
		out.append(now.h.replaceAll("^[^A-Za-z\"']+", "")).append(now.to < 99 ? " until " + now.to : "").append(". ").append(now.s == null ? "" : now.s);
		if (next != null)
		{
			out.append(pick(" From ", " Then from ", " Next up, from ")).append(next.from).append(": ").append(next.h).append('.');
		}
		return out.toString().replace("..", ".").replaceAll("\\s{2,}", " ").trim();
	}

	/** "How do I train fishing?" -> the spot for the player's level, and the next one. Null if unknown skill. */
	static String trainingPlan(SageChat.Toolbox toolbox, String skillWord, SageKnowledge knowledge,
		java.util.Map<SageKnowledge.Entry, String> places)
	{
		String skill = normaliseSkill(skillWord);
		String fromWiki = wikiTraining(toolbox, skill, knowledge, places);
		if (fromWiki != null)
		{
			return fromWiki;
		}
		Step[] route;
		String note = "";
		boolean members = toolbox.membersWorld();
		switch (skill)
		{
			case "Attack":
			case "Strength":
			case "Defence":
			case "Hitpoints":
			case "Combat":
				route = members ? MELEE_MEMBERS : MELEE_FREE;
				break;
			case "Ranged":
				route = members ? MELEE_MEMBERS : MELEE_FREE;
				note = " Use a bow or crossbow, and keep some distance.";
				break;
			case "Magic":
				route = members ? MELEE_MEMBERS : MELEE_FREE;
				note = " Cast your strongest strike or bolt spell; alchemy and teleports add xp too.";
				break;
			case "Fishing":
				route = FISHING;
				break;
			case "Woodcutting":
				route = WOODCUTTING;
				break;
			case "Mining":
				route = MINING;
				break;
			case "Cooking":
				route = COOKING;
				break;
			case "Firemaking":
				route = FIREMAKING;
				break;
			case "Smithing":
				route = SMITHING;
				break;
			case "Prayer":
				route = PRAYER;
				break;
			case "Crafting":
				route = CRAFTING;
				break;
			case "Runecraft":
				route = RUNECRAFT;
				break;
			default:
				return null;
		}

		int level = skill.equals("Combat")
			? Math.min(levelOf(toolbox, "Attack"), Math.min(levelOf(toolbox, "Strength"), levelOf(toolbox, "Defence")))
			: levelOf(toolbox, skill);
		Step now = stepFor(route, level);
		Step next = null;
		for (Step s : route)
		{
			if (now != null && s.from >= now.to)
			{
				next = s;
				break;
			}
		}
		if (now != null)
		{
			addPlace(knowledge, places, now.places, now.what + " " + now.where);
		}
		if (next != null)
		{
			addPlace(knowledge, places, next.places, next.what + " " + next.where);
		}
		String name = skill.equals("Combat") ? "combat" : skill;
		StringBuilder out = new StringBuilder();
		out.append(pick("For " + name + " at level " + level + ": ", "At " + level + " " + name + ", ",
			"Here's my advice for " + name + " (you're " + level + "): ", "With " + level + " " + name + ", "));
		if (now != null)
		{
			out.append(phrase(now)).append(now.to < 99 ? " until " + now.to : "").append(".");
		}
		if (next != null)
		{
			out.append(pick(" From " + next.from + ", ", " Once you hit " + next.from + ", ", " At " + next.from + ", switch: "))
				.append(phrase(next)).append(".");
		}
		out.append(note);
		if (route == MELEE_FREE || route == MELEE_MEMBERS)
		{
			out.append(members ? "" : " (Free-to-play spots, since you're on a free world.)");
		}
		return out.toString();
	}

	/** Words like "att", "melee" or "fishing" -> a skill name, "Combat" for general fighting. */
	static String normaliseSkill(String word)
	{
		String w = word == null ? "" : word.toLowerCase(Locale.ROOT).trim();
		switch (w)
		{
			case "":
			case "combat":
			case "melee":
			case "fighting":
			case "stats":
			case "my stats":
			case "my account":
			case "account":
				return "Combat";
			case "defense":
				return "Defence";
			case "runecrafting":
				return "Runecraft";
			case "range":
				return "Ranged";
			case "mage":
				return "Magic";
			case "hp":
				return "Hitpoints";
			default:
				return w.isEmpty() ? "Combat" : Character.toUpperCase(w.charAt(0)) + w.substring(1);
		}
	}

	/** Adds the first of these wiki titles that the Sage can guide to (has map coordinates). */
	private static void addPlace(SageKnowledge knowledge, java.util.Map<SageKnowledge.Entry, String> places, String[] titles,
		String description)
	{
		if (knowledge == null || places == null)
		{
			return;
		}
		for (String title : titles)
		{
			SageKnowledge.Entry e = knowledge.byTitle(title);
			if (e != null && e.p != null && !e.p.isEmpty())
			{
				places.putIfAbsent(e, description);
				return;
			}
		}
	}

	/** "fight hill giants in Edgeville Dungeon" */
	private static String phrase(Step step)
	{
		return step.where.isEmpty() ? step.what : step.what + " " + step.where;
	}

	private static Step stepFor(Step[] route, int level)
	{
		for (Step s : route)
		{
			if (level >= s.from && level < s.to)
			{
				return s;
			}
		}
		return route.length == 0 ? null : route[route.length - 1];
	}

	private static int levelOf(SageChat.Toolbox toolbox, String skill)
	{
		Integer level = toolbox.level(skill);
		return level == null ? 1 : level;
	}
}
