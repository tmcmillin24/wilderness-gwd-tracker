package com.wildernessgwdtracker;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

final class TrackerPanel extends PluginPanel
{
    private static final Color GOLD = ColorScheme.BRAND_ORANGE;
    private static final Color GREEN = new Color(122, 190, 105);
    private static final Color MUTED = new Color(205, 205, 205);
    private static final Color TEXT = new Color(238, 238, 238);
    private static final Color CARD = ColorScheme.DARKER_GRAY_COLOR;
    private static final Color EDGE = new Color(70, 70, 70);
    private static final Color TRACK = new Color(48, 48, 48);
    private static final Color KEY_GOLD = new Color(226, 190, 99);
    private final JPanel content = new JPanel();
    private String lastSignature = "";

    static final class Snapshot
    {
        String status = "Log in to track";
        boolean active;
        boolean entrance;
        String bankLastSeen = "--";
        final Map<String, String> tiers = new LinkedHashMap<>();
        final Map<String, String> keys = new LinkedHashMap<>();
        final Map<String, String> trip = new LinkedHashMap<>();

        String signature()
        {
            return status + active + entrance + tiers + keys + trip + bankLastSeen;
        }
    }

    TrackerPanel()
    {
        setLayout(new BorderLayout());
        setBackground(ColorScheme.DARK_GRAY_COLOR);
        setBorder(BorderFactory.createEmptyBorder(8, 5, 8, 5));
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setOpaque(false);
        add(content, BorderLayout.NORTH);
        update(new Snapshot());
    }

    // Use RuneLite's built-in RuneScape font family for every sidebar label.
    // Preserve the existing sizes and use its native bold face for emphasis.
    private JLabel label(String text, Color color, int style, int size)
    {
        JLabel result = new JLabel(text)
        {
            @Override protected void paintComponent(Graphics graphics)
            {
                Graphics2D g = (Graphics2D) graphics.create();
                try
                {
                    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    super.paintComponent(g);
                }
                finally { g.dispose(); }
            }
        };
        result.setForeground(color);
        Font runescape = style == Font.BOLD
            ? FontManager.getRunescapeBoldFont()
            : FontManager.getRunescapeFont();
        result.setFont(runescape.deriveFont((float) size));
        return result;
    }

    private void addBlock(JPanel block)
    {
        block.setAlignmentX(LEFT_ALIGNMENT);
        block.setMaximumSize(new Dimension(Integer.MAX_VALUE, block.getPreferredSize().height));
        content.add(block);
    }

    private void addStatus(Snapshot view)
    {
        String status = view.active ? "Tracking active" : view.entrance ? "Entrance cavern" : view.status;
        Color color = view.active ? GREEN : view.entrance ? KEY_GOLD : MUTED;
        JPanel line = new JPanel(new BorderLayout(7, 0));
        line.setOpaque(false);
        JComponent dot = new JComponent()
        {
            @Override protected void paintComponent(Graphics graphics)
            {
                Graphics2D g = (Graphics2D) graphics.create();
                try
                {
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(color);
                    g.fillRect(1, (getHeight() - 7) / 2, 7, 7);
                }
                finally { g.dispose(); }
            }
        };
        dot.setPreferredSize(new Dimension(8, 8));
        line.add(dot, BorderLayout.WEST);
        line.add(label(status, color, Font.PLAIN, 14), BorderLayout.CENTER);
        addBlock(line);
    }

