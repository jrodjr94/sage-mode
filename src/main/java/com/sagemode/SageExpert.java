package com.sagemode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Questions that need some working out from the scrolls and the player's account, rather than one looked-up
 * fact: comparing things, recipes, shops, gear, food, resources, the nearest bank, rewards, goals.
 */
class SageExpert
{
	private static final String ME = "(?:i|you|we|u|one|ya)";
	private static final Pattern VERSUS = p("^(?:is |are |whats |what is |which is |whos |compare |how does |how do )*(?:better |stronger |tougher |harder |best |worse |weaker )?(?:the )?(?:difference between )?(.+?) (?:vs|versus|or|and|(?:better|stronger|tougher|harder|worse|weaker|easier|worth more|more expensive) than|compare to|compared to|compare with) (?:the |an? )?(.+?)$");
	private static final Pattern IS_COMPARISON = p("\\b(vs|versus|difference between|compared?|than|better|stronger|tougher|harder|worse|weaker)\\b");
	private static final Pattern BUY = p("\\b(?:where|how) (?:can|do|could|would|should|to) ?" + ME + "? ?(?:go to )?(?:buy|purchase|cop) (.+)|\\b(?:who|what shop|which shop|what store|where) (?:sells?|stocks?) (.+)|\\bwhere (?:is|are) (.+) sold\\b");
	private static final Pattern MAKE = p("\\bhow (?:do|can|would|does|to|are) ?" + ME + "? ?(?:make|craft|smith|smelt|cook|brew|fletch|bake|create|build|forge|mix)(?:ing)? (.+)|\\b(?:recipe|ingredients|materials|mats) (?:for|to make) (.+)|\\bneed(?:ed)? (?:to|for) (?:make|making|craft|crafting|smith|smithing|smelt|smelting|cook|cooking|brew|brewing|bake|baking) (.+)|\\bwhat (?:is|goes|goes into|are) (.+) made (?:of|from|with)\\b");
	private static final Pattern CAN_MAKE = p("\\bwhat (?:can|could|should) " + ME + " (?:be )?(make|craft|smith|smelt|cook|fletch|brew|bake|fish|catch|mine|chop|cut)(?:ing)?\\b|\\bwhat (fish|ores?|logs|trees|rocks) can " + ME + "\\b|\\bwhat can " + ME + " .*\\b(cooking|smithing|crafting|fletching|herblore|fishing|mining|woodcutting)\\b");
	private static final Pattern EQUIP = p("\\bcan " + ME + " (?:wear|wield|equip|use) (.+)|\\bwhat (?:level|stats|attack|defence|reqs?|requirements) (?:do " + ME + " need |is needed |for |are needed |to )*(?:to )?(?:wear |wield |equip |use |for )(.+)|\\b(?:requirements|reqs|level) (?:for|to wear|to wield|to equip) (.+)|\\bneed a quest (?:for|to wear) (.+)");
	private static final Pattern BEST_GEAR = p("\\b(?:what|which|whats|best|good|strongest|recommend|suggest|upgrade)\\b.*\\b(weapon|weapons|sword|scimitar|wear$|wear now|armou?r|gear|setup|helm|helmet|platebody|body|legs|platelegs|shield|amulet|necklace|boots|gloves|ring|cape|bow|staff)\\b");
	private static final Pattern GEAR_WORDS = p("\\b(should|best|for me|for my|my level|use|wear|wield|get|upgrade|strongest|good|next)\\b");
	private static final Pattern FOOD = p("\\b(?:what|which|whats|best|good|cheap|cheapest|recommend)\\b.*\\b(food|foods|to eat|eat|heals?|healing)\\b|^(?:i )?(?:need|want|out of|no) (?:some |more )?food$");
	private static final Pattern GATHER = p("\\bwhere (?:can|do|should|to|could|would) ?" + ME + "? ?(?:go )?(?:to )?(mine|chop|cut|fish|catch|find|get|gather)(?: down| for| some| the)* (.+)|\\bwhere (?:are |is |the |all |can i find )*(yews?|willows?|oaks?|maples?|coal|iron|copper|tin|clay|lobsters?|swordfish|teaks?)( trees?| rocks?| spots?| at)*$|\\b(?:best|good|closest|nearest) (?:place|spot)s? to (mine|chop|cut|fish|catch)(?: for| some)* (.+)");
	private static final Pattern NEAREST = p("\\b(?:nearest|closest|nearby|near(?: me| here| by)?|around here)\\b");
	private static final Pattern AROUND = p("\\b(whats|what is|what|who is|whos|whose|anything|anyone|monsters?|things?)\\b.*\\b(near me|nearby|near here|around here|around me|close by|in this area)\\b");
	private static final Pattern MONSTERS_IN = p("\\b(?:what|which|whats)\\b.*\\b(?:monsters?|creatures|enemies|mobs|npcs|things|live|lives|spawns?|kill)\\b.*\\b(?:in|at|around|inside|near) (?:the )?(.+)$");
	private static final Pattern REWARDS = p("\\b(rewards?|what do " + ME + " get (?:from|for|out of)|what (?:does|do|will) .* (?:unlock|give)|unlocks?|worth doing|why should i do|point of doing)\\b");
	private static final Pattern HOW_TO_KILL = p("\\b(?:how (?:do|can|should|would|to) ?" + ME + "? ?(?:kill|beat|fight|defeat|solo|slay|do)|tips?|strategy|strat|strats|advice|guide|best way to (?:kill|beat|fight)|what should i (?:bring|use|take)|what to bring|prepare|ready) ?(?:for|on|to|against|with)? (.+)");
	private static final Pattern HOW_MANY = p("\\bhow many (.+?) (?:kills )?(?:to|until|till|for|before|do i need|would it take)\\b(.*)");
	private static final Pattern LEVEL_GOAL = p("\\b(?:how (?:long|fast|quick|much|many|far|close)|when (?:will|do|can)|time)\\b.*?\\b(\\d{1,2})\\b");
	private static final Pattern AFFORD = p("\\b(?:can i afford|have enough (?:gp|money|gold|coins)? ?(?:for|to buy)|am i able to buy|enough for) (.+)");
	private static final Pattern GOAL = p("\\b(whats the (?:move|play|plan)|give me a goal|set me a goal|new goal|next goal|what should i work on|whats next for me|what is next for me|what next for me|what now|what should i aim for|what am i missing|how do i progress|what should i do next|where do i go from here|next step)\\b");
	private static final Pattern QUEST_PICK = p("\\b(easiest|easy|first|best|quick|quickest|fastest|short|most xp|good|next)\\b.*\\bquests?\\b|\\bquests?\\b.*\\b(easiest|first|best|most xp|most experience|give the most|good xp)\\b");

	/** Everyday words for how the game works -> the scroll that explains it. */
	private static final Object[][] TOPICS = {
		{p("\\b(what happens (when|if) (i|you) die|when (i|you) die|if i die|lose my (stuff|items)|death mechanics?|keep on death)\\b"), "Items Kept on Death", "Death"},
		{p("\\bcombat triangle\\b"), "Combat triangle"},
		{p("\\b(how does the wilderness work|what is the wilderness|whats the wilderness|the wildy)\\b"), "Wilderness"},
		{p("\\b(membership|become a member|get members|go members|how do bonds? work|what is a bond|whats a bond)\\b"), "Old school bond", "Membership"},
		{p("\\b(max hit|maximum hit)\\b(?!.*\\b(of|does|do) )"), "Maximum melee hit"},
		{p("\\bprayer flick(ing)?\\b"), "Prayer flicking", "Prayer"},
		{p("\\b(safe ?spot(ting)?)\\b"), "Safespot"},
		{p("\\bgame ticks?\\b|\\bwhat is a tick\\b"), "Game tick"},
		{p("\\b(iron ?man( mode)?)\\b"), "Ironman Mode"},
		{p("\\bgod wars( happen)?\\b(?!.*dungeon)"), "God Wars"},
		{p("\\b(high (level )?alch(emy)?|alching)\\b"), "High Level Alchemy"},
		{p("\\b(special attacks?|how do specs? work)\\b"), "Special attacks"},
		{p("\\b(how does (the )?(ge|grand exchange) work)\\b"), "Grand Exchange"},
		{p("\\b(how does combat level work|combat level calculated|how is combat)\\b"), "Combat level"},
	};

