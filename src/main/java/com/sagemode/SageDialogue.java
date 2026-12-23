package com.sagemode;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.FontID;
import net.runelite.api.FontTypeFace;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetModelType;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.game.chatbox.ChatboxInput;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.input.KeyListener;

/**
 * One page of an NPC-style dialogue in the chatbox: the speaker's chathead, their name, the text and
 * "Click here to continue". Space or a click on the prompt moves on. It's all drawn client-side;
 * nothing is sent to the game server.
 */
class SageDialogue extends ChatboxInput implements KeyListener
{
	/** Who is talking, and where their head goes. */
	static final class Speaker
	{
		final String name;
		final int modelType;   // WidgetModelType.NPC_CHATHEAD or LOCAL_PLAYER_CHATHEAD
		final int npcId;
		final boolean onLeft;

		Speaker(String name, int modelType, int npcId, boolean onLeft)
		{
			this.name = name;
			this.modelType = modelType;
			this.npcId = npcId;
			this.onLeft = onLeft;
		}
	}

	private static final int NAME_COLOUR = 0x800000;     // the game's dark red for names
	private static final int CONTINUE_COLOUR = 0x0000FF; // the game's blue "Click here to continue"
	private static final int HEAD_SIZE = 32;
	private static final int HEAD_ZOOM = 796;
	private static final int TEXT_WIDTH = 380;
	private static final int LINES_PER_PAGE = 4;

	private final ChatboxPanelManager chatboxPanelManager;
	private final Speaker speaker;
	private final String text;
	private final Runnable onContinue;
	private String rest = "";
	private boolean done;

	/** Shows {@code text} a page at a time; {@code onContinue} runs after the last page. */
	SageDialogue(ChatboxPanelManager chatboxPanelManager, Speaker speaker, String text, Runnable onContinue)
	{
		this.chatboxPanelManager = chatboxPanelManager;
		this.speaker = speaker;
		this.text = text;
		this.onContinue = onContinue;
	}

	/** The game's talking animations, by how many lines the head is saying. */
	private static int talkAnimation(int lines)
	{
		switch (Math.max(1, Math.min(4, lines)))
		{
			case 1:
				return AnimationID.CHATNEU1;
			case 2:
				return AnimationID.CHATNEU2;
			case 3:
				return AnimationID.CHATNEU3;
			default:
				return AnimationID.CHATNEU4;
		}
	}

	@Override
	protected void open()
	{
		Widget container = chatboxPanelManager.getContainerWidget();
		int headX = speaker.onLeft ? 46 : container.getWidth() - 46 - HEAD_SIZE;
		int textX = speaker.onLeft ? 96 : container.getWidth() - 96 - TEXT_WIDTH;

		Widget body = container.createChild(-1, WidgetType.TEXT);
		body.setFontId(FontID.QUILL_8);
		List<String> lines = wrap(text, body.getFont());
		int shown = Math.min(LINES_PER_PAGE, lines.size());
		rest = String.join(" ", lines.subList(shown, lines.size()));
		body.setText(String.join("<br>", lines.subList(0, shown)));
		body.setTextColor(0x000000);
		body.setXTextAlignment(WidgetTextAlignment.CENTER);
		body.setYTextAlignment(WidgetTextAlignment.CENTER);
		body.setLineHeight(16);
		body.setOriginalX(textX);
		body.setOriginalY(36);
		body.setOriginalWidth(TEXT_WIDTH);
		body.setOriginalHeight(66);
		body.revalidate();
		int animation = talkAnimation(shown);

		if (speaker.modelType != WidgetModelType.NULL)
		{
			Widget head = container.createChild(-1, WidgetType.MODEL);
			head.setModelType(speaker.modelType);
			if (speaker.modelType == WidgetModelType.NPC_CHATHEAD)
			{
				head.setModelId(speaker.npcId);
			}
			head.setAnimationId(animation);
			head.setRotationX(40);
			head.setRotationZ(speaker.onLeft ? 1882 : 166); // turned slightly towards the text, like the game does
			head.setModelZoom(HEAD_ZOOM);
			head.setOriginalX(headX);
			head.setOriginalY(48);
			head.setOriginalWidth(HEAD_SIZE);
			head.setOriginalHeight(HEAD_SIZE);
			head.revalidate();
		}

		Widget name = container.createChild(-1, WidgetType.TEXT);
		name.setText(speaker.name);
		name.setTextColor(NAME_COLOUR);
		name.setFontId(FontID.QUILL_8);
		name.setXTextAlignment(WidgetTextAlignment.CENTER);
		name.setYTextAlignment(WidgetTextAlignment.CENTER);
		name.setOriginalX(textX);
		name.setOriginalY(16);
		name.setOriginalWidth(TEXT_WIDTH);
		name.setOriginalHeight(17);
		name.revalidate();

		Widget prompt = container.createChild(-1, WidgetType.TEXT);
		prompt.setText("Click here to continue");
		prompt.setTextColor(CONTINUE_COLOUR);
		prompt.setFontId(FontID.QUILL_8);
		prompt.setXTextAlignment(WidgetTextAlignment.CENTER);
		prompt.setYTextAlignment(WidgetTextAlignment.CENTER);
		prompt.setOriginalX(textX);
		prompt.setOriginalY(104);
		prompt.setOriginalWidth(TEXT_WIDTH);
		prompt.setOriginalHeight(17);
		prompt.setAction(0, "Continue");
		prompt.setOnOpListener((JavaScriptCallback) ev -> next());
		prompt.setOnMouseOverListener((JavaScriptCallback) ev -> prompt.setTextColor(0xFFFFFF));
		prompt.setOnMouseLeaveListener((JavaScriptCallback) ev -> prompt.setTextColor(CONTINUE_COLOUR));
		prompt.setHasListener(true);
		prompt.revalidate();
	}

	private void next()
	{
		if (done)
		{
			return;
		}
		done = true;
		if (!rest.isEmpty())
		{
			chatboxPanelManager.openInput(new SageDialogue(chatboxPanelManager, speaker, rest, onContinue));
		}
		else
		{
			onContinue.run();
		}
	}

	@Override
	public void keyTyped(KeyEvent e)
	{
		if (chatboxPanelManager.shouldTakeInput() && e.getKeyChar() == ' ')
		{
			e.consume();
		}
	}

	@Override
	public void keyPressed(KeyEvent e)
	{
		if (!chatboxPanelManager.shouldTakeInput())
		{
			return;
		}
		if (e.getKeyCode() == KeyEvent.VK_SPACE)
		{
			e.consume();
			next();
		}
		else if (e.getKeyCode() == KeyEvent.VK_ESCAPE)
		{
			e.consume();
			done = true;
			chatboxPanelManager.close();
		}
	}

	@Override
	public void keyReleased(KeyEvent e)
	{
	}

	/** Word-wraps text to the dialogue's width, using the font's real letter widths when it's loaded. */
	static List<String> wrap(String text, FontTypeFace font)
	{
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.trim().split("\\s+"))
		{
			String candidate = line.length() == 0 ? word : line + " " + word;
			if (width(candidate, font) > TEXT_WIDTH - 8 && line.length() > 0)
			{
				lines.add(line.toString());
				line = new StringBuilder(word);
			}
			else
			{
				line = new StringBuilder(candidate);
			}
		}
		if (line.length() > 0)
		{
			lines.add(line.toString());
		}
		return lines;
	}

	private static int width(String s, FontTypeFace font)
	{
		return font != null ? font.getTextWidth(s) : s.length() * 7;
	}
}
