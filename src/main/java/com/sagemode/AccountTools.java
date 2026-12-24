package com.sagemode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.game.ItemManager;

/**
 * The Sage's tools for reading the player's account and the game: skills, quests, items, bank,
 * location, world and prices. The offline chat uses them for questions like "can I do Dragon
 * Slayer?", and the Claude mode will call the same tools.
 * <p>
 * Every method here must run on the client thread, because it reads live game state.
 */
class AccountTools implements SageChat.Toolbox
{
	private static final Pattern SKILL_REQUIREMENT = Pattern.compile("(\\d{1,2})\\s+([A-Za-z]+)");
	private static final Pattern QUEST_POINTS = Pattern.compile("(\\d{1,3})\\s+quest points?", Pattern.CASE_INSENSITIVE);

	private final Client client;
	private final ItemManager itemManager;
	private final Supplier<SageKnowledge> knowledge;

	/** The bank as it was the last time the player opened it this session (item id -> quantity). */
	private Map<Integer, Integer> lastSeenBank;

	AccountTools(Client client, ItemManager itemManager, Supplier<SageKnowledge> knowledge)
	{
		this.client = client;
		this.itemManager = itemManager;
		this.knowledge = knowledge;
	}

	/** Remembers the bank's contents whenever the player has it open. */
	void onContainerChanged(int containerId, ItemContainer container)
	{
		if (containerId == InventoryID.BANK && container != null)
		{
			lastSeenBank = countItems(container);
		}
	}

	void reset()
	{
		lastSeenBank = null;
		priceCache.clear();
	}

	// ---------------------------------------------------------------- Raw account data

	/** Skill name -> real (unboosted) level. */
	Map<String, Integer> skillLevels()
	{
		Map<String, Integer> levels = new LinkedHashMap<>();
		for (Skill skill : Skill.values())
		{
			levels.put(skill.getName(), client.getRealSkillLevel(skill));
		}
		return levels;
	}

	@Override
	public int questPoints()
	{
		return client.getVarpValue(VarPlayerID.QP);
	}

	QuestState questState(Quest quest)
	{
		return quest.getState(client);
	}

	/** Item id -> quantity for the inventory, worn equipment, or the last-seen bank (null if never opened). */
	private Map<Integer, Integer> itemIds(String where)
	{
		switch (where)
		{
			case "equipment":
				return countItems(client.getItemContainer(InventoryID.WORN));
			case "bank":
				return lastSeenBank;
			default:
				return countItems(client.getItemContainer(InventoryID.INV));
		}
	}

	/** Item name -> quantity for the inventory, worn equipment, or the last-seen bank (null if never opened). */
	@Override
	public Map<String, Integer> items(String where)
	{
		Map<Integer, Integer> byId = itemIds(where);
		if (byId == null)
		{
			return null;
		}
		Map<String, Integer> named = new LinkedHashMap<>();
		for (Map.Entry<Integer, Integer> e : byId.entrySet())
		{
			named.merge(itemManager.getItemComposition(e.getKey()).getName(), e.getValue(), Integer::sum);
		}
		return named;
	}

	WorldPoint playerLocation()
	{
		Player player = client.getLocalPlayer();
		return player == null ? null : player.getWorldLocation();
	}

	@Override
	public long itemsValue(String where)
	{
		Map<Integer, Integer> byId = itemIds(where);
		if (byId == null)
		{
			return -1;
		}
		long total = 0;
		for (Map.Entry<Integer, Integer> e : byId.entrySet())
		{
			total += (long) itemManager.getItemPrice(e.getKey()) * e.getValue();
		}
		return total;
	}

	@Override
	public Integer level(String skillName)
	{
		Skill skill = skillByName(skillName);
		return skill == null ? null : client.getRealSkillLevel(skill);
	}

	@Override
	public int combatLevel()
	{
		Player player = client.getLocalPlayer();
		return player == null ? 3 : player.getCombatLevel();
	}

	@Override
	public int totalLevel()
	{
		return client.getTotalLevel();
	}

	@Override
	public String playerName()
	{
		Player player = client.getLocalPlayer();
		return player == null ? null : player.getName();
	}