	/** Resources: name in the question, skill, level, the page of the rock/tree/spot, members only. */
	private static final Object[][] RESOURCES = {
		{"clay", "Mining", 1, "Clay rocks", false}, {"copper", "Mining", 1, "Copper rocks", false}, {"tin", "Mining", 1, "Tin rocks", false},
		{"iron", "Mining", 15, "Iron rocks", false}, {"silver", "Mining", 20, "Silver rocks", false}, {"coal", "Mining", 30, "Coal rocks", false},
		{"gold", "Mining", 40, "Gold rocks", false}, {"mithril", "Mining", 55, "Mithril rocks", false},
		{"adamantite", "Mining", 70, "Adamantite rocks", false}, {"runite", "Mining", 85, "Runite rocks", false},
		{"logs", "Woodcutting", 1, "Tree", false}, {"oak", "Woodcutting", 15, "Oak tree", false}, {"willow", "Woodcutting", 30, "Willow tree", false},
		{"teak", "Woodcutting", 35, "Teak tree", true}, {"maple", "Woodcutting", 45, "Maple tree", false}, {"mahogany", "Woodcutting", 50, "Mahogany tree", true},
		{"yew", "Woodcutting", 60, "Yew tree", false}, {"magic", "Woodcutting", 75, "Magic tree", true}, {"redwood", "Woodcutting", 90, "Redwood tree", true},
		{"shrimp", "Fishing", 1, "Fishing spot (small net, bait)", false}, {"sardine", "Fishing", 5, "Fishing spot (small net, bait)", false},
		{"herring", "Fishing", 10, "Fishing spot (small net, bait)", false}, {"anchov", "Fishing", 15, "Fishing spot (small net, bait)", false},
		{"trout", "Fishing", 20, "Rod Fishing spot (lure, bait)", false}, {"pike", "Fishing", 25, "Rod Fishing spot (lure, bait)", false},
		{"salmon", "Fishing", 30, "Rod Fishing spot (lure, bait)", false}, {"tuna", "Fishing", 35, "Fishing spot (cage, harpoon)", false},
		{"lobster", "Fishing", 40, "Fishing spot (cage, harpoon)", false}, {"swordfish", "Fishing", 50, "Fishing spot (cage, harpoon)", false},
		{"monkfish", "Fishing", 62, "Fishing spot (Piscatoris Fishing Colony)", true}, {"shark", "Fishing", 76, "Fishing spot (big net, harpoon)", true},
	};

	private static final Map<String, String> VERB_SKILL = new HashMap<>();

	static
	{
		String[][] verbs = {{"smith", "Smithing"}, {"smelt", "Smithing"}, {"cook", "Cooking"}, {"bake", "Cooking"}, {"craft", "Crafting"},
			{"fletch", "Fletching"}, {"brew", "Herblore"}, {"fish", "Fishing"}, {"catch", "Fishing"}, {"mine", "Mining"}, {"chop", "Woodcutting"},
			{"cut", "Woodcutting"}, {"ore", "Mining"}, {"ores", "Mining"}, {"rocks", "Mining"}, {"logs", "Woodcutting"}, {"trees", "Woodcutting"}};
		for (String[] v : verbs)
		{
			VERB_SKILL.put(v[0], v[1]);
		}
	}

	private final SageChat chat;
	private SageKnowledge wiki;
	private SageChat.Toolbox me;
	/** Places this answer can guide to, with a label for each. */
	final Map<SageKnowledge.Entry, String> places = new LinkedHashMap<>();
	/** What the answer was about, so "where is it?" works next. */
	SageKnowledge.Entry topic;

	SageExpert(SageChat chat)
	{
		this.chat = chat;
	}

	private static Pattern p(String regex)
	{
		return Pattern.compile(regex);
	}

	private static String pick(String... options)
	{
		return Say.pick(options);
	}

	/** An answer worked out from the scrolls and the account, or null to let the ordinary look-up handle it. */
	String answer(String text, SageKnowledge knowledge, SageChat.Toolbox toolbox)
	{
		wiki = knowledge;
		me = toolbox;
		places.clear();
		topic = null;
		if (wiki == null)
		{
			return null;
		}
		String found = goals(text);
		found = found != null ? found : nearest(text);
		found = found != null ? found : compare(text);
		found = found != null ? found : afford(text);
		found = found != null ? found : canMake(text);
		found = found != null ? found : make(text);
		found = found != null ? found : buy(text);
		found = found != null ? found : equip(text);
		found = found != null ? found : gather(text);
		found = found != null ? found : howMany(text);
		found = found != null ? found : quests(text);
		found = found != null ? found : howToKill(text);
		found = found != null ? found : food(text);
		found = found != null ? found : bestGear(text);
		found = found != null ? found : monstersIn(text);
		found = found != null ? found : topics(text);
		return found;
	}

	// ================================================================ Finding things

	private static String group(Matcher m)
	{
		for (int i = 1; i <= m.groupCount(); i++)
		{
			if (m.group(i) != null)
			{
				return tidy(m.group(i));
			}
		}
		return null;
	}

	private static String tidy(String s)
	{
		return s.replaceAll("^(?:a|an|the|some|my|any|for|good|new)\\s+", "").replaceAll("^(?:a|an|the|some)\\s+", "")
			.replaceAll("\\s+(?:from|please|now|here|at my level|right now|in f2p|as f2p|for f2p|f2p|on f2p)$", "").trim();
	}

	/** The best match of one kind for a phrase: exact name first, then nickname, then the general search. */
	private SageKnowledge.Entry thing(String phrase, Predicate<SageKnowledge.Entry> wanted)
	{
		if (phrase == null || phrase.isEmpty())
		{
			return null;
		}
		SageKnowledge.Entry e = wiki.named(phrase, wanted);
		if (e != null)
		{
			return e;
		}
		SageKnowledge.Match match = wiki.find(phrase);
		if (match.entry != null && wanted.test(match.entry))
		{
			return match.entry;
		}
		return null;
	}

	private static boolean monster(SageKnowledge.Entry e)
	{
		return "monster".equals(e.k);
	}

	private static boolean item(SageKnowledge.Entry e)
	{
		return "item".equals(e.k);
	}

	private boolean members()
	{
		return me != null && me.membersWorld();
	}

	private boolean allowed(SageKnowledge.Entry e)
	{
		return members() || !SageChat.membersOnly(e);
	}

	private int level(String skill)
	{
		Integer level = me == null ? null : me.level(skill);
		return level == null ? 1 : level;
	}

	private long price(String item)
	{
		return me == null ? -1 : me.priceOf(item);
	}

	/** How many the player has in the bank (if seen), inventory and worn. */
	private int owned(String item)
	{
		int count = 0;
		for (String where : new String[]{"inventory", "equipment", "bank"})
		{
			Map<String, Integer> items = me == null ? null : me.items(where);
			if (items != null)
			{
				for (Map.Entry<String, Integer> i : items.entrySet())
				{
					if (i.getKey().equalsIgnoreCase(item))
					{
						count += i.getValue();
					}
				}
			}
		}
		return count;
	}

	private static String gp(long amount)
	{
		return amount >= 100_000 ? SageGuides.shortGp(amount) : String.format("%,d gp", amount);
	}

	private static String lower(String title)
	{
		return title.substring(0, 1).toLowerCase(Locale.ROOT) + title.substring(1);
	}

	static String list(List<String> given, String last)
	{
		List<String> items = given.stream().map(s -> s.replaceAll("\\.$", "")).collect(Collectors.toList());
		if (items.size() < 2)
		{
			return items.isEmpty() ? "" : items.get(0);
		}
		return String.join(", ", items.subList(0, items.size() - 1)) + " " + last + " " + items.get(items.size() - 1);
	}

	// ================================================================ Goals

	private String goals(String text)
	{
		if (!GOAL.matcher(text).find() || me == null)
		{
			return null;
		}
		List<String> ideas = new ArrayList<>();
		// A skill that's closest to its next round number
		String[] skills = members()
			? new String[]{"Attack", "Strength", "Defence", "Ranged", "Magic", "Prayer", "Mining", "Smithing", "Fishing", "Cooking", "Woodcutting",
				"Firemaking", "Crafting", "Runecraft", "Agility", "Thieving", "Slayer", "Farming", "Herblore", "Fletching", "Hunter", "Construction"}
			: new String[]{"Attack", "Strength", "Defence", "Ranged", "Magic", "Prayer", "Mining", "Smithing", "Fishing", "Cooking", "Woodcutting",
				"Firemaking", "Crafting", "Runecraft"};
		List<String> close = new ArrayList<>(Arrays.asList(skills));
		Collections.shuffle(close);
		close.sort(Comparator.comparingInt(s -> 10 - level(s) % 10));
		for (String s : close)
		{
			int now = level(s);
			if (now < 99)
			{
				int target = Math.min(99, now - now % 10 + 10);
				ideas.add(pick("push " + s + " from " + now + " to " + target, "take " + s + " up to " + target + " (you're at " + now + ")",
					"get " + target + " " + s + ", you're only " + (target - now) + (target - now == 1 ? " level" : " levels") + " off"));
			}
			if (ideas.size() == 2)
			{
				break;
			}
		}
		List<SageKnowledge.Entry> quests = questsToDo();
		if (!quests.isEmpty())
		{
			SageKnowledge.Entry q = quests.get(Say.number(Math.min(4, quests.size())));
			topic = q;
			String why = q.rw != null && q.rw.size() > 1 ? " for " + lower(q.rw.get(1 + Say.number(Math.min(2, q.rw.size() - 1)))).replaceAll("\\.$", "") : "";
			ideas.add(pick("finish " + q.t + why, "tick off " + q.t + why, "do " + q.t + why));
		}
		SageKnowledge.Entry upgrade = upgrade("weapon", false);
		if (upgrade != null && owned(upgrade.t) == 0)
		{
			long cost = price(upgrade.t);
			ideas.add(pick("save up for a " + lower(upgrade.t), "buy yourself a " + lower(upgrade.t)) + (cost > 0 ? " (" + gp(cost) + ")" : ""));
		}
		if (ideas.isEmpty())
		{
			return null;
		}
		Collections.shuffle(ideas);
		String first = ideas.get(0);
		StringBuilder out = new StringBuilder(pick("Here's one: ", "How about this: ", "If I were in your boots, I'd ", "A worthy goal: ", "My advice: ", "Try this: "));
		out.append(first).append('.');
		if (ideas.size() > 1)
		{
			out.append(pick(" After that, ", " Or ", " If that bores you, ", " Then ")).append(ideas.get(1)).append('.');
		}
		return out.toString();
	}

