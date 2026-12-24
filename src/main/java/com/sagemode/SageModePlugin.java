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
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Collections;
import java.util.regex.Pattern;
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
import net.runelite.api.PlayerComposition;
import net.runelite.api.RuneLiteObject;
import net.runelite.api.Tile;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.MenuEntry;
import net.runelite.api.Perspective;
import net.runelite.client.game.chatbox.ChatboxTextMenuInput;
import net.runelite.api.widgets.WidgetModelType;
import net.runelite.api.KeyCode;
import net.runelite.api.kit.KitType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.OverlayMenuClicked;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.game.ItemManager;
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
		tags = {"wizard", "guide", "wiki", "npc"},
		internalName = "sage-mode"
)
public class SageModePlugin extends Plugin
{
	private static final String NAME = "<col=ffff00>Sage Aldric</col>";
	private static final int SEARCH_RADIUS = 4; // how far (in steps) to look for a free tile

	// The Ghostly set (item IDs from the OSRS Wiki)
	private static final int GHOSTLY_BOOTS = 6106;
	private static final int GHOSTLY_ROBE_TOP = 6107;
	private static final int GHOSTLY_ROBE_BOTTOM = 6108;
	private static final int GHOSTLY_HOOD = 6109;
	private static final int GHOSTLY_GLOVES = 6110;
	private static final int GHOSTLY_CLOAK = 6111;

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
	@Inject private ConfigManager configManager;
	@Inject private ItemManager itemManager;

	@Inject private Gson gson;
	@Inject private ScheduledExecutorService executor;

	private NavigationButton navButton;
	private volatile SageKnowledge knowledge;
	private volatile boolean knowledgeLoading;
	private final SageChat conversation = new SageChat();
	private SageNavigator navigator;
	private AccountTools accountTools;

	private SageLog questionLog;
	/** The latest question and answer, so it can be marked right or wrong, and the question before it. */
	private String lastQuestion;
	private String lastReply;
	private String questionBefore;
	private boolean logged; // the latest answer is already written down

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
			clientThread.invokeLater(SageModePlugin.this::toggleSage);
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

		navigator = new SageNavigator(client, eventBus, configManager);
		accountTools = new AccountTools(client, itemManager, () -> knowledge);
		conversation.setToolbox(accountTools);
		questionLog = new SageLog(gson, executor, this::getPluginDirectory);
		clientThread.invokeLater(navigator::checkForShortestPath);

		knowledgeLoading = true;
		executor.submit(this::loadKnowledge); // read the wiki file off the client thread
		executor.submit(this::loadLanguage);
		executor.submit(this::loadSkills);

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
		clientThread.invoke(() -> navigator.stop());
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

	/** Loads skills.json: one block of facts per skill. */
	private void loadSkills()
	{
		try (InputStream raw = SageModePlugin.class.getResourceAsStream("skills.json"))
		{
			if (raw != null)
			{
				try (Reader reader = new InputStreamReader(raw, StandardCharsets.UTF_8))
				{
					conversation.setSkills(gson.fromJson(reader, SageSkills.Sheet.class));
				}
			}
		}
		catch (Exception ex)
		{
			log.warn("Sage Mode couldn't load its skill sheet", ex);
		}
	}

	/** Loads language.bin.gz and synonyms.json.gz, built by tools/language-builder. Optional. */
	private void loadLanguage()
	{
		try (InputStream raw = SageModePlugin.class.getResourceAsStream("language.bin.gz"))
		{
			if (raw == null)
			{
				log.debug("No language file bundled; run tools/language-builder to create one");
				return;
			}
			Map<String, List<String>> synonyms = Collections.emptyMap();
			try (InputStream syn = SageModePlugin.class.getResourceAsStream("synonyms.json.gz"))
			{
				if (syn != null)
				{
					try (Reader reader = new InputStreamReader(new GZIPInputStream(syn), StandardCharsets.UTF_8))
					{
						SynonymFile file = gson.fromJson(reader, SynonymFile.class);
						if (file != null && file.synonyms != null)
						{
							synonyms = file.synonyms;
						}
					}
				}
			}
			LanguageModel language = LanguageModel.read(new GZIPInputStream(raw), synonyms);
			conversation.setMeaning(new SageMeaning(language));
			log.debug("Sage Mode loaded {} word meanings and {} synonym lists", language.size(), synonyms.size());
		}
		catch (Exception ex)
		{
			log.warn("Sage Mode couldn't load its language file", ex);
		}
	}