	@Override
	public String whereAmI()
	{
		WorldPoint here = playerLocation();
		if (here == null)
		{
			return Say.pick("I can't tell where you are just now.", "My crystal ball is cloudy. Ask me again in a moment.");
		}
		String place = nearestPlace();
		String world = onMembersWorld() ? "a members world" : "a free-to-play world";
		String coords = " (" + here.getX() + ", " + here.getY() + (here.getPlane() > 0 ? ", floor " + here.getPlane() : "") + ")";
		return (place != null ? Say.pick("You're near ", "You're around ", "We're close to ") + place
			: Say.pick("You're somewhere I don't have a name for", "This spot isn't in my scrolls by name")) + coords
			+ ", on " + world + ".";
	}

	@Override
	public String lowestSkill()
	{
		Skill lowest = null;
		int lowestXp = Integer.MAX_VALUE;
		for (Skill skill : Skill.values())
		{
			int xp = client.getSkillExperience(skill);
			if (xp < lowestXp)
			{
				lowestXp = xp;
				lowest = skill;
			}
		}
		return lowest == null ? null : lowest.getName() + " (level " + client.getRealSkillLevel(lowest) + ")";
	}

	@Override
	public int[] location()
	{
		WorldPoint here = playerLocation();
		return here == null ? null : new int[]{here.getX(), here.getY(), here.getPlane()};
	}

	private final Map<String, Long> priceCache = new HashMap<>();

	@Override
	public long priceOf(String itemName)
	{
		return priceCache.computeIfAbsent(itemName.toLowerCase(Locale.ROOT), name ->
		{
			var results = itemManager.search(itemName);
			if (results == null)
			{
				return -1L;
			}
			for (var r : results)
			{
				if (r.getName().equalsIgnoreCase(name))
				{
					return itemManager.getItemPrice(r.getId());
				}
			}
			return -1L;
		});
	}

	// Metal tiers: name, level needed to wield or wear, and the monster level that tier handles comfortably
	private static final Object[][] METALS = {
		{"dragon", 60, 95}, {"rune", 40, 75}, {"adamant", 30, 55}, {"mithril", 20, 40}, {"black", 10, 32},
		{"white", 10, 32}, {"steel", 5, 28}, {"iron", 1, 20}, {"bronze", 1, 15},
	};
	// Bows: name, Ranged level needed, comfortable monster level
	private static final Object[][] BOWS = {
		{"magic", 50, 80}, {"yew", 40, 65}, {"maple", 30, 50}, {"willow", 20, 38}, {"oak", 5, 25},
	};
	private static final Pattern MELEE_WEAPON = Pattern.compile(
		"\\b(scimitar|longsword|sword|battleaxe|warhammer|mace|dagger|2h sword|spear|hasta|halberd|axe|claws|pickaxe)\\b");
	private static final Pattern ARMOUR = Pattern.compile(
		"\\b(platebody|chainbody|platelegs|plateskirt|full helm|med helm|kiteshield|sq shield)\\b");