	/** Unfinished quests this player has the levels for, easiest first. */
	private List<SageKnowledge.Entry> questsToDo()
	{
		List<String> order = Arrays.asList("novice", "intermediate", "experienced", "master", "grandmaster", "special");
		List<SageKnowledge.Entry> out = new ArrayList<>();
		for (SageKnowledge.Entry e : wiki.entries())
		{
			if (!"quest".equals(e.k) || e.field("difficulty") == null || !allowed(e) || me == null || !Boolean.FALSE.equals(me.questDone(e.t)))
			{
				continue;
			}
			if (meets(e.field("requirements")))
			{
				out.add(e);
			}
		}
		out.sort(Comparator.comparingInt(e -> {
			int at = order.indexOf(e.field("difficulty").toLowerCase(Locale.ROOT));
			return (at < 0 ? 9 : at) * 10 + (e.field("length") == null ? 5 : e.field("length").toLowerCase(Locale.ROOT).contains("short") ? 0 : 4);
		}));
		return out;
	}

	private static final Pattern NEEDS_LEVEL = p("(\\d{1,2})\\+? ([A-Z][a-z]+)");

	private boolean meets(String requirements)
	{
		if (requirements == null)
		{
			return true;
		}
		Matcher m = NEEDS_LEVEL.matcher(requirements);
		while (m.find())
		{
			if (m.group(2).equals("Quest") ? me.questPoints() < Integer.parseInt(m.group(1))
				: me.level(m.group(2)) != null && me.level(m.group(2)) < Integer.parseInt(m.group(1)))
			{
				return false;
			}
		}
		for (String part : requirements.split(";"))
		{
			SageKnowledge.Entry quest = wiki.byTitle(part.replaceAll("(?i)completion of|completed|the quest", "").trim());
			if (quest != null && "quest".equals(quest.k) && Boolean.FALSE.equals(me.questDone(quest.t)))
			{
				return false;
			}
		}
		return true;
	}

	// ================================================================ Nearest

	private String nearest(String text)
	{
		int[] here = me == null ? null : me.location();
		if (AROUND.matcher(text).find())
		{
			return here == null ? null : around(here);
		}
		if (!NEAREST.matcher(text).find())
		{
			return null;
		}
		String what = tidy(text.replaceAll("\\b(where|wheres|is|are|the|nearest|closest|nearby|near|me|here|by|around|whats|what|find|show|to|a|an)\\b", " ").replaceAll("\\s+", " ").trim());
		what = what.replaceAll("^(?:cooking )?ranged?$", "range").replaceAll("^trees?$", "tree");
		if (what.isEmpty())
		{
			return null;
		}
		SageKnowledge.Entry best = null;
		String where = "";
		List<List<Object>> spots = wiki.near(what);
		if (spots != null)
		{
			best = new SageKnowledge.Entry();
			best.k = "place";
			best.p = new ArrayList<>();
			String the = "the nearest " + what;
			best.t = the;
			int closest = Integer.MAX_VALUE;
			for (List<Object> s : spots)
			{
				int[] point = {((Number) s.get(0)).intValue(), ((Number) s.get(1)).intValue(), ((Number) s.get(2)).intValue()};
				int d = SageChat.distanceTo(here, Collections.singletonList(point));
				if (d < closest)
				{
					closest = d;
					best.p = new ArrayList<>(Collections.singletonList(point));
					where = s.size() > 3 && s.get(3) != null ? s.get(3).toString() : "";
				}
			}
			if (where.isEmpty() && !best.p.isEmpty() && best.p.get(0)[1] < 4200)
			{
				String place = wiki.nearestPlace(best.p.get(0));
				where = place == null ? "" : place;
			}
			places.put(best, what);
			return where.isEmpty()
				? pick("I know where " + the + " is.", "Ah, " + the + "? It's not far.", "I've got one marked.")
				: pick("The closest " + what + " is in " + where + ".", where + " has the nearest " + what + ".", "For " + article(what) + ", head to " + where + ".",
					"That'd be the " + what + " in " + where + ".");
		}
		best = wiki.named(what, e -> "object".equals(e.k));
		best = best != null ? best : thing(what, e -> e.p != null && !e.p.isEmpty() || e.sp != null);
		if (best == null)
		{
			best = resource(what) == null ? null : wiki.byTitle((String) resource(what)[3]);
		}
		if (best == null)
		{
			return null;
		}
		topic = best;
		SageKnowledge.Area area = SageChat.nearestArea(here, chat.openAreas(wiki, best, false));
		places.put(best, best.t);
		if (area == null)
		{
			if (best.p == null || best.p.isEmpty())
			{
				return null;
			}
			SageKnowledge.Entry spot = closestPoint(best, here);
			places.clear();
			places.put(spot, best.t);
			String place = wiki.nearestPlace(spot.p.get(0));
			String thing = lower(best.t);
			return place == null ? pick("I can take you to the closest " + thing + ".", "I know where the nearest " + thing + " is.")
				: pick("The nearest " + thing + " is around " + place + ".", "Closest " + thing + "? By " + place + ".", place + " has one nearby.");
		}
		return pick("The nearest " + lower(best.t) + " is " + at(area.n) + ".", "Closest to you: " + at(area.n) + ".", "Look " + at(area.n) + ", that's the closest spot.",
			"Your best bet from here is " + at(area.n) + ".");
	}

	/** The entry with only its spot nearest the player. */
	private static SageKnowledge.Entry closestPoint(SageKnowledge.Entry e, int[] here)
	{
		SageKnowledge.Entry copy = new SageKnowledge.Entry();
		copy.t = e.t;
		copy.k = "place";
		copy.p = new ArrayList<>(Collections.singletonList(e.p.stream()
			.min(Comparator.comparingInt((int[] q) -> SageChat.distanceTo(here, Collections.singletonList(q)))).orElse(e.p.get(0))));
		return copy;
	}

	/** "In the grounds behind the palace" -> "in the grounds...", "Al Kharid mine" -> "at Al Kharid mine". */
	private static String at(String area)
	{
		return area.matches("^(In|Next to|Near|North|South|East|West|Between|Outside|Behind|Inside|Under|Around|By|On|Along|Just|At|Along)\\b.*") ? lower(area) : "at " + area;
	}

	/** The nearest bank, altar, furnace and so on, ready to navigate to. Null if the scrolls don't know one. */
	SageKnowledge.Entry nearestSpot(String what, SageKnowledge knowledge, SageChat.Toolbox toolbox)
	{
		String w = what.replaceAll("^(?:the|a|an) ", "").replaceAll("^(?:nearest|closest) ", "").replaceAll("^ranged$|^cooking range$", "range").replaceAll("s$", "").trim();
		String found = answer("nearest " + w, knowledge, toolbox);
		SageKnowledge.Entry spot = found == null || places.isEmpty() ? null : places.keySet().iterator().next();
		return spot == null || spot.p == null || spot.p.isEmpty() ? null : spot;
	}

	private static String article(String word)
	{
		return ("aeiou".indexOf(word.charAt(0)) >= 0 ? "an " : "a ") + word;
	}

	private String around(int[] here)
	{
		Map<String, Integer> close = new HashMap<>();
		for (SageKnowledge.Entry e : wiki.entries())
		{
			boolean npc = "npc".equals(e.k) || "shop".equals(e.k);
			if (!npc && !monster(e) || e.qo || !allowed(e))
			{
				continue;
			}
			List<int[]> points = new ArrayList<>();
			if (e.sp != null)
			{
				for (SageKnowledge.Area a : e.sp)
				{
					if (a.p != null && (members() || !a.m))
					{
						points.addAll(a.p);
					}
				}
			}
			else if (e.p != null && !e.en)
			{
				points = e.p;
			}
			for (int[] q : points)
			{
				if (q[2] == here[2] && Math.max(Math.abs(q[0] - here[0]), Math.abs(q[1] - here[1])) <= 40)
				{
					String label = monster(e) ? e.t + (e.field("combat") == null ? "" : " (level " + SageChat.firstNumber(e.field("combat")) + ")") : e.t;
					close.merge(label, Math.max(Math.abs(q[0] - here[0]), Math.abs(q[1] - here[1])), Math::min);
				}
			}
		}
		if (close.isEmpty())
		{
			return pick("It's quiet around here. My scrolls don't list anyone nearby.", "Nobody my scrolls know of is close by.", "Just us two, as far as I can tell.");
		}
		List<String> names = close.entrySet().stream().sorted(Map.Entry.comparingByValue()).limit(12).map(Map.Entry::getKey).collect(Collectors.toList());
		Collections.shuffle(names);
		return pick("Around here you'll find ", "Close by: ", "Within a short walk: ", "Look around and you'll spot ") + list(names.subList(0, Math.min(6, names.size())), "and") + ".";
	}

	// ================================================================ Comparing

	private static final String[] SLOT_NAMES = {"stab attack", "slash attack", "crush attack", "magic attack", "ranged attack", "stab defence", "slash defence",
		"crush defence", "magic defence", "ranged defence", "strength", "ranged strength", "magic damage", "prayer"};

