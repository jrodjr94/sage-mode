package com.sagemode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.WorldType;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;

/**
 * Shows the player the way to a place.
 * <p>
 * If the Shortest Path plugin is installed, the Sage hands it the destination and it draws the best
 * route using the player's teleports, items, quests and skills. Otherwise the Sage falls back to the
 * game's own hint arrow and tells the player roughly how far and in which direction to go.
 * <p>
 * Shortest Path's cross-plugin messages: namespace "shortestpath", messages "path", "clear" and
 * "getTarget" (answered with "currentTarget").
 */
class SageNavigator
{
	private static final String SHORTEST_PATH = "shortestpath";
	private static final String PING_ID = "sagemode-ping";
	private static final int ARRIVED_DISTANCE = 3;

	/**
	 * Shortest Path settings switched off on free-to-play worlds, where members transport can't be used.
	 * Spell teleports, home teleport, boats and ships stay on. Shortest Path has no members check of its
	 * own, but most members spells need members quests, so free players rarely see them. Camelot
	 * Teleport (45 Magic, no quest) can still slip through.
	 */
	private static final String[] MEMBERS_ONLY_TRANSPORT = {
		"useAgilityShortcuts", "useCanoes", "useCharterShips", "useFairyRings", "useGnomeGliders",
		"useGrappleShortcuts", "useHotAirBalloons", "useMagicCarpets", "useMagicMushtrees", "useMinecarts",
		"useQuetzals", "useSeasonalTransports", "useSpiritTrees", "useTeleportationLevers",
		"useTeleportationMinigames", "useTeleportationPortals", "useWildernessObelisks",
		"usePoh", "usePohFairyRing", "usePohObelisk", "usePohSpiritTree", "useSailingMoves",
	};

	private final Random random = new Random();
	private final Client client;
	private final EventBus eventBus;
	private final ConfigManager configManager;

	private boolean shortestPathAvailable;
	private WorldPoint destination;
	private String destinationName;
	private boolean usingShortestPath;

	private String pick(String... options)
	{
		return options[random.nextInt(options.length)];
	}

	SageNavigator(Client client, EventBus eventBus, ConfigManager configManager)
	{
		this.client = client;
		this.eventBus = eventBus;
		this.configManager = configManager;
	}

	/**
	 * Shortest Path only counts banked items (like runes for a teleport spell) when its
	 * "teleportation items" setting includes the bank. Returns the value to use for the Sage's
	 * route, or null to leave the player's own setting alone.
	 */
	private String teleportItemsWithBank(boolean freeWorld)
	{
		if (freeWorld)
		{
			return "Inventory and Bank (perm)"; // no one-use tablets; most teleport items are members-only
		}
		String current = configManager.getConfiguration(SHORTEST_PATH, "useTeleportationItems");
		if (current == null || current.equals("INVENTORY_NON_CONSUMABLE"))
		{
			return "Inventory and Bank (perm)"; // Shortest Path's default, plus the bank
		}
		if (current.equals("NONE") || current.equals("INVENTORY"))
		{
			return "Inventory and Bank";
		}
		return null; // already includes the bank, or assumes everything is available
	}

	/** Asks Shortest Path to say hello, so we know whether it's installed and running. */
	void checkForShortestPath()
	{
		Map<String, Object> data = new HashMap<>();
		data.put("id", PING_ID);
		eventBus.post(new PluginMessage(SHORTEST_PATH, "getTarget", data));
	}

	void onPluginMessage(PluginMessage message)
	{
		if (SHORTEST_PATH.equals(message.getNamespace())
			&& "currentTarget".equals(message.getName())
			&& message.getData() != null
			&& PING_ID.equals(message.getData().get("id")))
		{
			shortestPathAvailable = true;
		}
	}

	boolean isGuiding()
	{
		return destination != null;
	}

