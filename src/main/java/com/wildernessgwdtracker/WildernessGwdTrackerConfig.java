package com.wildernessgwdtracker;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("wildgwdtracker")
public interface WildernessGwdTrackerConfig extends Config
{
    @ConfigItem(keyName = "showTiers", name = "Sidebar: diary and CA tiers", description = "Show achievement tiers and expected key rate", position = 0)
    default boolean showTiers() { return true; }

    @ConfigItem(keyName = "showBank", name = "Sidebar: key possession", description = "Show banked keys, inventory keys and remaining capacity", position = 1)
    default boolean showBank() { return true; }

    @ConfigItem(keyName = "showStats", name = "Sidebar: drop statistics", description = "Show expected keys, observed drop rate and dry streak", position = 2)
    default boolean showStats() { return true; }

    @ConfigItem(keyName = "autoOpenPanel", name = "Open sidebar on entry", description = "Automatically open the tracker when entering the Wilderness GWD entrance cavern or main dungeon", position = 3)
    default boolean autoOpenPanel() { return true; }

    @ConfigItem(keyName = "showOverlay", name = "Compact in-game overlay", description = "Show only total kills, key drops and kills since last key in the game view", position = 4)
    default boolean showOverlay() { return true; }
}
