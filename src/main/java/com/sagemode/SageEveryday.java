package com.sagemode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Everyday questions, in two parts. {@link #sameAs} turns other ways of asking into a question the Sage already
 * answers ("im broke" -> "how do i make money"): to teach him a new wording, add a line to {@code SAME_AS}.
 * {@link #answer} covers what's left: what you own, bosses, prices for a stack, and what you've already done.
 */
final class SageEveryday
{
	private static final String SK = "(attack|strength|defence|defense|ranged|magic|prayer|hitpoints|cooking|fishing|mining|smithing|crafting|woodcutting|firemaking|"
		+ "runecraft|runecrafting|agility|thieving|slayer|farming|herblore|fletching|hunter|construction|sailing|combat|melee)";
	private static final String TRAIN = "how do i train $1";
	private static final String MONEY = "how do i make money";
	private static final String KILL = "what should i kill";
	private static final String GOAL = "give me a goal";

	/** {wording, the question it really is}. The whole message has to match. */
	private static final Object[][] SAME_AS = {
		// skills
		{p("(?:why )?(?:does |is |are )?(?:my )" + SK + " (?:levels? |stats? )?(?:really |kind of |is |are |so |too |very )*(?:sucks?|trash|bad|low|terrible|awful|garbage|weak|rubbish|horrible|pathetic)(?: .*)?"), TRAIN},
		{p("(?:im|i am) (?:really |so )?(?:bad|terrible|awful|trash) at " + SK), TRAIN},
		{p("how do i (?:get|bring|pump|push|bump) (?:my )?" + SK + " (?:level |stats? )?(?:up|higher)(?: .*)?"), TRAIN},
		{p("(?:where|what|how) should i (?:do to |go to |be doing to |use to |go and )?(?:train|level|raise|grind)(?: up)? (?:my )?" + SK), TRAIN},
		{p("(?:where|how) (?:do|can|should) i (?:go )?(?:to )?(?:train|level|grind)(?: up)?(?: at)?"), "how do i train combat"},
		{p("how do i (?:train|level|raise|improve|work on) (?:my |all my )?combat (?:stats?|skills?|levels|abilities)"), "how do i train combat"},
		// money
		{p("(?:im |i am |im so |i am so )?(?:so |really |very )*(?:poor|broke|dirt poor|bankrupt|skint|out of (?:money|gold)|low on (?:money|gold))(?: .*)?"), MONEY},
		{p("(?:how (?:do|long|can) .*)?(?:make|get|earn|reach|to|hit)(?: my| a| some| the)*(?: first| quick| easy)? (?:mil|mill|mils|million|millions|1m|10m|100k|bank|bag)(?: gold| coins)?(?: fast)?|how do i (?:get|make) my first .*"), MONEY},
		{p("(?:how do i )?(?:afford|earn|pay for|farm|get enough for|save for|save up for|grind)(?: enough for)? (?:a |my |my first |an? )?(?:old school )?(?:bond|bonds|membership)(?: .*)?"), MONEY},
		{p("(?:whats|what is|what|anything)(?: is| are| currently| the| most)* (?:profitable|lucrative|good profit|good money|worth doing for money)(?: .*)?"), MONEY},
		{p("(?:best |easy |quick |good |afk )*(?:passive|side|daily|afk) (?:money|income|gold|profit)(?: .*)?"), MONEY},
		{p("(?:the )?(?:best |easiest |fastest |good |any |quickest )*(?:free to play |members )?(?:best )?money ?(?:making|makers?|methods?)?(?: methods?| guide| ideas| tips)?(?: for)?(?: free to play| members| me| noobs| beginners)?"), MONEY},
		// what to fight
		{p("(?:suggest|recommend|pick|find|give|name|choose)(?: me| us)? (?:a |an |some |any |something |anything )*(?:good |easy )?(?:monsters?|creatures?|enemy|enemies|mobs?|fight)?(?: to (?:kill|fight|slay|farm))?(?: for me)?"), KILL},
		{p("(?:how do i |i wanna |i want to |lets |time to |let us )?(?:go )?(?:fight|kill|slay|attack|battle)(?: something| anything| stuff| things?| someone| some monsters?| monsters?| mobs?| a monster)?"), KILL},
		{p("(?:what|which|who)(?: monsters?| mobs?| things?| creatures?| enemies)? (?:should|can|could|do) i (?:be |go )?(?:fight|fighting|kill|killing|farm|farming|grind|grinding|slaying)(?: now| next| at my level| today)?"), KILL},
		{p("(?:good|best|easy|decent)(?: free to play)? (?:mobs?|monsters?|enemies|creatures)(?: .*)?"), KILL},
		{p("(?:good|best|fastest|easy) (?:free to play )?combat (?:xp|experience|training)(?: .*)?"), "how do i train combat"},
		// what to do
		{p("(?:help me out|help me decide|give me direction|im lost|i am lost|im stuck|i dont know what to do(?: .*)?|no idea what to do(?: .*)?|im confused|give me a task|give me something to do)"), GOAL},
		{p("(?:what|where|how) (?:should|do|can|does|would) (?:i|a beginner|a noob|a new player|beginners|new players|you)(?: do| start| begin| focus on| work towards| aim for| prioriti[sz]e| go)(?: first| now| today| in this game| playing| on)?(?: as a (?:beginner|noob|new player))?"), GOAL},
		{p("(?:im|i am) (?:new|a beginner|a noob|just starting|a new player)(?: .*)?|(?:just started|beginner|beginners|noob|new player) ?(?:playing|guide|tips|help|advice)?|(?:guide|tips|advice) for (?:beginners?|noobs?|new players?)"), GOAL},
		// quests
		{p("(?:what|which|how many)(?: free to play| members)? quests? (?:do i have|have i got|are)(?: left| still| there| remaining| to do| undone)*(?: left| to do| remaining| for me)?|quests? left|what quests (?:havent i|have i not) (?:done|finished)|(?:list|show)(?: me)?(?: all)?(?: my)? quests"), "what quests can i do"},
		{p("(?:is|was) (.+? quest|dragon slayer.*|cooks assistant|demon slayer|.+? (?:assistant|knight|slayer)) worth(?: it| doing| the time)?"), "what are the rewards for $1"},
		// gear
		{p("(?:help me )?(?:with |on )?(?:my )?(?:gear|armou?r|equipment|loadout|setup)(?: help| advice| tips| ideas| suggestions)?(?: please)?|how do i (?:gear|gear up|upgrade my gear|improve my gear)"), "what gear should i use"},
		{p("(?:help me |how do i )?(?:pick|choose|find|get|buy)(?: me)? (?:a |my |an? )?(?:good |better |new )?(weapon|sword|helmet|helm|shield|armou?r|body|bow|staff|amulet|cape|boots|gloves)"), "what is the best $1 for me"},
		{p("(?:whats |what is |what are )?(?:the |my )?(?:bis|best in slot|best setup|best items?)(?: gear| items?| setup)?(?: for)?(?: me| free to play| members| right now| at my level| my level)*"), "what is the best gear for me"},
		// places
		{p("where (?:can|do|should|to) i? ?(?:go to )?(?:smelt|make bars)(?: .*)?"), "where is the nearest furnace"},
		{p("where (?:can|do|should|to) i? ?(?:go to )?(?:smith|use my bars|make armou?r|hammer)(?: .*)?"), "where is the nearest anvil"},
		{p("where (?:can|do|should|to) i? ?(?:go to )?cook(?: my| some)?(?: food| fish| this| meat)?"), "where is the nearest range"},
		{p("where (?:can|do|should|to) i? ?(?:go to )?tan(?: .*)?|where is the tanner|(?:closest|nearest) tannery?"), "where is the nearest tanner"},
		{p("(?:where (?:can|do|should|to) i? ?(?:go to )?)(?:chop|cut)(?: down)?(?: some| the)? (?:trees?|wood)|(?:where is the |wheres the )?(?:closest|nearest) trees?"), "where can i chop logs"},
		{p("where (?:can|do|should|to) i? ?(?:buy|get)(?: some)? arrows"), "where can i buy iron arrow"},
		{p("what (?:drops|gives) runes|who drops runes|where do i get runes(?: from)?"), "what drops law rune"},
		// making
		{p("(?:make|cook|bake|smelt|smith|craft|fletch|brew) (?:me )?(?:a |an |some )(.+)"), "how do i make $1"},
		{p("how do i (make|bake|cook) (?:a )?(?:pie|pies)"), "how do i make redberry pie"},
		// drops
		{p("(?:what is |whats |show me )?(?:the |an? )?(.+?)(?:s)? (?:loot|loot table|drop table|drops table|drops list|drop list)"), "what does $1 drop"},
		{p("(?:how rare|how common|what are the odds|what are the chances|whats the chance)(?: is| of| are)?(?: getting| of)?(?: an?| the)? (.+)"), "what drops $1"},
		// prices
		{p("(?:pc|pest control) (?!guide|strategy|rewards?|points?|location|tips|minigame|shop|world|boat|island|armou?r|help|gear)(.+)"), "price of $1"},
		{p("(?:whats|what is|what are|how much is|how much are|how is|hows)(?: an?| the)? (.+?) (?:going for|selling for|trading at|trading for|at(?: right)? now|sitting at)(?: .*)?"), "price of $1"},
		{p("(?:is|are)(?: an?| the)? (.+?) (?:expensive|cheap|pricey|costly)"), "price of $1"},
	};

	private final SageChat chat;
	private SageKnowledge wiki;
	private SageChat.Toolbox me;
	final Map<SageKnowledge.Entry, String> places = new LinkedHashMap<>();
	SageKnowledge.Entry topic;

	SageEveryday(SageChat chat)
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

	static String sameAs(String text)
	{
		for (Object[] rule : SAME_AS)
		{
			Matcher m = ((Pattern) rule[0]).matcher(text);
			if (m.matches())
			{
				String to = (String) rule[1];
				return to.contains("$1") && (m.groupCount() < 1 || m.group(1) == null) ? text : (to.contains("$1") ? to.replace("$1", m.group(1)) : to).trim();
			}
		}
		return text;
	}

	// ================================================================ Answers

	private static final Pattern HAVE = p("(?:do|have) i (?:still |even )?(?:have|own|got|carry)(?: got)?(?: an?| any| some| the| enough)? (.+?)(?: in (?:my |the )?(?:bank|inventory|bag))?(?: left| on me)?");
	private static final Pattern HOW_MANY = p("how (?:many|much) (.+?) (?:do i (?:have|own|got)|have i got|are in my (?:bank|inventory)|is in my (?:bank|inventory)|i have|i got)(?: left| in (?:my |the )?(?:bank|inventory)| on me)*");
	private static final Pattern IN_BANK = p("(?:is|are) there (?:an? |any |some )?(.+?) in my (?:bank|inventory|bag)|(?:is|are) my (.+?) in (?:my |the )?bank");
	private static final Pattern SELL = p("(?:what|which)(?: items?| stuff| things?)? (?:should|can|could) i sell(?: .*)?|(?:whats|what is|what are)(?: my| the)? (?:most (?:expensive|valuable)|priciest)(?: .*)?|my most (?:expensive|valuable) .*|(?:is there )?anything (?:valuable|worth selling|good) in my (?:bank|inventory)");
	private static final Pattern BOSS = p("\\bboss(?:es)?\\b");
	private static final Pattern BOSS_PICK = p("\\b(free to play|easiest|easy|beginner|first|my level|for me|should|can i|could i|what|which|best|list|start|try|do an?|fight an?|kill an?|any|good|solo)\\b|^boss(?:es|ing)?$");
	private static final Pattern STACK = p("(?:price of |how much (?:is|are|for|would|do|does|can i get for|will|to buy) |whats |what is |what are |value of |cost of )?(?:the )?(\\d[\\d,]*)(k)? (?:of )?(?!an? )([a-z].+?)(?: (?:worth|cost|price|sell for|go for|going for|be))*");
	private static final Pattern DONE = p("(?:have i|did i|havent i|didnt i) (?:already |ever |even )?(?:done|do|finish|finished|complete|completed|beat|beaten)(?: the)? (.+?)(?: yet| already| quest)*|(?:is|was) (.+?) (?:done|finished|complete|completed)(?: yet| already)?");
	private static final Pattern DONE_COUNT = p("how many quests (?:have|did|do) i (?:done|do|finish\\w*|complete\\w*|have done|beat\\w*)(?: .*)?");
	private static final Pattern HOW_HARD = p("how (?:hard|difficult|tough|strong|dangerous) (?:is|are|does|do) (.+?)(?: hit| to (?:kill|beat|fight)| to do)?|(?:is|are) (.+?) (?:hard|difficult|tough|strong|dangerous|easy)(?: to (?:kill|beat|fight))?|(?:whats |what is )?(?:the )?(.+?)s? (?:max|maximum) hit|(?:whats |what is )?(?:the )?max(?:imum)? hit (?:of|for) (.+)");
	private static final Pattern HEAL = p("(?:how (?:much|many)|what)(?: hitpoints| health| points)* (?:does|do|will|would)(?: an?| the)? (.+?) (?:heal|restore|give|recover)(?: me)?(?: hitpoints)?|does(?: an?)? (.+?) heal(?: .*)?|(.+?) heal(?:s|ing)?(?: amount)?");
	private static final Pattern STORE = p("(?:where (?:is|are|can i find|do i find) |wheres |find |nearest |closest |where is the |to )*(?:the |a |an )?(?:nearest |closest )?general stores?(?: at| near me)?");
	private static final Pattern SELL_WHERE = p("where (?:can|do|should|to) i? ?(?:go to )?sell(?: my| some)?(?: stuff| items?| things| loot| gear| junk| this)?");
	private static final Pattern BUY_FOOD = p("where (?:can|do|should|to) i? ?(?:buy|get|find)(?: some| any)? food(?: from)?");

	String answer(String text, SageKnowledge knowledge, SageChat.Toolbox toolbox)
	{
		places.clear();
		topic = null;
		wiki = knowledge;
		me = toolbox;
		if (wiki == null || me == null)
		{
			return null;
		}
		String found = bosses(text);
		found = found != null ? found : have(text);
		found = found != null ? found : toSell(text);
		found = found != null ? found : stack(text);
		found = found != null ? found : questStatus(text);
		found = found != null ? found : howHard(text);
		found = found != null ? found : heal(text);
		found = found != null ? found : shops(text);
		return found;
	}

	private SageKnowledge.Entry named(String phrase, String kind)
	{
		String w = phrase == null ? "" : phrase.trim();
		SageKnowledge.Entry e = wiki.named(w, x -> kind.equals(x.k));
		if (e == null)
		{
			e = wiki.find(w).entry;
		}
		return e != null && kind.equals(e.k) ? e : null;
	}

	private static String first(Matcher m)
	{
		for (int g = 1; g <= m.groupCount(); g++)
		{
			if (m.group(g) != null)
			{
				return m.group(g);
			}
		}
		return "";
	}

	/** Everything the player holds, by where it is. The bank is missing until it's been opened. */
	private Map<String, Map<String, Integer>> things()
	{
		Map<String, Map<String, Integer>> all = new LinkedHashMap<>();
		for (String where : new String[]{"inventory", "equipment", "bank"})
		{
			Map<String, Integer> items = me.items(where);
			if (items != null)
			{
				all.put(where, items);
			}
		}
		return all;
	}

	private String openBank()
	{
		return me.items("bank") != null ? "" : pick(" I haven't seen your bank yet, though: open it once and ask again.", " That's without your bank. Open it once so I can look.");
	}

	private String have(String text)
	{
		Matcher m = HAVE.matcher(text);
		m = m.matches() ? m : HOW_MANY.matcher(text);
		m = m.matches() ? m : IN_BANK.matcher(text);
		if (!m.matches())
		{
			return null;
		}
		String what = first(m).trim();
		if (what.matches("(?:money|gold|cash|coins|gp)"))
		{
			what = "coins";
		}
		else if (what.matches(".*\\b(xp|levels?|quests?|quest points|time|kills|to|for|req\\w*|need)\\b.*"))
		{
			return null;
		}
		SageKnowledge.Entry e = named(what, "item");
		String title = e == null ? what : e.t;
		if (e == null && !what.equals("coins"))
		{
			return null;
		}
		topic = e;
		List<String> spots = new ArrayList<>();
		long total = 0;
		for (Map.Entry<String, Map<String, Integer>> place : things().entrySet())
		{
			for (Map.Entry<String, Integer> i : place.getValue().entrySet())
			{
				if (i.getKey().equalsIgnoreCase(title))
				{
					total += i.getValue();
					spots.add(place.getKey().equals("equipment") ? "on you" : "in your " + place.getKey());
				}
			}
		}
		String thing = title.toLowerCase(Locale.ROOT);
		if (total == 0)
		{
			return pick("No " + thing + " that I can see.", "Not one " + thing + ", I'm afraid.", "I looked, but there's no " + thing + " among your things.") + openBank();
		}
		String n = String.format("%,d", total);
		String where = SageExpert.list(spots, "and");
		return pick("You have " + n + " " + thing + ", " + where + ".", "Yes: " + n + " " + thing + " " + where + ".", n + " " + thing + ", " + where + ", by my count.") + openBank();
	}

	private String toSell(String text)
	{
		if (!SELL.matcher(text).matches())
		{
			return null;
		}
		Map<String, Long> worth = new LinkedHashMap<>();
		Map<String, Integer> count = new LinkedHashMap<>();
		boolean selling = text.contains("sell");
		for (Map.Entry<String, Map<String, Integer>> place : things().entrySet())
		{
			for (Map.Entry<String, Integer> i : place.getValue().entrySet())
			{
				long each = i.getKey().equals("Coins") || selling && place.getKey().equals("equipment") ? 0 : me.priceOf(i.getKey());
				if (each > 0)
				{
					worth.merge(i.getKey(), each * i.getValue(), Long::sum);
					count.merge(i.getKey(), i.getValue(), Integer::sum);
				}
			}
		}
		if (worth.isEmpty())
		{
			return pick("I can't see anything of yours worth selling.", "Nothing that would fetch a price, from what I can see.") + openBank();
		}
		List<String> top = worth.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(3)
			.map(x -> x.getKey() + (count.get(x.getKey()) > 1 ? " x" + String.format("%,d", count.get(x.getKey())) : "") + " (" + gp(x.getValue()) + ")").collect(Collectors.toList());
		return (selling ? pick("These would bring in the most: ", "Worth the most on the Exchange: ", "I'd look at ") : pick("Your most valuable things: ", "Top of your hoard: ", "The jewels of your collection: "))
			+ SageExpert.list(top, "and") + "." + (selling ? pick(" Keep whatever you still use, mind.", " Don't sell anything you train with.", "") : "") + openBank();
	}

	private static String gp(long amount)
	{
		return String.format("%,d gp", amount);
	}

	private String bosses(String text)
	{
		if (!BOSS.matcher(text).find() && !text.contains("bossing") || !BOSS_PICK.matcher(text).find() || text.matches(".*\\b(pet|pets|money|drops?|slayer|agility|jar|food|eat|gear|weapon|bring)\\b.*"))
		{
			return null;
		}
		List<SageKnowledge.Entry> list = new ArrayList<>();
		for (String name : me.membersWorld() ? new String[]{"Brutus", "Obor", "Bryophyta", "Giant Mole", "Barrows", "Sarachnis", "Dagannoth Rex", "Kalphite Queen"} : new String[]{"Brutus", "Obor", "Bryophyta"})
		{
			SageKnowledge.Entry e = wiki.byTitle(name);
			if (e != null && "monster".equals(e.k) && e.field("combat") != null && !e.qo)
			{
				list.add(e);
			}
		}
		if (list.isEmpty())
		{
			return null;
		}
		list.sort(Comparator.comparingInt(e -> SageChat.firstNumber(e.field("combat"))));
		int mine = me.combatLevel();
		SageKnowledge.Entry best = list.get(0);
		if (!text.matches(".*\\b(easiest|easy|beginner|first)\\b.*"))
		{
			for (SageKnowledge.Entry e : list)
			{
				best = SageChat.firstNumber(e.field("combat")) <= mine + 45 ? e : best;
			}
		}
		topic = best;
		for (SageKnowledge.Entry e : list)
		{
			if (e.p != null && !e.p.isEmpty())
			{
				places.put(e, e.t);
			}
		}
		List<String> others = list.stream().map(e -> e.t + " (level " + SageChat.firstNumber(e.field("combat")) + ")").collect(Collectors.toList());
		String bring = chat.whatToBring(best);
		int level = SageChat.firstNumber(best.field("combat"));
		return pick("At combat " + mine + ", I'd try " + best.t + ", level " + level + ". ", best.t + " is the one for you: level " + level + " to your " + mine + ". ", "Start with " + best.t + " (level " + level + "). ")
			+ (bring == null ? "" : bring + " ") + (others.size() > 1 ? pick("All the ones I'd consider: ", "The full line-up: ", "Your options: ") + SageExpert.list(others, "and") + "." : "")
			+ (level > mine ? pick(" Take plenty of food.", " Pack good food and bank your valuables.") : "");
	}

	private String stack(String text)
	{
		Matcher m = STACK.matcher(text);
		if (!m.matches() || !text.matches(".*\\b(price|how much|worth|cost|value|sell|going)\\b.*"))
		{
			return null;
		}
		if (m.group(1).length() > 9)
		{
			return null;
		}
		long n = Long.parseLong(m.group(1).replace(",", "")) * (m.group(2) == null ? 1 : 1000);
		SageKnowledge.Entry e = named(m.group(3), "item");
		long each = e == null ? -1 : me.priceOf(e.t);
		if (each <= 0 || n < 2)
		{
			return null;
		}
		topic = e;
		String many = String.format("%,d", n) + " " + e.t.toLowerCase(Locale.ROOT);
		return pick(many + " comes to about " + gp(n * each) + ", at " + gp(each) + " each.", "About " + gp(n * each) + " for " + many + " (" + gp(each) + " apiece).", "At " + gp(each) + " each, that's " + gp(n * each) + ".");
	}

	private String questStatus(String text)
	{
		if (DONE_COUNT.matcher(text).matches())
		{
			int done = 0;
			int all = 0;
			for (SageKnowledge.Entry e : wiki.entries())
			{
				Boolean finished = "quest".equals(e.k) && e.field("difficulty") != null ? me.questDone(e.t) : null;
				if (finished != null)
				{
					all++;
					done += finished ? 1 : 0;
				}
			}
			return all == 0 ? null : pick("You've finished " + done + " of the " + all + " quests I can check.", done + " quests done, out of " + all + ".", "By my tally, " + done + " finished and " + (all - done) + " to go.")
				+ " " + pick("That's ", "You have ") + me.questPoints() + " quest points.";
		}
		Matcher m = DONE.matcher(text);
		SageKnowledge.Entry q = m.matches() ? named(first(m), "quest") : null;
		Boolean done = q == null ? null : me.questDone(q.t);
		if (done == null)
		{
			return null;
		}
		topic = q;
		return done ? pick("Yes, " + q.t + " is finished.", "You have! " + q.t + " is done.", q.t + "? Long finished.")
			: pick("Not finished yet, " + q.t + ". ", "No, " + q.t + " is still waiting. ", "You haven't finished " + q.t + " yet. ") + me.questReadiness(q);
	}

	private String howHard(String text)
	{
		Matcher m = HOW_HARD.matcher(text);
		SageKnowledge.Entry e = m.matches() ? named(first(m), "monster") : null;
		Integer level = e == null ? null : SageChat.firstNumber(e.field("combat"));
		if (level == null)
		{
			return null;
		}
		topic = e;
		String max = e.field("max hit");
		Integer hp = SageChat.firstNumber(e.field("hitpoints"));
		int gap = level - me.combatLevel();
		String hits = max == null ? "" : pick(e.t + " can hit up to " + max + ". ", "Its biggest hit: " + max + ". ", "Expect hits of up to " + max + ". ");
		String size = pick("It's level " + level + (hp == null ? "" : " with " + hp + " hitpoints") + ". ", "Level " + level + (hp == null ? "" : ", " + hp + " hitpoints") + ". ");
		return (text.contains(" hit") ? hits + size : size + hits) + (gap > 40 ? pick("That's a real fight for you at " + me.combatLevel() + ".", "Far above your " + me.combatLevel() + ", so go prepared.")
			: gap > 0 ? pick("A fair challenge at your " + me.combatLevel() + ".", "A little above you, so bring food.") : pick("You should manage it easily enough.", "Nothing you can't handle at " + me.combatLevel() + "."));
	}

	private String heal(String text)
	{
		Matcher m = HEAL.matcher(text);
		SageKnowledge.Entry e = m.matches() ? named(first(m), "item") : null;
		Integer heals = e == null ? null : SageExpert.heals(e);
		if (heals == null)
		{
			return null;
		}
		topic = e;
		return pick(e.t + " heals " + heals + " hitpoints.", heals + " hitpoints from " + e.t.toLowerCase(Locale.ROOT) + ".", "Eat " + e.t.toLowerCase(Locale.ROOT) + " and you get " + heals + " hitpoints back.");
	}

	private String shops(String text)
	{
		boolean sell = SELL_WHERE.matcher(text).matches();
		if (BUY_FOOD.matcher(text).matches())
		{
			return pick("The Grand Exchange has the widest choice. ", "Go to the Grand Exchange for a big stack. ") + pick("Ask me for the best food and I'll name one for your purse.", "Or catch and cook your own: it's free, and good xp.");
		}
		if (!sell && !STORE.matcher(text).matches())
		{
			return null;
		}
		int[] here = me.location();
		SageKnowledge.Entry shop = wiki.entries().stream()
			.filter(e -> "shop".equals(e.k) && e.t.toLowerCase(Locale.ROOT).contains("general store") && e.p != null && !e.p.isEmpty() && !e.qo && (me.membersWorld() || !SageChat.membersOnly(e)))
			.min(Comparator.comparingInt(e -> SageChat.distanceTo(here, e.p))).orElse(null);
		if (shop == null)
		{
			return null;
		}
		topic = shop;
		places.put(shop, shop.t);
		String name = shop.t.replaceAll("\\.$", "");
		return sell ? pick("The Grand Exchange pays best. ", "Take it to the Grand Exchange, north-west of Varrock. ") + pick("For odds and ends, the nearest shop is " + name + ".", name + " will buy almost anything, but for less.")
			: pick("The nearest is " + name + ".", name + " is closest to you.", "Try " + name + ", it's nearest.");
	}
}