	private String compare(String text)
	{
		if (!IS_COMPARISON.matcher(text).find())
		{
			return null;
		}
		Matcher m = VERSUS.matcher(text);
		if (!m.find())
		{
			return null;
		}
		String left = tidy(m.group(1).replaceAll("^(?:is|are|whats|which is)\\s+", ""));
		String right = tidy(m.group(2).replaceAll("\\s+(?:better|stronger|harder|tougher)$", ""));
		SageKnowledge.Entry a = thing(left, e -> true);
		SageKnowledge.Entry b = thing(right, a == null ? e -> true : e -> a.k.equals(e.k));
		if (a == null || b == null || a == b)
		{
			return null;
		}
		topic = a;
		if (monster(a) && monster(b))
		{
			Integer ca = SageChat.firstNumber(a.field("combat"));
			Integer cb = SageChat.firstNumber(b.field("combat"));
			Integer ha = SageChat.firstNumber(a.field("hitpoints"));
			Integer hb = SageChat.firstNumber(b.field("hitpoints"));
			if (ca == null || cb == null)
			{
				return null;
			}
			SageKnowledge.Entry tough = ca >= cb ? a : b;
			SageKnowledge.Entry soft = tough == a ? b : a;
			String out = ca.equals(cb) ? pick("They're an even match: both level " + ca + ".", "Neither, by level: both are " + ca + ".")
				: pick(tough.t + " is the tougher one: level " + Math.max(ca, cb) + " against " + Math.min(ca, cb) + ".",
					tough.t + " wins that fight, level " + Math.max(ca, cb) + " to " + Math.min(ca, cb) + ".",
					"I'd fear " + tough.t + " more. It's level " + Math.max(ca, cb) + "; " + soft.t + " is only " + Math.min(ca, cb) + ".");
			if (ha != null && hb != null)
			{
				out += pick(" Hitpoints: ", " As for health: ") + a.t + " " + ha + ", " + b.t + " " + hb + ".";
			}
			long la = chat.expectedLoot(wiki, a);
			long lb = chat.expectedLoot(wiki, b);
			if (la > 0 && lb > 0 && la != lb)
			{
				SageKnowledge.Entry rich = la > lb ? a : b;
				out += pick(" " + rich.t + " pays better, around " + gp(Math.max(la, lb)) + " a kill.", " For loot, go with " + rich.t + " (about " + gp(Math.max(la, lb)) + " a kill).");
			}
			return out;
		}
		if (a.eq != null && b.eq != null)
		{
			return compareGear(a, b);
		}
		if (item(a) && item(b))
		{
			Integer ha = heals(a);
			Integer hb = heals(b);
			if (ha != null && hb != null)
			{
				SageKnowledge.Entry more = ha >= hb ? a : b;
				return pick(more.t + " heals more: ", "For healing, " + lower(more.t) + ": ") + a.t + " " + ha + ", " + b.t + " " + hb + "." + priceNote(a, b);
			}
			String note = priceNote(a, b);
			return note.isEmpty() ? null : first(a) + " " + first(b) + note;
		}
		return a.s == null || b.s == null ? null : first(a) + " " + first(b);
	}

	private String priceNote(SageKnowledge.Entry a, SageKnowledge.Entry b)
	{
		long pa = price(a.t);
		long pb = price(b.t);
		return pa > 0 && pb > 0 ? pick(" Price-wise, ", " On the Exchange, ") + lower(a.t) + " is " + gp(pa) + " and " + lower(b.t) + " " + gp(pb) + "." : "";
	}

	private static String first(SageKnowledge.Entry e)
	{
		return e.s == null ? e.t + "." : e.s.split("(?<=[.!?])\\s+(?=[A-Z])")[0];
	}

	private String compareGear(SageKnowledge.Entry a, SageKnowledge.Entry b)
	{
		if (!sameSlot(a.eq.sl, b.eq.sl))
		{
			return pick("Those go in different slots (" + a.eq.sl + " and " + b.eq.sl + "), so you can use both!", "No need to choose: one's worn on the " + a.eq.sl + " slot, the other on the " + b.eq.sl + ".");
		}
		double sa = power(a);
		double sb = power(b);
		SageKnowledge.Entry best = sa >= sb ? a : b;
		SageKnowledge.Entry other = best == a ? b : a;
		List<String> better = new ArrayList<>();
		for (int i = 0; i < Math.min(best.eq.b.size(), other.eq.b.size()); i++)
		{
			int gap = best.eq.b.get(i) - other.eq.b.get(i);
			if (gap > 0)
			{
				better.add(gap + ":" + "+" + best.eq.b.get(i) + " " + SLOT_NAMES[i] + " to " + (other.eq.b.get(i) >= 0 ? "+" : "") + other.eq.b.get(i));
			}
		}
		better.sort(Comparator.comparingInt((String s) -> Integer.parseInt(s.substring(0, s.indexOf(':')))).reversed());
		List<String> shown = better.stream().limit(2).map(s -> s.substring(s.indexOf(':') + 1)).collect(Collectors.toList());
		if (shown.isEmpty())
		{
			return pick("There's nothing in it; their bonuses are the same.", "They're equal, stat for stat. Wear whichever looks better.");
		}
		String out = pick("The " + lower(best.t) + ", ", best.t + " wins: ", "Go with the " + lower(best.t) + ". It has ") + list(shown, "and") + ".";
		String need = lacking(best);
		if (need != null)
		{
			out += pick(" You'd need ", " Mind you, it takes ") + need + " first, so " + lower(other.t) + " for now.";
		}
		return out + priceNote(best, other);
	}

	private static boolean sameSlot(String a, String b)
	{
		return a.equals(b) || (a.equals("weapon") || a.equals("2h")) && (b.equals("weapon") || b.equals("2h"));
	}

	/** One number for how good a piece of gear is: damage per tick for weapons, total defence and bonuses for the rest. */
	private static double power(SageKnowledge.Entry e)
	{
		List<Integer> b = e.eq.b;
		if (e.eq.sl.equals("weapon") || e.eq.sl.equals("2h"))
		{
			int melee = Math.max(b.get(0), Math.max(b.get(1), b.get(2))) + b.get(10);
			int ranged = b.get(4) + b.get(11);
			return Math.max(melee, Math.max(ranged, b.get(3) + b.get(12))) * 1.0 / (e.eq.sp > 0 ? e.eq.sp : 5);
		}
		return b.get(5) + b.get(6) + b.get(7) + 0.3 * b.get(8) + b.get(9) + 8.0 * b.get(10) + 3.0 * (b.get(0) + b.get(1)) + 2.0 * b.get(13);
	}

	/** "40 Defence", if the player doesn't have the levels for it; null if they do. */
	private String lacking(SageKnowledge.Entry e)
	{
		List<String> missing = new ArrayList<>();
		if (e.eq != null && e.eq.rq != null)
		{
			for (Map.Entry<String, Integer> r : e.eq.rq.entrySet())
			{
				if (level(r.getKey()) < r.getValue())
				{
					missing.add(r.getValue() + " " + r.getKey());
				}
			}
		}
		return missing.isEmpty() ? null : list(missing, "and");
	}

	// ================================================================ Buying and making

	private String afford(String text)
	{
		Matcher m = AFFORD.matcher(text);
		if (!m.find())
		{
			return null;
		}
		SageKnowledge.Entry e = thing(group(m), SageExpert::item);
		long cost = e == null ? -1 : price(e.t);
		if (cost <= 0)
		{
			return null;
		}
		topic = e;
		long coins = owned("Coins");
		boolean bankKnown = me.items("bank") != null;
		String it = lower(e.t);
		if (coins >= cost)
		{
			return pick("You can! " + e.t + " costs " + gp(cost) + " and you have " + gp(coins) + ".", "Easily enough: " + gp(coins) + " in hand, " + gp(cost) + " to pay.",
				"Aye, you've " + gp(coins) + ", and it's " + gp(cost) + ".");
		}
		return pick("Not yet. ", "You're short. ", "Afraid not. ") + e.t + " is " + gp(cost) + ", and you have " + gp(coins) + pick(", so " + gp(cost - coins) + " to go.", ". That leaves " + gp(cost - coins) + " to find.")
			+ (bankKnown ? "" : " (Open your bank once so I can count what's in there.)");
	}

