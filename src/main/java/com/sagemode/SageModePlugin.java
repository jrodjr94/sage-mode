package com.sagemode;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Rectangle;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.event.MouseEvent;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.Tile;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.OverlayMenuClicked;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.input.KeyManager;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import net.runelite.client.util.HotkeyListener;

@Slf4j
@PluginDescriptor(
		name = "Sage Mode",
		description = "A client-side wizard who answers your questions about Gielinor",
		tags = {"wizard", "guide", "wiki", "npc"}
)
public class SageModePlugin extends Plugin
{
	private static final String NAME = "<col=ffff00>Sage Aldric</col>";
	private static final int SEARCH_RADIUS = 4; // how far (in steps) to look for a free tile

	@Inject private Client client;
	@Inject private ClientThread clientThread;
	@Inject private SageModeConfig config;
	@Inject private ChatboxPanelManager chatboxPanelManager;
	@Inject private OverlayManager overlayManager;
	@Inject private MouseManager mouseManager;
	@Inject private KeyManager keyManager;
	@Inject private SageButtonOverlay buttonOverlay;
	@Inject private ClientToolbar clientToolbar;
	@Inject private EventBus eventBus;

	@Inject private Gson gson;
	@Inject private ScheduledExecutorService executor;

	private NavigationButton navButton;
	private volatile SageKnowledge knowledge;
	private volatile boolean knowledgeLoading;

	private RuneLiteObject sage;
	private WorldPoint sageWorld;
	private boolean spawnPending;
	private boolean hiddenBySetting; // true while the "Show the wizard NPC" setting is what hid him

	// ---------- Floating button: click to summon and talk ----------

	private final MouseAdapter buttonMouse = new MouseAdapter()
	{
		@Override
		public MouseEvent mousePressed(MouseEvent e)
		{
			// Holding Alt lets RuneLite drag the button around, so don't interfere
			if (e.isAltDown() || !overButton(e))
			{
				return e;
			}
			// Only left-click is ours. Right-click passes through so RuneLite can show "Configure Sage Mode".
			if (e.getButton() != MouseEvent.BUTTON1)
			{
				return e;
			}
			clientThread.invokeLater(SageModePlugin.this::summonAndTalk);
			e.consume(); // stop the click from also walking your character
			return e;
		}

		@Override
		public MouseEvent mouseMoved(MouseEvent e)
		{
			buttonOverlay.setHovered(overButton(e));
			return e;
		}
	};

	private boolean overButton(MouseEvent e)
	{
		Rectangle bounds = buttonOverlay.getBounds();
		return buttonOverlay.isShowing() && bounds != null && bounds.contains(e.getPoint());
	}

	// ---------- Hotkey ----------

	private final HotkeyListener hotkeyListener = new HotkeyListener(() -> config.hotkey())
	{
		@Override
		public void hotkeyPressed()
		{
			clientThread.invokeLater(SageModePlugin.this::summonAndTalk);
		}
	};

	// ---------- Lifecycle ----------

	@Override
	protected void startUp()
	{
		overlayManager.add(buttonOverlay);
		mouseManager.registerMouseListener(buttonMouse);
		keyManager.registerKeyListener(hotkeyListener);
		spawnPending = config.spawnOnLogin();

		knowledgeLoading = true;
		executor.submit(this::loadKnowledge); // read the wiki file off the client thread

		SageModePanel panel = new SageModePanel(
			() -> clientThread.invokeLater(this::summonAndTalk),
			this::openSettings);
		navButton = NavigationButton.builder()
			.tooltip("Sage Mode")
			.icon(createSidebarIcon())
			.priority(10)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(buttonOverlay);
		mouseManager.unregisterMouseListener(buttonMouse);
		keyManager.unregisterKeyListener(hotkeyListener);
		clientToolbar.removeNavigation(navButton);
		navButton = null;
		knowledge = null;
		clientThread.invoke(this::despawn);
	}

	// ---------- Wiki knowledge ----------