	/**
	 * The best weapon and body armour the player owns (worn, inventory, or bank if seen) and has the
	 * levels to use. Their tiers decide how strong a monster the Sage will suggest.
	 */
	@Override
	public SageChat.Gear gear()
	{
		List<String> owned = new ArrayList<>();
		for (String where : new String[]{"equipment", "inventory", "bank"})
		{
			Map<String, Integer> items = items(where);
			if (items != null)
			{
				owned.addAll(items.keySet());
			}
		}

		int attack = client.getRealSkillLevel(Skill.ATTACK);
		int defence = client.getRealSkillLevel(Skill.DEFENCE);
		int ranged = client.getRealSkillLevel(Skill.RANGED);

		int weaponLevel = -1;
		String weaponName = null;
		int armourLevel = -1;
		String armourName = null;
		for (String item : owned)
		{
			String name = item.toLowerCase(Locale.ROOT);
			if (MELEE_WEAPON.matcher(name).find())
			{
				for (Object[] metal : METALS)
				{
					if (name.startsWith((String) metal[0]) && attack >= (int) metal[1] && (int) metal[2] > weaponLevel)
					{
						weaponLevel = (int) metal[2];
						weaponName = item;
					}
				}
			}
			if (name.contains("shortbow") || name.contains("longbow"))
			{
				for (Object[] bow : BOWS)
				{
					if (name.startsWith((String) bow[0]) && ranged >= (int) bow[1] && (int) bow[2] > weaponLevel)
					{
						weaponLevel = (int) bow[2];
						weaponName = item;
					}
				}
			}
			if (ARMOUR.matcher(name).find())
			{
				for (Object[] metal : METALS)
				{
					if (name.startsWith((String) metal[0]) && defence >= (int) metal[1] && (int) metal[2] > armourLevel)
					{
						armourLevel = (int) metal[2];
						armourName = (String) metal[0] + " armour";
					}
				}
			}
		}

		if (weaponLevel < 0)
		{
			return new SageChat.Gear(-1, null); // e.g. a mage, or nothing found: don't limit by gear
		}
		// Weapon and armour together; without armour, aim a bit lower
		int comfortable = armourLevel < 0 ? weaponLevel - 10 : (weaponLevel + armourLevel) / 2;
		String description = "your " + weaponName.toLowerCase(Locale.ROOT)
			+ (armourName != null ? " and " + armourName : " (and no metal armour)");
		return new SageChat.Gear(Math.max(5, comfortable), description);
	}

	@Override
	public boolean membersWorld()
	{
		return onMembersWorld();
	}

	@Override
	public Boolean questDone(String name)
	{
		for (Quest quest : Quest.values())
		{
			if (quest.getName().equalsIgnoreCase(name))
			{
				return questState(quest) == QuestState.FINISHED;
			}
		}
		return null; // not a quest the client knows by that name
	}

	boolean onMembersWorld()
	{
		return client.getWorldType().contains(WorldType.MEMBERS);
	}

	/** The closest town, dungeon or guild the Sage knows, within about 150 tiles. */
	String nearestPlace()
	{
		WorldPoint here = playerLocation();
		SageKnowledge wiki = knowledge.get();
		if (here == null || wiki == null)
		{
			return null;
		}
		String best = null;
		int bestDistance = 150;
		for (SageKnowledge.Entry e : wiki.entries())
		{
			if (!"place".equals(e.k) || e.p == null)
			{
				continue;
			}
			for (int[] p : e.p)
			{
				int plane = p.length > 2 ? p[2] : 0;
				if (plane != here.getPlane())
				{
					continue;
				}
				int distance = Math.max(Math.abs(p[0] - here.getX()), Math.abs(p[1] - here.getY()));
				if (distance < bestDistance)
				{
					bestDistance = distance;
					best = e.t;
				}
			}
		}
		return best;
	}

	private static Map<Integer, Integer> countItems(ItemContainer container)
	{
		Map<Integer, Integer> counts = new LinkedHashMap<>();
		if (container == null)
		{
			return counts;
		}
		for (Item item : container.getItems())
		{
			if (item.getId() > 0 && item.getQuantity() > 0)
			{
				counts.merge(item.getId(), item.getQuantity(), Integer::sum);
			}
		}
		return counts;
	}

	// ---------------------------------------------------------------- Answers for the chat

	@Override
	public String questReadiness(SageKnowledge.Entry quest)
	{
		Quest gameQuest = questByName(quest.t);
		if (gameQuest != null)
		{
			QuestState state = questState(gameQuest);
			if (state == QuestState.FINISHED)
			{
				return Say.pick("You've already completed " + quest.t + ".", quest.t + "? Done and dusted.", "You finished " + quest.t + " already. Well done!");
			}
			if (state == QuestState.IN_PROGRESS)
			{
				return Say.pick("You've already started " + quest.t + ". ", "You're partway through " + quest.t + ". ") + startHint(quest);
			}
		}

		List<String> missing = missingRequirements(quest, gameQuest);
		if (missing.isEmpty())
		{
			return Say.pick("Yes! You meet the requirements for " + quest.t + ". ", "You're ready for " + quest.t + ". ", "Good news: nothing stops you from doing " + quest.t + ". ") + startHint(quest);
		}
		return Say.pick("Not yet. For " + quest.t + " you still need: ", "Almost. " + quest.t + " still needs: ", "Not quite. You're missing: ") + String.join("; ", missing) + ".";
	}