	private String buy(String text)
	{
		Matcher m = BUY.matcher(text);
		if (!m.find())
		{
			return null;
		}
		String what = group(m);
		what = what.matches("runes?|(magic|elemental) runes?") ? "fire rune" : what.matches("(?:pick ?)?axes?") ? "bronze " + what.replaceAll("s$", "").replace(" ", "") : what.matches("arrows") ? "iron arrow"
			: what.matches("(?:sword|scimitar|dagger|mace|shield|helmet|helm)s?") ? "iron " + what.replaceAll("s$", "").replaceAll("^shield$", "kiteshield").replaceAll("^helm(?:et)?$", "full helm") : what;
		SageKnowledge.Entry e = thing(what, SageExpert::item);
		if (e == null)
		{
			return null;
		}
		topic = e;
		List<SageKnowledge.Entry> shops = new ArrayList<>();
		int hidden = 0;
		if (e.sb != null)
		{
			for (String title : e.sb)
			{
				SageKnowledge.Entry shop = wiki.byTitle(title);
				if (shop != null && allowed(shop))
				{
					shops.add(shop);
				}
				else if (shop != null)
				{
					hidden++;
				}
			}
		}
		int[] here = me == null ? null : me.location();
		shops.sort(Comparator.comparingInt(s -> SageChat.distanceTo(here, s.p)));
		long cost = price(e.t);
		String ge = cost > 0 ? pick(" On the Grand Exchange it goes for about " + gp(cost) + ".", " Or pay around " + gp(cost) + " at the Grand Exchange.", " The Exchange price is " + gp(cost) + ".") : "";
		if (shops.isEmpty())
		{
			if (hidden > 0)
			{
				return pick("Only members' shops stock " + lower(e.t) + ".", "On a free world, no shop sells " + lower(e.t) + ".") + ge;
			}
			return cost > 0 ? pick("No shop I know sells " + lower(e.t) + ", so it's the Grand Exchange: about " + gp(cost) + ".", "You'll want the Grand Exchange. " + e.t + " is about " + gp(cost) + " there.",
				"Shops don't stock it. Try the Grand Exchange, around " + gp(cost) + ".") : null;
		}
		List<String> names = new ArrayList<>();
		for (SageKnowledge.Entry s : shops.subList(0, Math.min(3, shops.size())))
		{
			String at = s.field("location");
			names.add(s.t.replaceAll("\\.$", "") + (at == null || s.t.contains(at) ? "" : " (" + at.replaceAll("^(of|in|at) ", "") + ")"));
			if (s.p != null && !s.p.isEmpty())
			{
				places.put(s, s.t);
			}
		}
		return pick("Try " + list(names, "or") + ".", list(names, "and") + (names.size() > 1 ? " stock it." : " stocks it."), "You can buy " + lower(e.t) + " at " + list(names, "or") + ".",
			"Shopping, are we? " + list(names, "or") + ".") + ge;
	}

	private String make(String text)
	{
		Matcher m = MAKE.matcher(text);
		if (!m.find())
		{
			return null;
		}
		String what = group(m);
		SageKnowledge.Entry e = text.contains("smelt") ? wiki.named(what + " bar", x -> x.r != null) : null;
		e = e != null ? e : wiki.named(what, x -> x.r != null);
		if (e == null)
		{
			for (String prefix : new String[]{"plain ", "cooked ", "raw "})
			{
				e = e != null ? e : wiki.named(prefix + what, x -> x.r != null);
			}
			e = e != null ? e : thing(what, SageExpert::item);
		}
		if (e == null || e.r == null || e.r.isEmpty())
		{
			return null;
		}
		topic = e;
		SageKnowledge.Recipe r = e.r.get(0);
		List<String> mats = new ArrayList<>();
		long cost = 0;
		for (List<Object> mat : r.m)
		{
			int n = ((Number) mat.get(1)).intValue();
			String name = mat.get(0).toString();
			mats.add((n > 1 ? n + " x " : "") + lower(name));
			long each = price(name);
			cost = each < 0 || cost < 0 ? -1 : cost + each * n;
		}
		String where = r.at == null ? "" : pick(" at ", " using ") + article(lower(r.at));
		StringBuilder out = new StringBuilder(pick("For " + article(lower(e.t)) + " you need " + list(mats, "and") + where + ".",
			"Combine " + list(mats, "and") + where + ".", "Gather " + list(mats, "and") + ", then make it" + (where.isEmpty() ? "" : where) + "."));
		if (r.tl != null)
		{
			out.append(pick(" Bring ", " Tools: ", " You'll also want ")).append(lower(r.tl)).append('.');
		}
		if (r.s != null && !r.s.isEmpty())
		{
			List<String> have = new ArrayList<>();
			List<String> need = new ArrayList<>();
			r.s.forEach((skill, lvl) -> (level(skill) >= lvl ? have : need).add(lvl + " " + skill));
			out.append(need.isEmpty() ? pick(" It takes " + list(have, "and") + ", which you have.", " You've got the " + list(have, "and") + " for it.")
				: pick(" You're not there yet, though: it takes " + list(need, "and") + ".", " It needs " + list(need, "and") + ", so train a little first."));
		}
		if (r.mem && !members())
		{
			out.append(pick(" That's a members recipe, mind.", " Members only, I'm afraid."));
		}
		long sells = price(e.t);
		if (cost > 0 && sells > 0)
		{
			long profit = Math.round(sells * 0.98) * Math.max(1, r.n) - cost;
			out.append(profit > 0 ? pick(" Bought materials cost about " + gp(cost) + ", so you'd gain " + gp(profit) + " each.", " There's roughly " + gp(profit) + " profit in each.")
				: pick(" Buying the materials costs more than it sells for, so make it for the xp.", " You'd lose about " + gp(-profit) + " each if you bought the materials."));
		}
		return out.toString();
	}

	private String canMake(String text)
	{
		Matcher m = CAN_MAKE.matcher(text);
		if (!m.find())
		{
			return null;
		}
		String skill = VERB_SKILL.get(group(m));
		Matcher named = p("\\b(\\d{1,2})? ?(cooking|smithing|crafting|fletching|herblore|fishing|mining|woodcutting)\\b(?: (\\d{1,2}))?").matcher(text);
		Integer at = null;
		if (named.find())
		{
			skill = named.group(2).substring(0, 1).toUpperCase(Locale.ROOT) + named.group(2).substring(1);
			String n = named.group(1) != null ? named.group(1) : named.group(3);
			at = n == null ? null : Integer.valueOf(n);
		}
		Matcher bare = p("\\b(?:at|level|lvl) (?:level )?(\\d{1,2})\\b").matcher(text);
		at = at == null && bare.find() ? Integer.valueOf(bare.group(1)) : at;
		if (skill == null)
		{
			return null;
		}
		int lvl = at != null ? at : level(skill);
		Map<String, Integer> options = new HashMap<>();
		if (skill.matches("Mining|Fishing|Woodcutting"))
		{
			for (Object[] r : RESOURCES)
			{
				if (r[1].equals(skill) && (int) r[2] <= lvl && (members() || !(boolean) r[4]))
				{
					options.put(r[0].equals("anchov") ? "anchovies" : (String) r[0], (int) r[2]);
				}
			}
		}
		else
		{
			for (SageKnowledge.Entry e : wiki.entries())
			{
				if (e.r == null || !allowed(e))
				{
					continue;
				}
				for (SageKnowledge.Recipe r : e.r)
				{
					Integer need = r.s == null ? null : r.s.get(skill);
					if (need != null && r.s.size() == 1 && need <= lvl && (members() || !r.mem) && price(e.t) > 0)
					{
						options.put(lower(e.t), need);
					}
				}
			}
		}
		if (options.isEmpty())
		{
			return null;
		}
		List<String> best = options.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(9)
			.map(x -> x.getKey() + " (" + x.getValue() + ")").collect(Collectors.toList());
		List<String> top = new ArrayList<>(best.subList(0, Math.min(2, best.size())));
		List<String> rest = new ArrayList<>(best.subList(top.size(), best.size()));
		Collections.shuffle(rest);
		top.addAll(rest.subList(0, Math.min(3, rest.size())));
		return pick("With " + lvl + " " + skill + ", the best you can manage: ", "At " + lvl + " " + skill + " you can do ", lvl + " " + skill + " gets you ",
			"Plenty! At " + lvl + " " + skill + ": ") + list(top, "and") + "." + (options.size() > top.size() ? pick(" And " + (options.size() - top.size()) + " easier things.", "") : "");
	}

	// ================================================================ Gear and food

	/** "rune armour" -> "rune platebody", so there's one item to look at. */
	private SageKnowledge.Entry gearNamed(String phrase)
	{
		SageKnowledge.Entry e = thing(phrase.replaceAll("\\b(armou?r|set|gear)$", "platebody"), x -> x.eq != null);
		return e != null ? e : thing(phrase, x -> x.eq != null);
	}

	private String equip(String text)
	{
		Matcher m = EQUIP.matcher(text);
		if (!m.find())
		{
			return null;
		}
		String phrase = group(m);
		SageKnowledge.Entry e = gearNamed(phrase);
		if (e == null)
		{
			return null;
		}
		topic = e;
		String quest = null;
		if (e.s != null || e.x != null)
		{
			Matcher q = p("(?:completion of|completed|after completing|having completed)(?: the)?(?: quest)? ([A-Z][^.,;]+?)(?: quest| to | in order|[.,;]|$)").matcher(e.x != null ? e.x : e.s);
			if (q.find() && wiki.byTitle(q.group(1).trim()) != null && "quest".equals(wiki.byTitle(q.group(1).trim()).k))
			{
				quest = q.group(1).trim();
			}
		}
		List<String> needs = new ArrayList<>();
		if (e.eq.rq != null)
		{
			e.eq.rq.forEach((s, l) -> needs.add(l + " " + s));
		}
		if (quest != null)
		{
			needs.add(quest);
		}
		String lack = lacking(e);
		boolean questLeft = quest != null && me != null && Boolean.FALSE.equals(me.questDone(quest));
		String it = e.t.equalsIgnoreCase(phrase) ? lower(e.t) : phrase.matches(".*(armou?r|set|gear)$") ? "the body (" + lower(e.t) + ")" : lower(e.t);
		String req = needs.isEmpty() ? "" : pick("It takes " + list(needs, "and") + ".", "Requirements: " + list(needs, "and") + ".", "You need " + list(needs, "and") + " for " + it + ".");
		String members = !allowed(e) ? pick(" It's members-only, though.", " But not on a free world: it's for members.") : "";
		if (lack == null && !questLeft)
		{
			return pick("You can! ", "Yes, you're ready for it. ", "Go ahead. ", "Aye, it'll suit you. ") + (req.isEmpty() ? (power(e) > (e.eq.sp > 0 ? 8 : 60) ? pick("Though my scrolls don't say what level it takes, so check first.", "At least, my scrolls don't mention a level.") : pick("Anyone can wear it.", "It has no requirements.")) : req) + members;
		}
		String left = lack == null ? quest : questLeft ? lack + " and " + quest : lack;
		return pick("Not yet. ", "Soon! ", "Afraid not, for now. ") + req + pick(" You're still missing " + left + ".", " What's left for you: " + left + ".") + members;
	}