	private static class SynonymFile
	{
		Map<String, List<String>> synonyms;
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
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		accountTools.onContainerChanged(event.getContainerId(), event.getItemContainer());
	}

	@Subscribe
	public void onPluginMessage(PluginMessage message)
	{
		navigator.onPluginMessage(message);
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		String arrived = navigator.checkArrival();
		if (arrived != null)
		{
			chat(NAME + ": " + arrived);
		}

		leaveIfPlayerWalkedAway();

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
			conversation.reset();
			forgetQuestion();
			accountTools.reset();
			navigator.stop();
			hiddenBySetting = false;
			spawnPending = config.spawnOnLogin();
		}
		else if (event.getGameState() == GameState.LOGGED_IN)
		{
			navigator.checkForShortestPath();
		}
		if (event.getGameState() == GameState.LOGGED_IN && sageWorld != null)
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
						chat(Say.pick("Sage Aldric vanishes in a puff of smoke.", "With a swirl of his robes, Sage Aldric is gone.",
						"Sage Aldric bows and fades from view.", "Poof! Sage Aldric disappears."));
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
		else if ("npcModelId".equals(event.getKey()) || "appearance".equals(event.getKey()))
		{
			// Swap his appearance in place if he's standing beside you
			clientThread.invoke(() ->
			{
				if (sage == null)
				{
					return;
				}
				Model model = buildSageModel();
				if (model == null)
				{
					chat(Say.pick("Sage Aldric couldn't take that form. He keeps his current look.", "That form escapes him. Sage Aldric stays as he is."));
					return;
				}
				sage.setModel(model);
			});
		}
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		if (!event.getCommand().equalsIgnoreCase("sage"))
		{
			return;
		}
		String[] words = event.getArguments();
		if (words == null || words.length == 0)
		{
			summonAndTalk(); // plain ::sage opens the question prompt
			return;
		}