	/** Loads knowledge.json.gz, built from the OSRS Wiki by tools/wiki-builder. */
	private void loadKnowledge()
	{
		try (InputStream raw = SageModePlugin.class.getResourceAsStream("knowledge.json.gz"))
		{
			if (raw == null)
			{
				log.debug("No knowledge file bundled; run tools/wiki-builder to create one");
				return;
			}
			try (Reader reader = new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8))
			{
				SageKnowledge loaded = new SageKnowledge(gson.fromJson(reader, SageKnowledge.Data.class));
				knowledge = loaded;
				log.debug("Sage Mode loaded {} wiki entries", loaded.size());
			}
		}
		catch (Exception ex)
		{
			log.warn("Sage Mode couldn't load its knowledge file", ex);
		}
		finally
		{
			knowledgeLoading = false;
		}
	}

	// ---------- Sidebar ----------

	/** Opens the Sage Mode page in RuneLite's settings, the same way an overlay's "Configure" option does. */
	private void openSettings()
	{
		OverlayMenuEntry configure = new OverlayMenuEntry(
			MenuAction.RUNELITE_OVERLAY_CONFIG, OverlayManager.OPTION_CONFIGURE, "Sage Mode");
		eventBus.post(new OverlayMenuClicked(configure, buttonOverlay));
	}

	/** Draws the 16x16 wizard-hat icon for the sidebar, so the plugin needs no image file. */
	private static BufferedImage createSidebarIcon()
	{
		BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = icon.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		Polygon hat = new Polygon(new int[]{2, 14, 9, 12, 7}, new int[]{12, 12, 4, 1, 5}, 5);
		g.setColor(new Color(84, 64, 186));
		g.fillPolygon(hat);
		g.setColor(Color.BLACK);
		g.setStroke(new BasicStroke(1f));
		g.drawPolygon(hat);
		g.setColor(new Color(216, 178, 58));
		g.fillRect(1, 12, 14, 3);
		g.setColor(new Color(255, 234, 0));
		g.fillRect(7, 8, 2, 2);
		g.dispose();
		return icon;
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (spawnPending && client.getLocalPlayer() != null)
		{
			spawnPending = false;
			if (config.showNpc())
			{
				summon();
			}
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			despawn();
			hiddenBySetting = false;
			spawnPending = config.spawnOnLogin();
		}
		else if (event.getGameState() == GameState.LOGGED_IN && sageWorld != null)
		{
			// The scene reloads when you move to a new area, so re-place him
			clientThread.invokeLater(this::placeSage);
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!SageModeConfig.GROUP.equals(event.getGroup()))
		{
			return;
		}

		if ("showNpc".equals(event.getKey()))
		{
			clientThread.invoke(() ->
			{
				if (!config.showNpc())
				{
					// Turning the NPC off makes him leave right away
					if (sage != null && sage.isActive())
					{
						despawn();
						hiddenBySetting = true;
						chat("Sage Aldric vanishes in a puff of smoke.");
					}
				}
				else if (hiddenBySetting && client.getGameState() == GameState.LOGGED_IN)
				{
					// Turning it back on brings him back if the setting is what hid him
					hiddenBySetting = false;
					summon();
				}
			});
		}
		else if ("npcModelId".equals(event.getKey()))
		{
			// Swap his appearance in place if he's standing beside you
			clientThread.invoke(() ->
			{
				if (sage == null)
				{
					return;
				}
				Model model = buildNpcModel(config.npcModelId());
				if (model == null)
				{
					chat("No NPC has that ID. Sage Aldric keeps his current look.");
					return;
				}
				sage.setModel(model);
			});
		}
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		if (event.getCommand().equalsIgnoreCase("sage"))
		{
			summonAndTalk();
		}
	}

	// ---------- Summoning ----------

	private void summonAndTalk()
	{
		hiddenBySetting = false;
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		if (config.showNpc())
		{
			summon();
		}
		else
		{
			despawn();
		}
		openPrompt();
	}

	private void summon()
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return;
		}

		WorldPoint spot = findFreeTile(player);
		if (spot == null)
		{
			chat(NAME + ": There's no room for me here. I'll speak from afar.");
			despawn();
			return;
		}

		boolean firstAppearance = sage == null || !sage.isActive();

		if (sage == null)
		{
			Model model = buildNpcModel(config.npcModelId());
			if (model == null)
			{
				chat("Sage Aldric could not appear. Check the NPC ID in the plugin settings.");
				return;
			}
			sage = client.createRuneLiteObject();
			sage.setModel(model);
		}

		sageWorld = spot;
		placeSage();

		if (firstAppearance)
		{
			chat("Sage Aldric appears beside you.");
		}
	}

	/**
	 * Walks outward from the player, the way a character could actually move,
	 * and returns the nearest open tile (never the player's own tile).
	 * Tiles with counters, tables, walls or other blocking objects are skipped.
	 */
	private WorldPoint findFreeTile(Player player)
	{
		CollisionData[] maps = client.getCollisionMaps();
		LocalPoint start = player.getLocalLocation();
		if (maps == null || start == null)
		{
			return null;
		}

		int plane = client.getPlane();
		int[][] flags = maps[plane].getFlags();
		int size = flags.length;
		int sx = start.getSceneX();
		int sy = start.getSceneY();

		// {dx, dy, wall flag on the CURRENT tile that blocks moving that way}
		int[][] directions = {
				{1, 0, CollisionDataFlag.BLOCK_MOVEMENT_EAST},
				{-1, 0, CollisionDataFlag.BLOCK_MOVEMENT_WEST},
				{0, 1, CollisionDataFlag.BLOCK_MOVEMENT_NORTH},
				{0, -1, CollisionDataFlag.BLOCK_MOVEMENT_SOUTH},
		};

		boolean[][] seen = new boolean[size][size];
		ArrayDeque<int[]> queue = new ArrayDeque<>();
		queue.add(new int[]{sx, sy, 0});
		seen[sx][sy] = true;

		while (!queue.isEmpty())
		{
			int[] cur = queue.poll();
			int x = cur[0];
			int y = cur[1];
			int steps = cur[2];

			if (steps > 0)
			{
				return WorldPoint.fromScene(client, x, y, plane);
			}

			for (int[] d : directions)
			{
				int nx = x + d[0];
				int ny = y + d[1];
				if (nx < 0 || ny < 0 || nx >= size || ny >= size || seen[nx][ny])
				{
					continue;
				}
				if ((flags[x][y] & d[2]) != 0) // wall in the way
				{
					continue;
				}
				if ((flags[nx][ny] & CollisionDataFlag.BLOCK_MOVEMENT_FULL) != 0) // tile is blocked
				{
					continue;
				}
				if (steps + 1 > SEARCH_RADIUS)
				{
					continue;
				}
				seen[nx][ny] = true;
				queue.add(new int[]{nx, ny, steps + 1});
			}
		}
		return null;
	}

	private void placeSage()
	{
		if (sage == null || sageWorld == null)
		{
			return;
		}
		LocalPoint local = LocalPoint.fromWorld(client, sageWorld);
		if (local == null)
		{
			sage.setActive(false); // outside the loaded area
			return;
		}
		sage.setLocation(local, sageWorld.getPlane());
		sage.setActive(true);
	}

	private void despawn()
	{
		if (sage != null)
		{
			sage.setActive(false);
			sage = null;
		}
		sageWorld = null;
	}

	/** Builds a model from an NPC's appearance (its model parts merged together). */
	private Model buildNpcModel(int npcId)
	{
		NPCComposition npc = client.getNpcDefinition(npcId);
		if (npc == null || npc.getModels() == null)
		{
			return null;
		}
		int[] ids = npc.getModels();
		ModelData[] parts = new ModelData[ids.length];
		for (int i = 0; i < ids.length; i++)
		{
			parts[i] = client.loadModelData(ids[i]);
			if (parts[i] == null)
			{
				return null;
			}
		}
		ModelData merged = client.mergeModels(parts).cloneColors();

		// Apply the NPC's own colours, so he looks like the original instead of the plain base model
		short[] find = npc.getColorToReplace();
		short[] replace = npc.getColorToReplaceWith();
		if (find != null && replace != null)
		{
			for (int i = 0; i < find.length && i < replace.length; i++)
			{
				merged.recolor(find[i], replace[i]);
			}
		}

		return merged.light(64, 850, -30, -50, -30);
	}

	// ---------- Right-click menu on the wizard's tile ----------

	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (sage == null || !sage.isActive() || event.getMenuEntry().getType() != MenuAction.WALK)
		{
			return;
		}
		Tile tile = client.getSelectedSceneTile();
		if (tile == null || !tile.getWorldLocation().equals(sageWorld))
		{
			return;
		}

		client.createMenuEntry(-1)
				.setOption("Dismiss")
				.setTarget(NAME)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> {
					despawn();
					chat("Sage Aldric vanishes in a puff of smoke.");
				});

		client.createMenuEntry(-1)
				.setOption("Examine")
				.setTarget(NAME)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> chat(examineText()));

		// Added last, so it becomes the left-click option
		client.createMenuEntry(-1)
				.setOption("Talk-to")
				.setTarget(NAME)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> openPrompt());
	}

	// ---------- Conversation ----------

	private void openPrompt()
	{
		chatboxPanelManager.openTextInput("Ask Sage Aldric:")
				.onDone((Consumer<String>) question -> clientThread.invokeLater(() -> reply(question)))
				.build();
	}

	private void reply(String question)
	{
		if (question == null || question.trim().isEmpty())
		{
			chat(NAME + ": Speak up, adventurer!");
			return;
		}

		String answer = null;
		SageKnowledge wiki = knowledge;
		if (StarterKnowledge.isGreeting(question))
		{
			answer = StarterKnowledge.answer(question);
		}
		else if (wiki != null)
		{
			answer = wiki.answer(question);
		}
		else if (knowledgeLoading)
		{
			answer = "One moment, I'm still unrolling my scrolls. Ask me again shortly.";
		}

		if (answer == null)
		{
			answer = StarterKnowledge.answer(question); // small built-in list, then "I don't know"
		}
		chat(NAME + ": " + escapeTags(answer));
	}

	private String examineText()
	{
		SageKnowledge wiki = knowledge;
		if (wiki == null)
		{
			return "A wise old wizard. He seems to know a lot about the world.";
		}
		return "A wise old wizard. His " + wiki.size() + " scrolls come from the " + wiki.source()
			+ " (CC BY-NC-SA 3.0).";
	}

	/** Wiki text could contain < or >, which the chatbox would treat as formatting tags. */
	private static String escapeTags(String text)
	{
		return text.replace("<", "<lt>").replace(">", "<gt>");
	}

	private void chat(String message)
	{
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", message, null);
	}

	@Provides
	SageModeConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SageModeConfig.class);
	}

	// ---------- Tiny starter knowledge (replaced by wiki data later) ----------

	static final class StarterKnowledge
	{
		private static final String[][] ENTRIES = {
				{"hans", "Hans wanders the courtyard around Lumbridge Castle. Ask him how long you've been playing."},
				{"cook", "Cook's Assistant: bring the Lumbridge Castle cook an egg, a bucket of milk and a pot of flour."},
				{"whip", "The abyssal whip drops from abyssal demons (85 Slayer) and needs 70 Attack to wield."},
				{"dragon bone", "Dragon bones drop from nearly every adult dragon and give 72 Prayer XP when buried."},
				{"grand exchange", "The Grand Exchange stands in north-west Varrock."},
				{"bond", "An Old School bond grants membership. You can buy one on the Grand Exchange with coins."},
				{"zamorak", "Zamorak, god of chaos, once served Zaros and betrayed him with the Staff of Armadyl."},
				{"99", "Level 99 takes 13,034,431 experience. You can keep earning up to 200 million."},
		};

		static boolean isGreeting(String question)
		{
			return question.toLowerCase().trim().matches("(hi|hello|hey|yo|sup|greetings)\\b.*");
		}

		static String answer(String question)
		{
			String q = question.toLowerCase();
			if (isGreeting(question))
			{
				return "Greetings, traveller! Ask me of places, folk, items or quests.";
			}
			for (String[] entry : ENTRIES)
			{
				if (q.contains(entry[0]))
				{
					return entry[1];
				}
			}
			return "Hmm, that is not written in any scroll I carry... yet.";
		}
	}
}