	/** The most he'll suggest spending on one piece: a million, or all your coins if you have more. */
	private long budget()
	{
		return Math.max(1_000_000, owned("Coins"));
	}

	private static final Pattern ODD_GEAR = p("\\(|(?i)^(?:dragonstone|ancient|armadyl|bandos|guthix|saradomin|zamorak) (?:full helm|platebody|platelegs|plateskirt|kiteshield)|gilded|\\btrimmed\\b|ornament|\\bbroken\\b");

	private SageKnowledge.Entry upgrade(String slot, boolean ownedOnly)
	{
		SageKnowledge.Entry best = null;
		for (SageKnowledge.Entry e : wiki.entries())
		{
			if (e.eq == null || !(slot.equals("weapon") ? e.eq.sl.equals("weapon") || e.eq.sl.equals("2h") : e.eq.sl.equals(slot)) || !allowed(e) || lacking(e) != null)
			{
				continue;
			}
			if (slot.equals("weapon") && (e.eq.cs != null && e.eq.cs.matches(".*(bow|thrown|chinchompa|staff|salamander|gun).*") || e.eq.b.get(4) > e.eq.b.get(1) + e.eq.b.get(0) + e.eq.b.get(2)))
			{
				continue; // melee, unless they ask for a bow or staff
			}
			int have = owned(e.t);
			if (have == 0 && ODD_GEAR.matcher(e.t).find())
			{
				continue; // minigame copies and gold-plated versions
			}
			if (have == 0 && price(e.t) > budget())
			{
				continue;
			}
			// Untradeable things need work to get, and a strong item with no listed level is one the scrolls are unsure of
			if (have == 0 && (ownedOnly || price(e.t) <= 0) || have == 0 && e.eq.rq == null && power(e) > (slot.equals("weapon") ? 8 : 60))
			{
				continue;
			}
			if (best == null || power(e) > power(best) || power(e) == power(best) && price(e.t) < price(best.t))
			{
				best = e;
			}
		}
		return best;
	}

	private SageKnowledge.Entry bestRanged(String style)
	{
		SageKnowledge.Entry best = null;
		int stat = style.equals("bow") ? 4 : 3;
		for (SageKnowledge.Entry e : wiki.entries())
		{
			if (e.eq != null && e.eq.cs != null && !ODD_GEAR.matcher(e.t).find() && e.eq.cs.contains(style) && allowed(e) && lacking(e) == null && (price(e.t) > 0 && price(e.t) <= budget() || owned(e.t) > 0)
				&& (best == null || e.eq.b.get(stat) > best.eq.b.get(stat)))
			{
				best = e;
			}
		}
		return best;
	}

	private static final Pattern STYLE_SETUP = p("(?=.*\\b(melee|ranged|magic|mage|range|ranging|archer|wizard)\\b)(?=.*\\b(gear|setup|wear|armou?r|loadout|equipment|kit|outfit|bring)\\b).*");

	/** "melee setup", "gear for magic": a weapon and armour for one fighting style. */
	String kit(String text, SageKnowledge knowledge, SageChat.Toolbox toolbox)
	{
		wiki = knowledge;
		me = toolbox;
		places.clear();
		topic = null;
		return setup(text);
	}

	private String setup(String text)
	{
		Matcher m = STYLE_SETUP.matcher(text);
		if (me == null || !m.matches() || text.matches(".*\\b(vs|versus|against|train|training|xp)\\b.*"))
		{
			return null;
		}
		String style = m.group(1).startsWith("mel") ? "melee" : m.group(1).matches("magic|mage|wizard") ? "magic" : "ranged";
		List<String> picks = new ArrayList<>();
		SageKnowledge.Entry weapon = style.equals("melee") ? upgrade("weapon", false) : bestRanged(style.equals("magic") ? "staff" : "bow");
		if (weapon != null)
		{
			picks.add(lower(weapon.t));
			topic = weapon;
		}
		for (String slot : new String[]{"head", "body", "legs", "hands", "neck"})
		{
			SageKnowledge.Entry e = null;
			if (style.equals("melee"))
			{
				e = upgrade(slot, false);
			}
			else
			{
				int stat = style.equals("magic") ? 3 : 4;
				for (SageKnowledge.Entry x : wiki.entries())
				{
					if (x.eq != null && x.eq.sl.equals(slot) && allowed(x) && lacking(x) == null && !ODD_GEAR.matcher(x.t).find() && x.eq.b.get(stat) > 0 && (price(x.t) > 0 && price(x.t) <= budget() || owned(x.t) > 0)
						&& (e == null || x.eq.b.get(stat) > e.eq.b.get(stat) || x.eq.b.get(stat).equals(e.eq.b.get(stat)) && price(x.t) < price(e.t)))
					{
						e = x;
					}
				}
			}
			if (e != null)
			{
				picks.add(lower(e.t));
			}
		}
		if (picks.isEmpty())
		{
			return null;
		}
		String shown = style.equals("melee") ? "melee" : style.equals("magic") ? "Magic" : "Ranged";
		return pick("For " + shown + ", I'd wear ", "Your " + shown + " kit: ", "At your levels, for " + shown + ": ") + list(picks, "and") + "." + (members() ? "" : pick(" All free-to-play.", " That's for free worlds.", ""));
	}

	private String bestGear(String text)
	{
		String kit = setup(text);
		if (kit != null)
		{
			return kit;
		}
		Matcher m = BEST_GEAR.matcher(text.replaceAll("^(.*(?:helm|helmet|body|legs|shield|amulet|necklace|boots|gloves|ring|cape|weapon|armou?r|gear)\\b.*?) wear( now)?$", "$1 use"));
		if (!m.find() || !GEAR_WORDS.matcher(text).find() || me == null)
		{
			return null;
		}
		String word = m.group(1);
		// "how good is the rune scimitar" names an item: leave that to the look-up
		SageKnowledge.Entry mentioned = wiki.find(text).entry;
		if (mentioned != null && mentioned.eq != null && (" " + text + " ").contains(" " + SageKnowledge.normalize(mentioned.t) + " "))
		{
			return null;
		}
		Map<String, String> slots = new LinkedHashMap<>();
		if (word.matches("weapons?|sword|scimitar"))
		{
			slots.put("weapon", "weapon");
		}
		else if (word.matches("bow|staff"))
		{
			SageKnowledge.Entry e = bestRanged(word);
			if (e == null)
			{
				return null;
			}
			topic = e;
			return pick("For you, the " + lower(e.t) + ".", e.t + ". That's the best " + word + " your levels allow.", "I'd carry the " + lower(e.t) + ".") + stock(e);
		}
		else if (word.matches("helm|helmet"))
		{
			slots.put("head", "helm");
		}
		else if (word.matches("platebody|body"))
		{
			slots.put("body", "body");
		}
		else if (word.matches("legs|platelegs"))
		{
			slots.put("legs", "legs");
		}
		else if (word.matches("amulet|necklace"))
		{
			slots.put("neck", "amulet");
		}
		else if (word.matches("boots"))
		{
			slots.put("feet", "boots");
		}
		else if (word.matches("gloves"))
		{
			slots.put("hands", "gloves");
		}
		else if (word.matches("shield|ring|cape"))
		{
			slots.put(word, word);
		}
		else
		{
			if (word.matches("gear|setup"))
			{
				slots.put("weapon", "weapon");
			}
			slots.put("head", "helm");
			slots.put("body", "body");
			slots.put("legs", "legs");
			slots.put("shield", "shield");
		}
		List<String> picks = new ArrayList<>();
		SageKnowledge.Entry last = null;
		for (String slot : slots.keySet())
		{
			SageKnowledge.Entry e = upgrade(slot, false);
			if (e != null)
			{
				last = e;
				picks.add(lower(e.t) + (slots.size() > 1 && owned(e.t) > 0 ? " (you own one)" : ""));
			}
		}
		if (last == null)
		{
			String slot = slots.values().iterator().next();
			return pick("I can't find " + article(slot) + " you could both buy and wear right now.", "No " + slot + " in my scrolls suits your levels and this world yet.", "Leave the " + slot + " slot empty for now; nothing fits your levels here.");
		}
		topic = last;
		String world = members() ? "" : pick(" That's for free worlds.", " (Free-to-play picks.)", "");
		if (picks.size() == 1 && slots.size() == 1)
		{
			return pick("Your best bet is the " + picks.get(0) + ".", "At your levels? " + last.t + ", no contest.", "I'd go with the " + picks.get(0) + ".", last.t + ". Nothing you can use beats it.")
				+ stock(last) + world;
		}
		return pick("Here's what I'd wear: ", "Kit yourself out with ", "The best your levels allow: ", "For your levels: ") + list(picks, "and") + "." + world;
	}