	@Override
	public String doableQuests()
	{
		SageKnowledge wiki = knowledge.get();
		if (wiki == null)
		{
			return null;
		}
		List<String> started = new ArrayList<>();
		List<String> ready = new ArrayList<>();
		for (SageKnowledge.Entry e : wiki.entries())
		{
			if (!"quest".equals(e.k))
			{
				continue;
			}
			Quest gameQuest = questByName(e.t);
			if (gameQuest == null)
			{
				continue;
			}
			QuestState state = questState(gameQuest);
			if (state == QuestState.FINISHED)
			{
				continue;
			}
			if (state == QuestState.IN_PROGRESS)
			{
				started.add(e.t);
			}
			else if (missingRequirements(e, gameQuest).isEmpty())
			{
				ready.add(e.t);
			}
		}
		if (started.isEmpty() && ready.isEmpty())
		{
			return Say.pick("I can't find a quest you're ready for right now. Train up a little and ask me again.", "Nothing fits just yet. A few more levels and you'll have options.");
		}
		StringBuilder out = new StringBuilder();
		if (!ready.isEmpty())
		{
			out.append(Say.pick("You can start: ", "Quests ready for you: ", "You qualify for: ")).append(listSome(ready, 6)).append(". ");
		}
		if (!started.isEmpty())
		{
			out.append(Say.pick("Already in progress: ", "Don't forget the ones you've started: ", "Still unfinished: ")).append(listSome(started, 4)).append(".");
		}
		return out.toString().trim();
	}

	@Override
	public String price(String itemName)
	{
		String wanted = itemName.trim().toLowerCase(Locale.ROOT);
		var results = itemManager.search(itemName);
		if (results == null || results.isEmpty())
		{
			return null;
		}
		var best = results.get(0);
		for (var r : results)
		{
			if (r.getName().equalsIgnoreCase(wanted))
			{
				best = r;
				break;
			}
		}
		long ge = itemManager.getItemPrice(best.getId());
		long alch = itemManager.getItemComposition(best.getId()).getHaPrice();
		return Say.pick(best.getName() + " sells for about " + coins(ge) + " on the Grand Exchange. High alchemy gives " + coins(alch) + ".",
			best.getName() + " goes for around " + coins(ge) + " on the GE, or " + coins(alch) + " if you high alch it.",
			"The GE has " + best.getName() + " at about " + coins(ge) + ". High alch: " + coins(alch) + ".");
	}

	@Override
	public String xpToLevel(String skillName, int level)
	{
		Skill skill = skillByName(skillName);
		if (skill == null)
		{
			return null;
		}
		if (level < 2 || level > Experience.MAX_REAL_LEVEL)
		{
			return Say.pick("Levels go from 1 to ", "Skills only go up to level ") + Experience.MAX_REAL_LEVEL + ", traveller.";
		}
		int current = client.getSkillExperience(skill);
		int target = Experience.getXpForLevel(level);
		if (current >= target)
		{
			return Say.pick("You're already level ", "Already there! You're level ") + client.getRealSkillLevel(skill) + " " + skill.getName() + ".";
		}
		String xp = String.format("%,d", target - current);
		return Say.pick("You need " + xp + " more " + skill.getName() + " xp to reach level " + level + ".",
			"That's " + xp + " " + skill.getName() + " xp to go until " + level + ".",
			level + " " + skill.getName() + " is " + xp + " xp away.");
	}

	@Override
	public long xpNeeded(String skillName, int level)
	{
		Skill skill = skillByName(skillName);
		return skill == null || level < 2 || level > Experience.MAX_REAL_LEVEL ? -1 : Experience.getXpForLevel(level) - client.getSkillExperience(skill);
	}

