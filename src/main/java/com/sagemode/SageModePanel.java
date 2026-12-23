package com.sagemode;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

/** The Sage Mode sidebar panel: quick buttons to summon the Sage and open the plugin's settings. */
class SageModePanel extends PluginPanel
{
	SageModePanel(Runnable onSummon, Runnable onOpenSettings)
	{
		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(10, 10, 10, 10));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel content = new JPanel(new GridLayout(0, 1, 0, 8));
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel title = new JLabel("Sage Mode");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(new Color(255, 234, 0));
		content.add(title);

		JLabel info = new JLabel("<html>Ask Sage Aldric about places, people, items and quests.<br>"
			+ "Use the floating wizard button or the hotkey in game.</html>");
		info.setForeground(Color.LIGHT_GRAY);
		content.add(info);

		JButton summon = new JButton("Summon Sage Aldric");
		summon.setToolTipText("Summon him beside you and open the question prompt");
		summon.addActionListener(e -> onSummon.run());
		content.add(summon);

		JButton settings = new JButton("Open settings");
		settings.setToolTipText("Jump to the Sage Mode settings");
		settings.addActionListener(e -> onOpenSettings.run());
		content.add(settings);

		add(content, BorderLayout.NORTH);
	}
}
