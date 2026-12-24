package com.sagemode;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.Range;

@ConfigGroup(SageModeConfig.GROUP)
public interface SageModeConfig extends Config
{
	String GROUP = "sagemode";

	@ConfigItem(
			keyName = "showButton",
			name = "Show floating button",
			description = "A wizard button on the game screen that summons Sage Aldric. Hold Alt and drag to move it.",
			position = 1
	)
	default boolean showButton()
	{
		return true;
	}

	@ConfigItem(
			keyName = "hotkey",
			name = "Talk hotkey",
			description = "Press to summon Sage Aldric and ask a question",
			position = 2
	)
	default Keybind hotkey()
	{
		return new Keybind(KeyEvent.VK_S, InputEvent.ALT_DOWN_MASK);
	}

	@ConfigItem(
			keyName = "showNpc",
			name = "Show the wizard NPC",
			description = "Sage Aldric appears beside you when summoned. Turn off to use only the button and hotkey.",
			position = 3
	)
	default boolean showNpc()
	{
		return true;
	}

	@ConfigItem(
			keyName = "spawnOnLogin",
			name = "Appear on login",
			description = "Sage Aldric appears beside you when you log in. You can also type ::sage.",
			position = 4
	)
	default boolean spawnOnLogin()
	{
		return false;
	}

	@Range(min = 0, max = 50)
	@ConfigItem(
			keyName = "despawnDistance",
			name = "Leave when you walk away",
			description = "Sage Aldric vanishes when you're this many tiles away from him. 0 means he stays until dismissed.",
			position = 7
	)
	default int despawnDistance()
	{
		return 2;
	}

	enum Appearance
	{
		GHOSTLY_TWIN("Ghostly twin (experimental)"),
		WIZARD("NPC look (ID below)");

		private final String label;

		Appearance(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigItem(
			keyName = "appearance",
			name = "Appearance",
			description = "NPC look: borrows the appearance of the NPC ID below (the Air wizard by default). Ghostly twin: an experimental copy of your character in the Ghostly set; it may not display correctly yet.",
			position = 5
	)
	default Appearance appearance()
	{
		return Appearance.WIZARD;
	}

	@ConfigItem(
			keyName = "npcModelId",
			name = "Look (NPC ID)",
			description = "Used when Appearance is NPC look: the NPC ID whose appearance Sage Aldric borrows. Find IDs in the OSRS Wiki infobox. Wizard Mizgog is 7746.",
			position = 6
	)
	default int npcModelId()
	{
		return 1559; // the Air wizard
	}

	@ConfigItem(
			keyName = "useDialogue",
			name = "Talk in a dialogue box",
			description = "Sage Aldric talks like a game NPC, with his portrait in the chatbox, Space to continue and a list of options. Turn off to just type a question and read the answer in chat.",
			position = 8
	)
	default boolean useDialogue()
	{
		return true;
	}

	enum ClickOption
	{
		TALK("Talk-to"),
		EXAMINE("Examine"),
		DISMISS("Dismiss");

		private final String label;

		ClickOption(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	@ConfigItem(
			keyName = "leftClickOption",
			name = "Left-click option",
			description = "What happens when you left-click Sage Aldric",
			position = 9
	)
	default ClickOption leftClickOption()
	{
		return ClickOption.TALK;
	}

	@ConfigItem(
			keyName = "shiftClickOption",
			name = "Shift-click option",
			description = "What happens when you hold Shift and left-click Sage Aldric",
			position = 10
	)
	default ClickOption shiftClickOption()
	{
		return ClickOption.DISMISS;
	}

	@ConfigItem(
			keyName = "questionLog",
			name = "Keep a question log",
			description = "Adds \"Thanks!\" and \"That's not what I meant.\" after each answer, and writes those questions and answers to a file on this computer, along with any he couldn't answer. Nothing is sent anywhere.",
			position = 11
	)
	default boolean questionLog()
	{
		return true;
	}
}
