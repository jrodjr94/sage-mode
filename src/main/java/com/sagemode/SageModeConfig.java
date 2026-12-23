package com.sagemode;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Keybind;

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

	@ConfigItem(
			keyName = "npcModelId",
			name = "Wizard look (NPC ID)",
			description = "The NPC ID whose appearance Sage Aldric borrows. Find IDs in the OSRS Wiki infobox.",
			position = 5
	)
	default int npcModelId()
	{
		return 7746; // Wizard Mizgog's appearance
	}
}