		// ::sage where is hans -> ask straight away, no prompt
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		hiddenBySetting = false;
		if (config.showNpc() && (sage == null || !sage.isActive()))
		{
			summon();
		}
		String question = String.join(" ", words);
		chat("You: " + escapeTags(question));
		reply(question);
	}

	// ---------- Summoning ----------

	/** Sage Aldric vanishes once the player walks too far from him (or changes floor). */
	private void leaveIfPlayerWalkedAway()
	{
		int limit = config.despawnDistance();
		Player player = client.getLocalPlayer();
		if (limit <= 0 || sage == null || sageWorld == null || player == null)
		{
			return;
		}
		WorldPoint here = player.getWorldLocation();
		boolean tooFar = here.getPlane() != sageWorld.getPlane() || here.distanceTo2D(sageWorld) > limit;
		if (tooFar)
		{
			hiddenBySetting = false;
			despawn();
			if (chatboxPanelManager.getCurrentInput() instanceof SageDialogue)
			{
				chatboxPanelManager.close();
			}
			chat(Say.pick("Sage Aldric fades away as you walk off. Click the button to call him back.",
				"You wander off, and Sage Aldric drifts away. Summon him again any time.",
				"Sage Aldric waves goodbye as you leave. Click the button to bring him back.",
				"Out of earshot! Sage Aldric fades away until you call him again."));
		}
	}

	/** The floating button: summons the Sage if he's away, dismisses him if he's here. */
	private void toggleSage()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		if (config.showNpc() && sage != null && sage.isActive())
		{
			hiddenBySetting = false;
			despawn();
			chatboxPanelManager.close();
			chat(Say.pick("Sage Aldric vanishes in a puff of smoke.", "With a swirl of his robes, Sage Aldric is gone.",
						"Sage Aldric bows and fades from view.", "Poof! Sage Aldric disappears."));
			return;
		}
		summonAndTalk();
	}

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
		talk();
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
			Model model = buildSageModel();
			if (model == null)
			{
				chat(Say.pick("Sage Aldric could not appear. Check his Appearance in the plugin settings.", "Something blocked the summoning. Check Sage Aldric's Appearance setting."));
				return;
			}
			sage = client.createRuneLiteObject();
			sage.setModel(model);
		}

		sageWorld = spot;
		placeSage();

		if (firstAppearance)
		{
			chat(Say.pick("Sage Aldric appears beside you.", "With a crackle of magic, Sage Aldric arrives.",
				"Sage Aldric steps out of thin air beside you.", "Poof! Sage Aldric is here.",
				"Sage Aldric materialises, scrolls in hand."));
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
		// Never spawn further away than the distance at which he leaves again
		int leaveAt = config.despawnDistance();
		int searchRadius = leaveAt > 0 ? Math.min(SEARCH_RADIUS, leaveAt) : SEARCH_RADIUS;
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
				if (steps + 1 > searchRadius)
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
		sage.setOrientation(facePlayer());
		sage.setActive(true);
	}

	/** Turns the Sage toward the player. Orientation: 0 south, 512 west, 1024 north, 1536 east. */
	private int facePlayer()
	{
		Player player = client.getLocalPlayer();
		if (player == null || sageWorld == null)
		{
			return 0;
		}
		WorldPoint p = player.getWorldLocation();
		int dx = p.getX() - sageWorld.getX();
		int dy = p.getY() - sageWorld.getY();
		if (Math.abs(dx) >= Math.abs(dy))
		{
			return dx > 0 ? 1536 : 512;
		}
		return dy > 0 ? 1024 : 0;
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

	private Model buildSageModel()
	{
		if (config.appearance() == SageModeConfig.Appearance.GHOSTLY_TWIN)
		{
			Player player = client.getLocalPlayer();
			return player == null ? null : buildGhostlyTwin(player);
		}
		return buildNpcModel(config.npcModelId());
	}

	/**
	 * Builds a copy of the player's character (body, skin, hair) wearing the full Ghostly set.
	 * It swaps the gear on the player's appearance for a moment, takes the model, then puts the
	 * real gear straight back. This happens only in your client; nothing is sent to the game.
	 */
	private Model buildGhostlyTwin(Player player)
	{
		PlayerComposition look = player.getPlayerComposition();
		if (look == null)
		{
			return null;
		}
		int[] gear = look.getEquipmentIds();
		int[] saved = gear.clone();
		int offset = itemOffset(look, gear);
		try
		{
			gear[KitType.HEAD.getIndex()] = GHOSTLY_HOOD + offset;
			gear[KitType.TORSO.getIndex()] = GHOSTLY_ROBE_TOP + offset;
			gear[KitType.LEGS.getIndex()] = GHOSTLY_ROBE_BOTTOM + offset;
			gear[KitType.HANDS.getIndex()] = GHOSTLY_GLOVES + offset;
			gear[KitType.BOOTS.getIndex()] = GHOSTLY_BOOTS + offset;
			gear[KitType.CAPE.getIndex()] = GHOSTLY_CLOAK + offset;
			gear[KitType.WEAPON.getIndex()] = 0;
			gear[KitType.SHIELD.getIndex()] = 0;
			gear[KitType.AMULET.getIndex()] = 0;
			look.setHash();
			return player.getModel();
		}
		finally
		{
			System.arraycopy(saved, 0, gear, 0, gear.length);
			look.setHash();
		}
	}

	/**
	 * The appearance array stores worn items as (item ID + offset). Work the offset out from
	 * something the player is wearing, so it keeps working if the game changes it.
	 */
	private static int itemOffset(PlayerComposition look, int[] gear)
	{
		for (KitType slot : KitType.values())
		{
			int item = look.getEquipmentId(slot);
			int raw = gear[slot.getIndex()];
			if (item > 0 && raw > item)
			{
				return raw - item;
			}
		}
		return 2048; // the current offset, used if the player is wearing nothing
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
		boolean onHisTile = tile != null && tile.getWorldLocation().equals(sageWorld);
		if (!onHisTile && !mouseOverSage())
		{
			return;
		}

		// The chosen left-click (or shift-click) option is added last, so it sits on top
		SageModeConfig.ClickOption top = topOption();
		for (SageModeConfig.ClickOption option : new SageModeConfig.ClickOption[]{
			SageModeConfig.ClickOption.DISMISS, SageModeConfig.ClickOption.EXAMINE, SageModeConfig.ClickOption.TALK})
		{
			if (option != top)
			{
				addMenuOption(option);
			}
		}
		addMenuOption(top);
	}

	private SageModeConfig.ClickOption topOption()
	{
		return client.isKeyPressed(KeyCode.KC_SHIFT) ? config.shiftClickOption() : config.leftClickOption();
	}

	/**
	 * True when the mouse is over the Sage's body, not just his tile: the game only reports the tile
	 * under the cursor, and his head and robes stand over the tiles behind him.
	 */
	private boolean mouseOverSage()
	{
		if (sage == null || !sage.isActive() || sageWorld == null)
		{
			return false;
		}
		net.runelite.api.Point mouse = client.getMouseCanvasPosition();
		LocalPoint local = LocalPoint.fromWorld(client, sageWorld);
		if (mouse == null || local == null)
		{
			return false;
		}
		Polygon ground = Perspective.getCanvasTilePoly(client, local);
		Model model = sage.getModel();
		int height = model != null ? model.getModelHeight() : 200;
		net.runelite.api.Point top = Perspective.localToCanvas(client, local, sageWorld.getPlane(), height);
		if (ground == null || top == null)
		{
			return false;
		}
		Rectangle feet = ground.getBounds();
		int width = Math.max(12, feet.width * 2 / 3);
		Rectangle body = new Rectangle(feet.x + (feet.width - width) / 2, Math.min(top.getY(), feet.y), width,
			feet.y + feet.height - Math.min(top.getY(), feet.y));
		return body.contains(mouse.getX(), mouse.getY());
	}

	/** Keeps the chosen left-click option on top, even when other things share the spot under the mouse. */
	@Subscribe
	public void onPostMenuSort(PostMenuSort event)
	{
		if (client.isMenuOpen() || sage == null || !sage.isActive())
		{
			return;
		}
		MenuEntry[] entries = client.getMenuEntries();
		String wanted = topOption().toString();
		for (int i = entries.length - 1; i >= 0; i--)
		{
			if (NAME.equals(entries[i].getTarget()) && wanted.equals(entries[i].getOption()))
			{
				if (i != entries.length - 1)
				{
					MenuEntry chosen = entries[i];
					System.arraycopy(entries, i + 1, entries, i, entries.length - 1 - i);
					entries[entries.length - 1] = chosen;
					client.setMenuEntries(entries);
				}
				return;
			}
		}
	}

	private void addMenuOption(SageModeConfig.ClickOption option)
	{
		client.createMenuEntry(-1)
				.setOption(option.toString())
				.setTarget(NAME)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> {
					switch (option)
					{
						case DISMISS:
							despawn();
							chatboxPanelManager.close();
							chat(Say.pick("Sage Aldric vanishes in a puff of smoke.", "With a swirl of his robes, Sage Aldric is gone.",
								"Sage Aldric bows and fades from view.", "Poof! Sage Aldric disappears."));
							break;
						case EXAMINE:
							chat(examineText());
							break;
						default:
							talk();
					}
				});
	}

	// ---------- Conversation ----------

	private static final Pattern NOT_WHAT_I_MEANT = Pattern.compile("(?:no )?(?:thats|that is|thats) not what i (?:meant|asked|said)|(?:thats )?(?:the )?wrong(?: answer)?|not what i (?:meant|asked)");

	/** Starts a conversation: the NPC-style dialogue, or just the question prompt if that's turned off. */
	private void talk()
	{
		if (config.useDialogue())
		{
			startDialogue();
		}
		else
		{
			openPrompt();
		}
	}

	// ---------- NPC-style dialogue ----------

	private SageDialogue.Speaker sageSpeaker()
	{
		return config.appearance() == SageModeConfig.Appearance.GHOSTLY_TWIN
			? new SageDialogue.Speaker(NAME, WidgetModelType.LOCAL_PLAYER_CHATHEAD, -1, true)
			: new SageDialogue.Speaker(NAME, WidgetModelType.NPC_CHATHEAD, config.npcModelId(), true);
	}

	/** Sage Aldric says something, a page at a time, then {@code after} runs (on the client thread). */
	private void sageSays(String text, Runnable after)
	{
		chatboxPanelManager.openInput(new SageDialogue(chatboxPanelManager, sageSpeaker(), escapeTags(text),
			() -> clientThread.invokeLater(after)));
	}

	private void startDialogue()
	{
		String name = accountTools == null ? null : accountTools.playerName();
		String you = name == null || name.isEmpty() ? "traveller" : name;
		sageSays(Say.pick(
			"Greetings, traveller! What brings you to an old sage today?",
			"Ah, " + you + "! Good to see you. How can I help?",
			"Well met, " + you + ". My scrolls are at your service.",
			"Hello there! Ask me anything about Gielinor, I've read nearly every scroll in it.",
			"Greetings, " + you + ". Seeking wisdom, gold, or a good fight?",
			"Ah, a visitor! Sit, sit. What would you like to know?"), this::showOptions);
	}

	private void showOptions()
	{
		ChatboxTextMenuInput menu = chatboxPanelManager.openTextMenuInput("Select an option");
		if (conversation.hasSuggestions())
		{
			menu.option("Show me the way.", () -> clientThread.invokeLater(() -> answerInDialogue("take me there")));
		}
		else
		{
			menu.option("I need help.", () -> clientThread.invokeLater(() -> answerInDialogue("help")));
		}
		menu.option("Money makers?", () -> clientThread.invokeLater(() -> answerInDialogue("how do i make money")))
			.option("What should I kill?", () -> clientThread.invokeLater(() -> answerInDialogue("what should i kill")))
			.option("I have a question...", () -> clientThread.invokeLater(this::askInDialogue))
			.option("Goodbye.", () -> clientThread.invokeLater(this::sayGoodbye))
			.build();
	}

	private void sayGoodbye()
	{
		sageSays(Say.pick(
			"Farewell, traveller. Safe journeys!", "Go well, and mind the Wilderness.",
			"Until next time. My scrolls aren't going anywhere.", "Good luck out there, adventurer!",
			"Off you go then. Call me whenever you need me."), chatboxPanelManager::close);
	}

	private void askInDialogue()
	{
		chatboxPanelManager.openTextInput("Ask Sage Aldric:")
				.onDone((Consumer<String>) question -> clientThread.invokeLater(() -> {
					if (question == null || question.trim().isEmpty())
					{
						showOptions();
					}
					else
					{
						answerInDialogue(question);
					}
				}))
				.build();
	}

	private void answerInDialogue(String question)
	{
		sageSays(answerTo(question), this::showFeedback);
	}

	/** After an answer: was that right? Both choices go in the question log, if it's on. */
	private void showFeedback()
	{
		if (lastQuestion == null || !config.questionLog())
		{
			showOptions();
			return;
		}
		ChatboxTextMenuInput menu = chatboxPanelManager.openTextMenuInput("Select an option")
			.option("Thanks!", () -> clientThread.invokeLater(() ->
			{
				record(SageLog.Verdict.GOOD, null);
				showOptions();
			}))
			.option("That's not what I meant.", () -> clientThread.invokeLater(this::askWhatTheyMeant));
		if (conversation.hasSuggestions())
		{
			menu.option("Show me the way.", () -> clientThread.invokeLater(() -> answerInDialogue("take me there")));
		}
		menu.option("I have another question...", () -> clientThread.invokeLater(this::askInDialogue))
			.option("Goodbye.", () -> clientThread.invokeLater(this::sayGoodbye))
			.build();
	}

	/** Lets the player put it another way. The wrong answer is logged with their new wording, or without if they'd rather not. */
	private void askWhatTheyMeant()
	{
		record(SageLog.Verdict.WRONG, null);
		chatboxPanelManager.openTextInput("Sorry! What did you mean? (Leave it empty to skip)")
			.onDone((Consumer<String>) again -> clientThread.invokeLater(() ->
			{
				if (again == null || again.trim().isEmpty())
				{
					showOptions();
					return;
				}
				logged = false;
				record(SageLog.Verdict.WRONG, again.trim());
				answerInDialogue(again);
			}))
			.build();
	}

	/** Writes the latest question and answer to the log, once. */
	private void record(SageLog.Verdict verdict, String meant)
	{
		if (lastQuestion == null || logged || !config.questionLog())
		{
			return;
		}
		logged = true;
		questionLog.add(verdict, lastQuestion, lastReply, meant, questionBefore, accountTools.playerName());
	}

	private void forgetQuestion()
	{
		lastQuestion = null;
		lastReply = null;
		questionBefore = null;
	}

	// ---------- Typed questions ----------

	private void openPrompt()
	{
		chatboxPanelManager.openTextInput("Ask Sage Aldric:")
				.onDone((Consumer<String>) question -> clientThread.invokeLater(() -> reply(question)))
				.build();
	}

	private void reply(String question)
	{
		chat(NAME + ": " + escapeTags(answerTo(question)));
	}

	/** The Sage's answer to a question, starting or stopping navigation when asked. */
	private String answerTo(String question)
	{
		// Typed instead of clicked: "that's not what i meant" is about the answer before
		if (NOT_WHAT_I_MEANT.matcher(question.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", "").trim()).matches())
		{
			record(SageLog.Verdict.WRONG, null);
		}
		SageChat.Reply reply = conversation.respond(question, knowledge, knowledgeLoading);
		String answer = reply.text;
		if (reply.navigate != null)
		{
			answer = navigator.navigate(reply.navigate);
		}
		else if (reply.stopNavigation)
		{
			String stopped = navigator.stop();
			answer = stopped != null ? stopped : Say.pick("I'm not guiding you anywhere right now.", "There's no path to clear, traveller.", "We weren't headed anywhere!");
		}
		questionBefore = lastQuestion;
		lastQuestion = question;
		lastReply = answer;
		logged = false;
		if (conversation.wasStumped())
		{
			record(SageLog.Verdict.STUMPED, null);
		}
		return answer;
	}

	private String examineText()
	{
		SageKnowledge wiki = knowledge;
		if (wiki == null)
		{
			return Say.pick("A wise old wizard. He seems to know a lot about the world.", "A learned wizard with a beard full of secrets.");
		}
		return Say.pick("A wise old wizard. His ", "A scholarly wizard carrying ", "A well-read wizard. He keeps ")
			+ String.format("%,d", wiki.size()) + " scrolls from the " + wiki.source()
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
}