	private String stock(SageKnowledge.Entry e)
	{
		if (owned(e.t) > 0)
		{
			return pick(" And you already own one!", " Good news: you've got one.", " You have one already, so put it on.");
		}
		long cost = price(e.t);
		return cost > 0 ? pick(" It'll cost you about " + gp(cost) + ".", " Going rate: " + gp(cost) + ".", " Set aside " + gp(cost) + " for it.") : "";
	}

	private static final Pattern HEALS = p("(?:heals?|healing|restor\\w+)(?: up to| a total of| exactly)? (\\d{1,2}) (?:Hitpoints|hitpoints|health|HP)");

	static Integer heals(SageKnowledge.Entry e)
	{
		if (e.s == null)
		{
			return null;
		}
		Matcher m = HEALS.matcher(e.s);
		return m.find() ? Integer.valueOf(m.group(1)) : null;
	}

	private String food(String text)
	{
		if (!FOOD.matcher(text).find() || me == null)
		{
			return null;
		}
		List<SageKnowledge.Entry> foods = new ArrayList<>();
		for (SageKnowledge.Entry e : wiki.entries())
		{
			Integer h = item(e) && allowed(e) ? heals(e) : null;
			if (h != null && h >= 5 && (price(e.t) > 0 || owned(e.t) > 0))
			{
				foods.add(e);
			}
		}
		if (foods.isEmpty())
		{
			return null;
		}
		foods.sort((a, b) -> heals(b) - heals(a));
		SageKnowledge.Entry most = foods.get(0);
		topic = most;
		SageKnowledge.Entry mine = foods.stream().filter(e -> owned(e.t) > 0).max(Comparator.comparingInt((SageKnowledge.Entry e) -> heals(e) * Math.min(28, owned(e.t)))).orElse(null);
		SageKnowledge.Entry cheap = foods.stream().filter(e -> price(e.t) > 0 && heals(e) >= 7).min(Comparator.comparingDouble(e -> price(e.t) * 1.0 / heals(e))).orElse(null);
		StringBuilder out = new StringBuilder(pick(most.t + " heals the most: " + heals(most) + " a bite.", "Top of the menu: " + lower(most.t) + ", healing " + heals(most) + ".",
			"For big heals, " + lower(most.t) + " (" + heals(most) + " hitpoints)."));
		if (cheap != null && cheap != most)
		{
			out.append(pick(" On a budget, " + lower(cheap.t) + " heals " + heals(cheap) + " for " + gp(price(cheap.t)) + ".", " Best value: " + lower(cheap.t) + ", " + heals(cheap) + " for " + gp(price(cheap.t)) + "."));
		}
		if (mine != null && mine != most)
		{
			out.append(pick(" You've already got " + owned(mine.t) + " " + lower(mine.t) + ", so use those first.", " And there's " + owned(mine.t) + " " + lower(mine.t) + " in your things already."));
		}
		return out.toString();
	}

	// ================================================================ Resources

	private static Object[] resource(String phrase)
	{
		String s = " " + phrase + " ";
		for (Object[] r : RESOURCES)
		{
			if (s.contains(" " + r[0]))
			{
				return r;
			}
		}
		return null;
	}

	private String gather(String text)
	{
		Matcher m = GATHER.matcher(text);
		if (!m.find())
		{
			return null;
		}
		String verb = m.group(1) != null ? m.group(1) : m.group(3) != null ? "mine" : m.group(5);
		String what = m.group(1) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(6);
		Object[] r = resource(what);
		if (r == null || verb.matches("find|get|gather") && !what.matches(".*\\b(rocks?|trees?|ores?|logs?|raw|coal|clay)\\b.*"))
		{
			return null;
		}
		SageKnowledge.Entry spot = wiki.byTitle((String) r[3]);
		if (spot == null)
		{
			return null;
		}
		topic = spot;
		String skill = (String) r[1];
		int need = (int) r[2];
		String level = level(skill) >= need ? "" : pick(" You'll need " + need + " " + skill + " first; you're at " + level(skill) + ".", " Not until " + need + " " + skill + ", mind.");
		if ((boolean) r[4] && !members())
		{
			return pick("Only on members worlds, I'm afraid.", "That one's for members.") + level;
		}
		int[] here = me == null ? null : me.location();
		List<SageKnowledge.Area> areas = new ArrayList<>(chat.openAreas(wiki, spot, false));
		areas.sort(Comparator.comparingInt(a -> SageChat.distanceTo(here, a.p)));
		if (areas.isEmpty())
		{
			if (spot.p == null || spot.p.isEmpty())
			{
				return spot.t.equals("Tree") ? pick("Ordinary trees grow nearly everywhere: just outside most towns, and all around Lumbridge and Draynor.", "Any tree outside the city walls will do. Lumbridge and Draynor Village are full of them.") : null;
			}
			SageKnowledge.Entry close = closestPoint(spot, here);
			places.put(close, spot.t);
			String near = wiki.nearestPlace(close.p.get(0));
			return pick("I know a good spot", "There's a spot I can show you") + (near == null ? "" : " near " + near) + "." + level;
		}
		Set<String> names = new LinkedHashSet<>();
		for (SageKnowledge.Area a : areas)
		{
			names.add(a.n);
		}
		List<String> top = new ArrayList<>(names).subList(0, Math.min(3, names.size()));
		SageKnowledge.Entry nearest = new SageKnowledge.Entry();
		nearest.t = spot.t;
		nearest.k = "place";
		nearest.p = areas.get(0).p;
		if (nearest.p != null)
		{
			places.put(nearest, top.get(0));
		}
		return pick("The closest " + lower(spot.t) + " to you: " + at(top.get(0)) + ".", "Try " + at(top.get(0)) + ", it's nearest.", "There are some " + at(top.get(0)) + ".", "Your nearest are " + at(top.get(0)) + ".")
			+ (top.size() > 1 ? pick(" Also ", " Or ", " Otherwise, ") + list(top.subList(1, top.size()).stream().map(SageExpert::at).collect(Collectors.toList()), "or") + "." : "") + level;
	}

	private String monstersIn(String text)
	{
		Matcher m = MONSTERS_IN.matcher(text);
		if (!m.find())
		{
			return null;
		}
		String where = tidy(m.group(1));
		SageKnowledge.Entry place = thing(where, e -> "place".equals(e.k));
		String name = place != null ? place.t : where;
		String key = SageKnowledge.normalize(name);
		if (key.length() < 4)
		{
			return null;
		}
		Map<String, Integer> found = new LinkedHashMap<>();
		for (SageKnowledge.Entry e : wiki.entries())
		{
			if (!monster(e) || e.qo || e.sp == null || !allowed(e))
			{
				continue;
			}
			for (SageKnowledge.Area a : e.sp)
			{
				if ((members() || !a.m) && SageKnowledge.normalize(a.n).contains(key))
				{
					Integer level = SageChat.firstNumber(e.field("combat"));
					found.put(e.t, level == null ? 0 : level);
				}
			}
		}
		if (found.isEmpty())
		{
			return null;
		}
		topic = place;
		List<String> names = found.entrySet().stream().map(e -> e.getKey() + " (" + e.getValue() + ")").collect(Collectors.toList());
		Collections.shuffle(names);
		List<String> some = names.subList(0, Math.min(7, names.size()));
		return pick("In " + name + " you'll meet ", name + " is home to ", "Roaming " + name + ": ", "Watch out in " + name + " for ") + list(some, "and") + "."
			+ (names.size() > some.size() ? pick(" Plus " + (names.size() - some.size()) + " more.", " And others.") : "");
	}

	// ================================================================ Fighting

	private static final Pattern HOURLY = p("\\b(?:how much|gp|gold|money|profit|make)\\b.*\\b(?:hour|hr|hourly|per hour)\\b");

	private String howMany(String text)
	{
		if (HOURLY.matcher(text).find() && me != null)
		{
			Set<String> words = new LinkedHashSet<>(SageKnowledge.tokens(SageKnowledge.normalize(text.replaceAll("\\b(how|much|gp|gold|money|profit|make|makes|can|do|does|i|you|an|a|per|hour|hr|hourly|in|from|killing|is|the|from|with)\\b", " "))));
			for (SageKnowledge.MoneyGuide g : words.isEmpty() ? Collections.<SageKnowledge.MoneyGuide>emptyList() : wiki.moneyGuides())
			{
				if (SageKnowledge.tokens(SageKnowledge.normalize(g.t)).containsAll(words) && (members() || !g.m))
				{
					double made = SageGuides.perHour(me, g.out, false);
					double spent = SageGuides.perHour(me, g.in, true);
					if (made > 0 && spent >= 0)
					{
						return pick(g.t + " comes to about ", "The wiki's guide puts " + lower(g.t) + " at roughly ", "Expect around ") + SageGuides.shortGp(Math.round(made - spent)) + " an hour at today's prices"
							+ pick(", if you keep at it.", ".", ", give or take.");
					}
				}
			}
		}
		Matcher m = HOW_MANY.matcher(text);
		if (m.find() && me != null)
		{
			SageKnowledge.Entry e = thing(tidy(m.group(1)), SageExpert::monster);
			Integer hp = e == null ? null : SageChat.firstNumber(e.field("hitpoints"));
			if (hp != null && hp > 0)
			{
				Matcher skillWord = p("\\b(attack|strength|defence|ranged|magic|hitpoints)\\b").matcher(m.group(2));
				String skill = skillWord.find() ? skillWord.group(1).substring(0, 1).toUpperCase(Locale.ROOT) + skillWord.group(1).substring(1) : "Strength";
				Matcher target = p("\\b(\\d{1,2})\\b").matcher(m.group(2));
				int now = level(skill);
				int goal = target.find() ? Integer.parseInt(target.group(1)) : now + 1;
				long xp = me.xpNeeded(skill, goal);
				if (xp > 0)
				{
					topic = e;
					long kills = (long) Math.ceil(xp / (hp * (skill.equals("Hitpoints") ? 4 / 3.0 : 4.0)));
					return pick("About " + String.format("%,d", kills) + " of them to reach " + goal + " " + skill + ".", String.format("%,d", kills) + " or so, for " + goal + " " + skill + ".",
						"For " + goal + " " + skill + "? Roughly " + String.format("%,d", kills) + " kills.")
						+ pick(" Each gives around " + Math.round(hp * 4.0) + " xp.", " You need " + String.format("%,d", xp) + " more xp.");
				}
			}
		}
		Matcher level = LEVEL_GOAL.matcher(text);
		Matcher skill = p("\\b(attack|strength|defence|defense|ranged|magic|prayer|hitpoints|cooking|fishing|mining|smithing|crafting|woodcutting|firemaking|runecraft|runecrafting|agility|thieving|slayer|farming|herblore|fletching|hunter|construction|sailing)\\b").matcher(text);
		if (me != null && level.find() && skill.find())
		{
			String s = SageGuides.normaliseSkill(skill.group(1));
			return s == null ? null : me.xpToLevel(s, Integer.parseInt(level.group(1)));
		}
		return null;
	}