    void update(Snapshot view)
    {
        String signature = view.signature();
        if (signature.equals(lastSignature)) { return; }
        lastSignature = signature;
        content.removeAll();
        JLabel title = label("Wilderness GWD", GOLD, Font.BOLD, 18);
        title.setFont(FontManager.getRunescapeBoldFont().deriveFont(18f));
        JPanel titleBar = new JPanel(new BorderLayout());
        titleBar.setBackground(CARD);
        titleBar.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, EDGE),
            BorderFactory.createEmptyBorder(8, 7, 8, 7)));
        titleBar.add(title, BorderLayout.CENTER);
        addBlock(titleBar);
        content.add(Box.createVerticalStrut(7));
        addStatus(view);
        content.add(Box.createVerticalStrut(11));

        if (!view.trip.isEmpty()) { tripSection(view.trip); }
        if (!view.keys.isEmpty()) { keySection(view.keys, view.bankLastSeen); }
        if (!view.tiers.isEmpty()) { accountSection(view.tiers); }
        if (!view.active && !view.entrance)
        {
            JLabel note = label("<html>Enter Wilderness GWD<br>to start a new trip.</html>", MUTED, Font.PLAIN, 13);
            note.setAlignmentX(LEFT_ALIGNMENT);
            content.add(note);
        }
        revalidate();
        repaint();
    }

    private void heading(String title)
    {
        JLabel heading = label(title, GOLD, Font.BOLD, 15);
        heading.setFont(FontManager.getRunescapeBoldFont().deriveFont(16f));
        heading.setBorder(BorderFactory.createEmptyBorder(4, 7, 4, 7));
        JPanel strip = new JPanel(new BorderLayout());
        strip.setBackground(new Color(46, 46, 46));
        strip.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, EDGE));
        strip.add(heading, BorderLayout.CENTER);
        addBlock(strip);
    }

    private JPanel card()
    {
        JPanel panel = new JPanel();
        panel.setBackground(CARD);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 7, 8, 7));
        return panel;
    }

    private JPanel metric(String title, String value, Color color)
    {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        JLabel number = label(value, color, Font.BOLD, 25);
        number.setAlignmentX(CENTER_ALIGNMENT);
        JLabel caption = label(title, MUTED, Font.PLAIN, 14);
        caption.setAlignmentX(CENTER_ALIGNMENT);
        panel.add(number);
        panel.add(Box.createVerticalStrut(3));
        panel.add(caption);
        return panel;
    }

    private void divider(JPanel card)
    {
        JPanel rule = new JPanel();
        rule.setBackground(EDGE);
        rule.setAlignmentX(LEFT_ALIGNMENT);
        rule.setPreferredSize(new Dimension(1, 1));
        rule.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        card.add(Box.createVerticalStrut(8));
        card.add(rule);
        card.add(Box.createVerticalStrut(5));
    }

    private void row(JPanel card, String name, String value)
    {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
        JLabel key = label(name, MUTED, Font.PLAIN, 14);
        JLabel val = label(value, TEXT, Font.BOLD, 15);
        val.setHorizontalAlignment(SwingConstants.RIGHT);
        row.add(key, BorderLayout.CENTER);
        row.add(val, BorderLayout.EAST);
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        card.add(row);
    }

    private void finish(JPanel card)
    {
        addBlock(card);
        content.add(Box.createVerticalStrut(10));
    }

    private void tripSection(Map<String, String> trip)
    {
        heading("Current trip");
        JPanel panel = card();
        JPanel metrics = new JPanel(new GridLayout(1, 2, 5, 0));
        metrics.setOpaque(false);
        metrics.setAlignmentX(LEFT_ALIGNMENT);
        metrics.add(metric("Total kills", trip.getOrDefault("Total kills", "0"), TEXT));
        metrics.add(metric("Key drops", trip.getOrDefault("Keys dropped", "0"), GREEN));
        panel.add(metrics);
        divider(panel);
        for (Map.Entry<String, String> entry : trip.entrySet())
        {
            String name = entry.getKey();
            if (name.equals("Total kills") || name.equals("Keys dropped")) { continue; }
            if (name.equals("Kills since last key")) { name = "Since last key"; }
            if (name.equals("Actual drop rate")) { name = "Actual rate"; }
            row(panel, name, entry.getValue());
        }
        finish(panel);
    }

    private void keySection(Map<String, String> keys, String bankLastSeen)
    {
        heading("Ecumenical keys");
        JPanel panel = card();
        String held = keys.getOrDefault("Total held", "--");
        JPanel possession = metric("Total keys held", held, KEY_GOLD);
        possession.setAlignmentX(LEFT_ALIGNMENT);
        panel.add(possession);
        String[] parts = held.split("/");
        if (parts.length == 2)
        {
            try
            {
                int count = Integer.parseInt(parts[0].trim());
                int limit = Integer.parseInt(parts[1].trim());
                if (limit > 0)
                {
                    JComponent bar = new JComponent()
                    {
                        @Override protected void paintComponent(Graphics graphics)
                        {
                            Graphics2D g = (Graphics2D) graphics.create();
                            try
                            {
                                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                                int h = getHeight();
                                // Individual slots, inspired by the game's inventory.
                                final int gap = 3;
                                int usable = getWidth() - gap * (limit - 1);
                                if (usable <= 0) { return; }
                                for (int i = 0; i < limit; i++)
                                {
                                    int x = i * gap + i * usable / limit;
                                    int w = (i + 1) * usable / limit - i * usable / limit;
                                    if (w < 1) { continue; }
                                    g.setColor(i < count ? (count >= limit ? GREEN : KEY_GOLD) : TRACK);
                                    g.fillRect(x, 0, w, h);
                                    g.setColor(EDGE);
                                    g.drawRect(x, 0, w - 1, h - 1);
                                }
                            }
                            finally { g.dispose(); }
                        }
                    };
                    bar.setPreferredSize(new Dimension(1, 9));
                    bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 9));
                    bar.setAlignmentX(LEFT_ALIGNMENT);
                    panel.add(Box.createVerticalStrut(10));
                    panel.add(bar);
                }
            }
            catch (NumberFormatException ignored) { /* Bank count unknown. */ }
        }
        divider(panel);
        for (Map.Entry<String, String> entry : keys.entrySet())
        {
            if (!entry.getKey().equals("Total held")) { row(panel, entry.getKey(), entry.getValue()); }
        }
        JLabel note = label("Bank last seen:", MUTED, Font.PLAIN, 12);
        note.setAlignmentX(LEFT_ALIGNMENT);
        JLabel timestamp = label(bankLastSeen, MUTED, Font.PLAIN, 13);
        timestamp.setAlignmentX(LEFT_ALIGNMENT);
        panel.add(Box.createVerticalStrut(4));
        panel.add(note);
        panel.add(timestamp);
        finish(panel);
    }

    private void accountSection(Map<String, String> tiers)
    {
        heading("Achievements");
        JPanel panel = card();
        for (Map.Entry<String, String> entry : tiers.entrySet())
        {
            String name = entry.getKey();
            if (name.equals("Wilderness diary")) { name = "Wildy diary"; }
            row(panel, name, entry.getValue());
        }
        finish(panel);
    }
}