	@Override
	public String skillLevel(String skillName)
	{
		Skill skill = skillByName(skillName);
		if (skill == null)
		{
			return null;
		}
		int level = client.getRealSkillLevel(skill);
		int boosted = client.getBoostedSkillLevel(skill);
		String extra = boosted != level ? " (currently " + boosted + " with boosts or drains)" : "";
		String xp = String.format("%,d", client.getSkillExperience(skill));
		return Say.pick("Your " + skill.getName() + " level is " + level + extra + ", with " + xp + " xp.",
			"You're level " + level + " " + skill.getName() + extra + " (" + xp + " xp).",
			level + " " + skill.getName() + extra + ", " + xp + " xp in total.");
	}

	// ---------------------------------------------------------------- Requirement checking

	/** What the player is still missing for a quest: skill levels, other quests and quest points. */
	List<String> missingRequirements(SageKnowledge.Entry quest, Quest gameQuest)
	{
		List<String> missing = new ArrayList<>();
		String reqs = quest.field("requirements");
		if (reqs == null)
		{
			return missing;
		}

		Map<String, Integer> needed = new HashMap<>();
		Matcher m = SKILL_REQUIREMENT.matcher(reqs);
		while (m.find())
		{
			Skill skill = skillByName(m.group(2));
			if (skill != null)
			{
				needed.merge(skill.getName(), Integer.parseInt(m.group(1)), Math::max);
			}
		}
		for (Map.Entry<String, Integer> need : needed.entrySet())
		{
			Skill skill = skillByName(need.getKey());
			int have = client.getRealSkillLevel(skill);
			if (have < need.getValue())
			{
				missing.add(need.getValue() + " " + need.getKey() + " (you have " + have + ")");
			}
		}

		String lower = reqs.toLowerCase(Locale.ROOT);
		for (Quest other : Quest.values())
		{
			if (other == gameQuest || other.getName().length() < 4)
			{
				continue;
			}
			if (lower.contains(other.getName().toLowerCase(Locale.ROOT)) && questState(other) != QuestState.FINISHED)
			{
				missing.add("finish " + other.getName());
			}
		}

		Matcher qp = QUEST_POINTS.matcher(reqs);
		if (qp.find())
		{
			int need = Integer.parseInt(qp.group(1));
			int have = questPoints();
			if (have < need)
			{
				missing.add(need + " quest points (you have " + have + ")");
			}
		}
		return missing;
	}

	// ---------------------------------------------------------------- Helpers

	static Quest questByName(String name)
	{
		for (Quest q : Quest.values())
		{
			if (q.getName().equalsIgnoreCase(name))
			{
				return q;
			}
		}
		return null;
	}

	static Skill skillByName(String name)
	{
		if (name == null)
		{
			return null;
		}
		String n = name.trim();
		for (Skill s : Skill.values())
		{
			if (s.getName().equalsIgnoreCase(n))
			{
				return s;
			}
		}
		// common short forms
		switch (n.toLowerCase(Locale.ROOT))
		{
			case "att":
				return Skill.ATTACK;
			case "str":
				return Skill.STRENGTH;
			case "def":
				return Skill.DEFENCE;
			case "defense":
				return Skill.DEFENCE;
			case "hp":
				return Skill.HITPOINTS;
			case "range":
				return Skill.RANGED;
			case "mage":
				return Skill.MAGIC;
			case "rc":
				return Skill.RUNECRAFT;
			case "runecrafting":
				return Skill.RUNECRAFT;
			case "wc":
				return Skill.WOODCUTTING;
			case "fm":
				return Skill.FIREMAKING;
			case "slay":
				return Skill.SLAYER;
			case "pray":
				return Skill.PRAYER;
			case "herb":
				return Skill.HERBLORE;
			case "con":
				return Skill.CONSTRUCTION;
			default:
				return null;
		}
	}

	private static String startHint(SageKnowledge.Entry quest)
	{
		String start = quest.field("start");
		return start == null ? "" : "To start: " + start;
	}

	private static String listSome(List<String> names, int max)
	{
		List<String> shown = names.subList(0, Math.min(max, names.size()));
		String text = String.join(", ", shown);
		return names.size() > max ? text + " and " + (names.size() - max) + " more" : text;
	}

	private static String coins(long amount)
	{
		return String.format("%,d", amount) + " coins";
	}
}