	private String howToKill(String text)
	{
		Matcher m = HOW_TO_KILL.matcher(text);
		if (!m.find())
		{
			return null;
		}
		SageKnowledge.Entry e = thing(tidy(m.group(1)), SageExpert::monster);
		if (e == null || e.field("combat") == null)
		{
			return null;
		}
		topic = e;
		List<String> tips = new ArrayList<>();
		String weak = weakness(e);
		if (weak != null)
		{
			tips.add(weak);
		}
		String style = e.field("attack style");
		String max = e.field("max hit");
		if (style != null)
		{
			tips.add(pick("It attacks with ", "Expect ", "It uses ") + style.toLowerCase(Locale.ROOT) + (max == null ? "" : pick(", hitting up to ", ", for as much as ") + max) + ".");
		}
		String bring = chat.whatToBring(e);
		if (bring != null)
		{
			tips.add(bring);
		}
		Integer hp = SageChat.firstNumber(e.field("hitpoints"));
		Integer combat = SageChat.firstNumber(e.field("combat"));
		if (me != null && combat != null)
		{
			int gap = combat - me.combatLevel();
			tips.add(gap > 40 ? pick("It's " + gap + " levels above you, so bring your best gear and plenty of food.", "That's a stretch at your level: pack food, and an escape.")
				: gap > 0 ? pick("It's a bit above your level, so take food.", "A fair challenge for you. Food won't go amiss.") : pick("At your level it shouldn't trouble you.", "You outrank it comfortably."));
		}
		Collections.shuffle(tips.size() > 2 ? tips.subList(0, tips.size() - 1) : tips);
		if (e.p != null && !e.p.isEmpty())
		{
			places.put(e, e.t);
		}
		return pick(e.t + ", level " + combat + (hp == null ? "" : " with " + hp + " hitpoints") + ". ", "So you fancy " + e.t + "? Level " + combat + (hp == null ? "" : ", " + hp + " hitpoints") + ". ",
			e.t + "! " + (hp == null ? "" : hp + " hitpoints to chew through. ")) + String.join(" ", tips);
	}

	/** "Weak to crush" from its lowest defence bonus, plus any elemental weakness. Null if the scrolls don't list its defences. */
	static String weakness(SageKnowledge.Entry e)
	{
		String[][] styles = {{"dstab", "stab"}, {"dslash", "slash"}, {"dcrush", "crush"}, {"dmagic", "magic"}, {"dstandard", "arrows"}, {"dlight", "thrown weapons"}, {"dheavy", "bolts"}};
		Integer lowest = null;
		Integer highest = null;
		List<String> weak = new ArrayList<>();
		for (String[] s : styles)
		{
			String v = e.field(s[0]);
			if (v == null || !v.replaceAll("[+\\u2212-]", "").matches("\\d+"))
			{
				continue;
			}
			int n = Integer.parseInt(v.replace("+", "").replace('\u2212', '-'));
			if (lowest == null || n < lowest)
			{
				lowest = n;
				weak.clear();
			}
			if (n == lowest)
			{
				weak.add(s[1]);
			}
			highest = highest == null ? n : Math.max(highest, n);
		}
		String element = e.field("elementalweaknesstype");
		String percent = e.field("elementalweaknesspercent");
		String magic = element == null || element.equalsIgnoreCase("none") ? "" : pick(" " + element + " spells do extra damage", " It's also weak to " + element.toLowerCase(Locale.ROOT) + " spells")
			+ (percent == null ? "" : " (" + percent.replace("%", "") + "%)") + ".";
		if (weak.isEmpty())
		{
			return magic.isEmpty() ? null : magic.trim();
		}
		if (lowest.equals(highest) || weak.size() > 3)
		{
			return pick("Its defences are much the same against everything.", "No attack style stands out; use your best.") + magic;
		}
		return pick("Its weak spot is " + list(weak, "and") + ".", "Hit it with " + list(weak, "or") + "; that's where its defence is lowest.", "It defends worst against " + list(weak, "and") + ".") + magic;
	}

	// ================================================================ Quests and how things work

	private static final Pattern REWARD_XP = p("([\\d,]{3,}) (?:[A-Z][a-z]+ )?([A-Z][a-z]+)? ?(?:experience|XP|xp)");

	private String quests(String text)
	{
		if (REWARDS.matcher(text).find())
		{
			SageKnowledge.Entry q = thing(text.replaceAll("\\b(rewards?|what|do|does|i|you|get|from|for|out|of|unlock|unlocks|give|gives|will|worth|doing|why|should|point|the|quest|is|are|completing|finishing|beating|me)\\b", " ").replaceAll("\\s+", " ").trim(),
				e -> "quest".equals(e.k));
			if (q != null && q.rw != null && !q.rw.isEmpty())
			{
				topic = q;
				return pick("For finishing " + q.t + " you get ", q.t + " pays out ", "Your prize: ", "The rewards? ") + list(q.rw.stream().limit(6).map(SageExpert::lower).collect(Collectors.toList()), "and") + "."
					+ (me != null && Boolean.TRUE.equals(me.questDone(q.t)) ? pick(" But you've done it already!", " You've earned those already, well done.") : "");
			}
		}
		if (!QUEST_PICK.matcher(text).find() || me == null)
		{
			return null;
		}
		List<SageKnowledge.Entry> ready = questsToDo();
		if (ready.isEmpty())
		{
			return null;
		}
		if (text.matches(".*\\b(xp|experience|most)\\b.*"))
		{
			Map<SageKnowledge.Entry, Long> xp = new HashMap<>();
			for (SageKnowledge.Entry q : ready)
			{
				long most = 0;
				for (String line : q.rw == null ? Collections.<String>emptyList() : q.rw)
				{
					Matcher x = REWARD_XP.matcher(line);
					most = x.find() ? Math.max(most, Long.parseLong(x.group(1).replace(",", ""))) : most;
				}
				xp.put(q, most);
			}
			ready.sort((a, b) -> Long.compare(xp.get(b), xp.get(a)));
			if (xp.get(ready.get(0)) == 0)
			{
				return null;
			}
			topic = ready.get(0);
			List<String> best = ready.stream().filter(q -> xp.get(q) > 0).limit(3).map(q -> q.t + " (" + String.format("%,d", xp.get(q)) + " xp)").collect(Collectors.toList());
			return pick("Of the ones you can do now: ", "Best xp within your reach: ", "Go for ") + list(best, "and") + ".";
		}
		List<SageKnowledge.Entry> easy = new ArrayList<>(ready.subList(0, Math.min(6, ready.size())));
		Collections.shuffle(easy);
		SageKnowledge.Entry q = easy.get(0);
		topic = q;
		if (q.p != null && !q.p.isEmpty())
		{
			places.put(q, q.t);
		}
		String gives = q.rw == null || q.rw.isEmpty() ? "" : pick(" You'd get ", " It pays ", " Reward: ") + list(q.rw.stream().limit(2).map(SageExpert::lower).collect(Collectors.toList()), "and") + ".";
		String length = q.field("length") == null ? "" : ", " + q.field("length").toLowerCase(Locale.ROOT);
		return pick("Try " + q.t + ": ", q.t + " would suit you: ", "I'd point you at " + q.t + ". It's ", "How about " + q.t + "? It's ") + q.field("difficulty").toLowerCase(Locale.ROOT) + " difficulty" + length + "." + gives
			+ (easy.size() > 1 ? pick(" Or there's ", " Failing that, ", " Another easy one is ") + easy.get(1).t + "." : "");
	}

	private String topics(String text)
	{
		for (Object[] t : TOPICS)
		{
			if (((Pattern) t[0]).matcher(text).find())
			{
				for (int i = 1; i < t.length; i++)
				{
					SageKnowledge.Entry e = wiki.byTitle((String) t[i]);
					if (e != null && e.s != null)
					{
						topic = e;
						return chat.tell(e);
					}
				}
			}
		}
		return null;
	}
}
