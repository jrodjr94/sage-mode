package com.sagemode;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import net.runelite.client.ui.overlay.OverlayPosition;

/** A small round wizard-hat button drawn on the game screen. Clicks are handled in the plugin. */
public class SageButtonOverlay extends Overlay
{
    static final int SIZE = 40;

    private static final Color ROBE = new Color(58, 42, 140);
    private static final Color ROBE_HOVER = new Color(84, 64, 186);
    private static final Color GOLD = new Color(216, 178, 58);
    private static final Color STAR = new Color(255, 234, 0);

    private final Client client;
    private final SageModeConfig config;
    private boolean hovered;

    @Inject
    SageButtonOverlay(SageModePlugin plugin, Client client, SageModeConfig config)
    {
        super(plugin); // ties the button to the plugin, so "Configure" opens Sage Mode's settings
        this.client = client;
        this.config = config;
        setPosition(OverlayPosition.ABOVE_CHATBOX_RIGHT);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        // Right-click the button -> "Configure Sage Mode"
        getMenuEntries().add(new OverlayMenuEntry(MenuAction.RUNELITE_OVERLAY_CONFIG, OverlayManager.OPTION_CONFIGURE, "Sage Mode"));
    }

    void setHovered(boolean hovered)
    {
        this.hovered = hovered;
    }

    boolean isShowing()
    {
        return config.showButton() && client.getGameState() == GameState.LOGGED_IN;
    }

    @Override
    public Dimension render(Graphics2D g)
    {
        if (!isShowing())
        {
            return null;
        }

        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Round button
        g.setColor(hovered ? ROBE_HOVER : ROBE);
        g.fillOval(0, 0, SIZE - 1, SIZE - 1);
        g.setColor(GOLD);
        g.setStroke(new BasicStroke(2f));
        g.drawOval(1, 1, SIZE - 3, SIZE - 3);

        // Wizard hat
        Polygon hat = new Polygon(
                new int[]{10, 30, 22, 26, 17},
                new int[]{29, 29, 10, 6, 12},
                5);
        g.setColor(new Color(36, 24, 96));
        g.fillPolygon(hat);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(1f));
        g.drawPolygon(hat);

        // Hat brim
        g.setColor(GOLD);
        g.fillRoundRect(8, 28, 24, 4, 2, 2);

        // Star
        g.setColor(STAR);
        g.fillOval(18, 17, 5, 5);

        return new Dimension(SIZE, SIZE);
    }
}