	/** Starts guiding to the entry's nearest known spot. Returns what the Sage says. */
	String navigate(SageKnowledge.Entry entry)
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return pick("Let me get my bearings first. Ask me again in a moment.", "One moment, I'm still finding my feet.");
		}
		WorldPoint here = player.getWorldLocation();

		List<WorldPoint> points = new ArrayList<>();
		for (int[] p : entry.p)
		{
			if (p.length >= 2)
			{
				points.add(new WorldPoint(p[0], p[1], p.length > 2 ? p[2] : 0));
			}
		}
		if (points.isEmpty())
		{
			return pick("I know of " + entry.t + ", but my scrolls don't say where to find it on the map.",
				"My scrolls mention " + entry.t + ", but not where it lies, I'm afraid.");
		}

		stop(); // replace any earlier guidance
		WorldPoint nearest = nearest(points, here);
		destination = nearest;
		destinationName = entry.en && !"place".equals(entry.k) ? "the way in to " + entry.t : entry.t;

		checkForShortestPath();
		if (shortestPathAvailable)
		{
			// Start fresh, so no setting overrides from an earlier route carry over
			eventBus.post(new PluginMessage(SHORTEST_PATH, "clear"));

			Map<String, Object> data = new HashMap<>();
			data.put("target", points); // Shortest Path picks the quickest of these to reach
			boolean freeWorld = !client.getWorldType().contains(WorldType.MEMBERS);
			Map<String, Object> overrides = new HashMap<>();
			// Let routes start with a bank trip, e.g. to take out runes for a teleport
			overrides.put("includeBankPath", true);
			if (freeWorld)
			{
				for (String key : MEMBERS_ONLY_TRANSPORT)
				{
					overrides.put(key, false);
				}
			}
			String teleportItems = teleportItemsWithBank(freeWorld);
			if (teleportItems != null)
			{
				overrides.put("useTeleportationItems", teleportItems);
			}
			data.put("config", overrides);
			eventBus.post(new PluginMessage(SHORTEST_PATH, "path", data));
			usingShortestPath = true;
			String spots = points.size() > 1 ? " (the quickest of the " + points.size() + " spots I know)" : "";
			String f2p = freeWorld ? ", using only free-to-play routes" : "";
			if (entry.en && !"place".equals(entry.k))
			{
				return pick("No path leads right up to " + entry.t + ", so I've marked the way to the nearest entrance I know" + f2p + ".",
					entry.t + " waits somewhere my path can't follow, so I'll take you to the way in" + f2p + ".",
					"I can get you as far as the entrance for " + entry.t + f2p + ". Follow the path.")
					+ (entry.hint != null ? pick(" Before you go: ", " Mind this: ", " A word of advice: ") + entry.hint : "")
					+ " Say \"stop\" to clear the path.";
			}
			return pick("I've marked the way to " + entry.t + spots + f2p + ". Follow the path; say \"stop\" to clear it.",
				"Off you go! The path to " + entry.t + spots + " is marked" + f2p + ". Say \"stop\" if you change your mind.",
				"Follow the trail I've laid to " + entry.t + spots + f2p + ". Tell me \"stop\" to clear it.",
				"Right this way. Your route to " + entry.t + spots + " is ready" + f2p + ". Say \"stop\" to cancel.");
		}

		if ((here.getY() > 9000) != (nearest.getY() > 9000))
		{
			// Underground and surface coordinates don't line up, so an arrow would point the wrong way
			destination = null;
			destinationName = null;
			return entry.t + (nearest.getY() > 9000 ? " is underground" : " is up on the surface")
				+ pick(", and I can't point you straight there. With the Shortest Path plugin installed, I can draw the whole route.",
				", so my arrow would only confuse you. Install the Shortest Path plugin and I can map the full route.");
		}

		client.setHintArrow(nearest);
		usingShortestPath = false;
		String way = direction(here, nearest);
		return pick(entry.t + " lies " + way, entry.t + " is " + way + " of here", "Head " + way.replace("to the ", "") + " for " + entry.t,
			"Make your way " + way.replace("to the ", "") + " to reach " + entry.t)
			+ floorHint(here, nearest) + pick(". I've placed an arrow on your minimap. ", ". Follow the arrow on your minimap. ",
			". Look for my arrow on the minimap. ")
			+ pick("(With the Shortest Path plugin installed, I can draw the whole route, teleports included.)",
			"(Install Shortest Path and I can plot the full route, teleports and all.)");
	}

	/** Stops guiding. Returns what the Sage says, or null if he wasn't guiding. */
	String stop()
	{
		if (destination == null)
		{
			return null;
		}
		if (usingShortestPath)
		{
			eventBus.post(new PluginMessage(SHORTEST_PATH, "clear"));
		}
		else
		{
			client.clearHintArrow();
		}
		String name = destinationName;
		destination = null;
		destinationName = null;
		usingShortestPath = false;
		return pick("Very well, I'll stop guiding you to " + name + ".", "Path cleared. " + name + " can wait.",
			"Alright, no more directions to " + name + ".", "Consider it cancelled.");
	}

	/** Called every game tick. Returns an arrival message once, or null. */
	String checkArrival()
	{
		Player player = client.getLocalPlayer();
		if (destination == null || player == null)
		{
			return null;
		}
		WorldPoint here = player.getWorldLocation();
		if (here.getPlane() == destination.getPlane() && here.distanceTo2D(destination) <= ARRIVED_DISTANCE)
		{
			String name = destinationName;
			stop();
			return pick("You have arrived at " + name + ".", "Here we are: " + name + ".", "And that's " + name + ". Welcome!",
				"You made it to " + name + ".", name + ", as promised.");
		}
		return null;
	}

	private static WorldPoint nearest(List<WorldPoint> points, WorldPoint here)
	{
		WorldPoint best = points.get(0);
		int bestDistance = Integer.MAX_VALUE;
		for (WorldPoint p : points)
		{
			int distance = here.distanceTo2D(p) + (p.getPlane() == here.getPlane() ? 0 : 50);
			if (distance < bestDistance)
			{
				best = p;
				bestDistance = distance;
			}
		}
		return best;
	}

	/** "to the north-west", using compass directions (north is +y). */
	static String direction(WorldPoint from, WorldPoint to)
	{
		int dx = to.getX() - from.getX();
		int dy = to.getY() - from.getY();
		if (dx == 0 && dy == 0)
		{
			return "from here";
		}
		double angle = Math.toDegrees(Math.atan2(dy, dx)); // 0 = east, 90 = north
		String[] names = {"east", "north-east", "north", "north-west", "west", "south-west", "south", "south-east"};
		int index = (int) Math.round(((angle + 360) % 360) / 45) % 8;
		return "to the " + names[index];
	}

	private static String floorHint(WorldPoint from, WorldPoint to)
	{
		if (to.getPlane() > from.getPlane())
		{
			return ", upstairs";
		}
		if (to.getPlane() < from.getPlane())
		{
			return ", downstairs";
		}
		return "";
	}
}
