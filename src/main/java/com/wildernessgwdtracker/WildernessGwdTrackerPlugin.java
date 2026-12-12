package com.wildernessgwdtracker;

import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Locale;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import com.google.inject.Provides;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.ComponentID;
import net.runelite.client.config.ConfigManager;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Tile;
import net.runelite.api.TileObject;
import net.runelite.api.GameObject;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameTick;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

@PluginDescriptor(
    name = "Wilderness GWD Tracker",
    description = "Track kills and ecumenical key drops in Wilderness GWD",
    tags = {"wilderness", "gwd", "ecumenical", "keys", "kills"}
)
public class WildernessGwdTrackerPlugin extends Plugin
{
    private static final int DUNGEON_REGION = 12190;
    private static final int ENTRANCE_WALL = 26768;
    private static final int ENTRANCE_RADIUS = 40;
    private static final int ECUMENICAL_KEY = 11942;
    private static final int ECUMENICAL_KEY_SHARD = 26388;

    @Inject private Client client;
    @Inject private ClientToolbar clientToolbar;
    private TrackerPanel trackerPanel;
    private NavigationButton navigationButton;
    @Inject private OverlayManager overlayManager;
    @Inject private ConfigManager configManager;
    @Inject private WildernessGwdTrackerConfig config;

    private static final String GROUP = "wildgwdtracker";
    private static final int BANK_CONTAINER = 95;
    private static final int INVENTORY_CONTAINER = 93;
    private static final int[] DIARY_BITS = {4466, 4467, 4468, 4469};
    private static final int[] CA_BITS = {12863, 12864, 12865, 12866, 12867, 12868};
    private static final String[] DIARY_NAMES = {"None", "Easy", "Medium", "Hard", "Elite"};
    private static final String[] CA_NAMES = {"None", "Easy", "Medium", "Hard", "Elite", "Master", "Grandmaster"};
    private static final int[] KEY_RATES = {60, 60, 60, 55, 50, 45, 40};
    private static final int[] KEY_LIMITS = {3, 3, 4, 5, 5};

    private long cachedAccount = Long.MIN_VALUE;
    private int bankKeys = -1;
    private int bankShards = -1;
    // Store the last verified bank observation, in UTC epoch minutes, per character.
    private long bankLastSeenMinute = -1;
    private static final DateTimeFormatter BANK_TIME_FORMAT = DateTimeFormatter
        .ofPattern("uuuu-MM-dd HH:mm 'UTC'", Locale.US)
        .withZone(ZoneOffset.UTC);
    private int inventoryKeys = -1;
    private int diaryTier;
    private int caTier;
    private int keysCollected;
    private boolean inventoryBaseline;
    private double expectedKeys;

    @Provides
    WildernessGwdTrackerConfig provideConfig(ConfigManager manager)
    {
        return manager.getConfig(WildernessGwdTrackerConfig.class);
    }

    private void refreshAccount()
    {
        long account = client.getAccountHash();
        if (cachedAccount == account) { return; }
        cachedAccount = account;
        bankKeys = -1;
        bankShards = -1;
        bankLastSeenMinute = -1;
        inventoryKeys = -1;
        inventoryBaseline = false;
        String saved = configManager.getRSProfileConfiguration(GROUP, "bankKeys");
        if (saved != null)
        {
            try { bankKeys = Math.max(0, Integer.parseInt(saved)); }
            catch (NumberFormatException ignored) { bankKeys = -1; }
        }
        String savedShards = configManager.getRSProfileConfiguration(GROUP, "bankShards");
        if (savedShards != null)
        {
            try { bankShards = Math.max(0, Integer.parseInt(savedShards)); }
            catch (NumberFormatException ignored) { bankShards = -1; }
        }
        String savedTime = configManager.getRSProfileConfiguration(GROUP, "bankLastSeenMinute");
        if (bankKeys >= 0 && savedTime != null)
        {
            try
            {
                long minute = Long.parseLong(savedTime);
                if (minute >= 0 && minute <= Instant.now().getEpochSecond() / 60 + 1440)
                {
                    bankLastSeenMinute = minute;
                }
            }
            catch (NumberFormatException ignored) { /* Timestamp not recorded yet. */ }
        }
    }

    private void refreshTiers()
    {
        diaryTier = 0;
        caTier = 0;
        for (int i = 0; i < DIARY_BITS.length; i++)
        {
            if (client.getVarbitValue(DIARY_BITS[i]) == 1) { diaryTier = i + 1; }
        }
        for (int i = 0; i < CA_BITS.length; i++)
        {
            if (client.getVarbitValue(CA_BITS[i]) == 2) { caTier = i + 1; }
        }
    }

    private int countKeys(ItemContainer container)
    {
        return countItem(container, ECUMENICAL_KEY);
    }

    private int countItem(ItemContainer container, int itemId)
    {
        if (container == null) { return -1; }
        int count = 0;
        for (Item item : container.getItems())
        {
            if (item.getId() == itemId && item.getQuantity() > 0)
            {
                count += item.getQuantity();
            }
        }
        return count;
    }

    private void refreshInventory()
    {
        int count = countKeys(client.getItemContainer(INVENTORY_CONTAINER));
        if (count < 0) { return; }
        if (inside && inventoryBaseline && inventoryKeys >= 0 && count > inventoryKeys)
        {
            keysCollected += count - inventoryKeys;
        }
        inventoryKeys = count;
        inventoryBaseline = true;
    }

    private void updateBank(ItemContainer container)
    {
        int count = countKeys(container);
        if (count < 0) { return; }
        if (count != bankKeys)
        {
            bankKeys = count;
            configManager.setRSProfileConfiguration(GROUP, "bankKeys", count);
        }
        int shards = countItem(container, ECUMENICAL_KEY_SHARD);
        if (shards >= 0 && shards != bankShards)
        {
            bankShards = shards;
            configManager.setRSProfileConfiguration(GROUP, "bankShards", shards);
        }
        // Refresh even when the number of keys has not changed. Persist at most
        // once per minute while the bank is open, rather than on every game tick.
        long minute = Instant.now().getEpochSecond() / 60;
        if (minute != bankLastSeenMinute)
        {
            bankLastSeenMinute = minute;
            configManager.setRSProfileConfiguration(GROUP, "bankLastSeenMinute", Long.toString(minute));
        }
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event)
    {
        if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
        {
            return;
        }
        refreshAccount();
        if (event.getContainerId() == BANK_CONTAINER)
        {
            updateBank(event.getItemContainer());
        }
    }

    private boolean inside;
    private boolean entrance;
    private WorldPoint lastEntranceCheck;
    private boolean lastEntranceResult;
    private long sessionAccount;
    private int totalKills;
    private int keyDrops;
    private int killsSinceKey;
    private TrackerOverlay overlay;

    @Override
    protected void startUp()
    {
        cachedAccount = Long.MIN_VALUE;
        resetSession();
        inside = false;
        entrance = false;
        lastEntranceCheck = null;
        overlay = new TrackerOverlay();
        overlayManager.add(overlay);
        trackerPanel = new TrackerPanel();
        navigationButton = NavigationButton.builder()
            .tooltip("Wilderness GWD Tracker")
            .icon(createIcon())
            .priority(8)
            .panel(trackerPanel)
            .build();
        clientToolbar.addNavigation(navigationButton);
    }

    @Override
    protected void shutDown()
    {
        if (navigationButton != null)
        {
            clientToolbar.removeNavigation(navigationButton);
            navigationButton = null;
        }
        trackerPanel = null;
        if (overlay != null)
        {
            overlayManager.remove(overlay);
            overlay = null;
        }
        inside = false;
        entrance = false;
        lastEntranceCheck = null;
        resetSession();
    }

    private void resetSession()
    {
        totalKills = 0;
        keyDrops = 0;
        killsSinceKey = 0;
        keysCollected = 0;
        expectedKeys = 0;
        inventoryBaseline = false;
    }

    private boolean isInDungeon()
    {
        Player player = client.getLocalPlayer();
        return client.getGameState() == GameState.LOGGED_IN
            && player != null
            && player.getWorldLocation().getRegionID() == DUNGEON_REGION
            && player.getWorldLocation().getPlane() == 0;
    }

    private boolean isEntranceObject(TileObject object)
    {
        return object != null && object.getId() == ENTRANCE_WALL;
    }

    private boolean isInEntranceCave()
    {
        Player player = client.getLocalPlayer();
        if (player == null) { return false; }
        WorldPoint point = player.getWorldLocation();
        // The entrance is underground; avoid scanning surface areas.
        if (point.getY() < 6400) { return false; }
        if (point.equals(lastEntranceCheck) && lastEntranceResult) { return true; }
        lastEntranceCheck = point;
        lastEntranceResult = false;
        Tile[][][] tiles = client.getTopLevelWorldView().getScene().getTiles();
        int plane = point.getPlane();
        if (plane < 0 || plane >= tiles.length) { return false; }
        for (Tile[] row : tiles[plane])
        {
            for (Tile tile : row)
            {
                if (tile == null || tile.getWorldLocation().distanceTo(point) > ENTRANCE_RADIUS) { continue; }
                if (isEntranceObject(tile.getWallObject()) || isEntranceObject(tile.getDecorativeObject())
                    || isEntranceObject(tile.getGroundObject()))
                {
                    lastEntranceResult = true;
                    return true;
                }
                for (GameObject object : tile.getGameObjects())
                {
                    if (isEntranceObject(object))
                    {
                        lastEntranceResult = true;
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void openTrackerPanel()
    {
        if (config.autoOpenPanel() && navigationButton != null)
        {
            NavigationButton button = navigationButton;
            SwingUtilities.invokeLater(() -> {
                if (navigationButton == button) { clientToolbar.openPanel(button); }
            });
        }
    }

    private void updateLocation()
    {
        if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
        {
            return;
        }
        refreshAccount();
        long account = client.getAccountHash();
        if ((inside || entrance) && sessionAccount != account)
        {
            inside = false;
            entrance = false;
            lastEntranceCheck = null;
            resetSession();
        }
        boolean wasInComplex = inside || entrance;
        boolean nowInside = isInDungeon();
        boolean nowEntrance = !nowInside && isInEntranceCave();
        if (nowInside != inside)
        {
            resetSession();
            inside = nowInside;
        }
        entrance = nowEntrance;
        if (inside || entrance)
        {
            sessionAccount = account;
            if (!wasInComplex) { openTrackerPanel(); }
        }
    }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
        {
            inventoryBaseline = false;
            lastEntranceCheck = null;
            publishPanel(false);
            return;
        }
        updateLocation();
        refreshTiers();
        refreshInventory();
        Widget bank = client.getWidget(ComponentID.BANK_ITEM_CONTAINER);
        if (bank != null && !bank.isHidden())
        {
            updateBank(client.getItemContainer(BANK_CONTAINER));
        }
        publishPanel(true);
    }

    @Subscribe
    public void onNpcLootReceived(NpcLootReceived event)
    {
        updateLocation();
        if (!inside || !isInDungeon()
            || event.getNpc().getWorldLocation().getRegionID() != DUNGEON_REGION)
        {
            return;
        }
        totalKills++;
        refreshTiers();
        expectedKeys += 1.0 / KEY_RATES[caTier];
        killsSinceKey++;
        int dropped = 0;
        for (ItemStack item : event.getItems())
        {
            if (item.getId() == ECUMENICAL_KEY)
            {
                dropped += item.getQuantity();
            }
        }
        if (dropped > 0)
        {
            keyDrops += dropped;
            killsSinceKey = 0;
        }
        publishPanel(true);
    }

    private BufferedImage createIcon()
    {
        BufferedImage image = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try
        {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(231, 181, 91));
            g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawOval(3, 3, 8, 8);
            g.drawLine(10, 10, 20, 20);
            g.drawLine(16, 16, 19, 13);
            g.drawLine(19, 19, 22, 16);
        }
        finally { g.dispose(); }
        return image;
    }

    private void publishPanel(boolean loggedIn)
    {
        TrackerPanel panel = trackerPanel;
        if (panel == null) { return; }
        // Capture game-thread data before handing it to the Swing UI thread.
        TrackerPanel.Snapshot view = new TrackerPanel.Snapshot();
        view.status = !loggedIn ? "Log in to track" : inside ? "Tracking active" : entrance ? "Entrance cavern" : "Outside dungeon";
        view.active = loggedIn && inside;
        view.entrance = loggedIn && entrance;
        if (config.showTiers())
        {
            view.tiers.put("Wilderness diary", loggedIn ? DIARY_NAMES[diaryTier] : "--");
            view.tiers.put("Combat tier", loggedIn ? CA_NAMES[caTier] : "--");
            view.tiers.put("Key drop rate", loggedIn ? "1/" + KEY_RATES[caTier] : "--");
        }
        if (config.showBank())
        {
            view.bankLastSeen = loggedIn && bankKeys >= 0 && bankLastSeenMinute >= 0
                ? BANK_TIME_FORMAT.format(Instant.ofEpochSecond(bankLastSeenMinute * 60))
                : loggedIn ? "Open bank to refresh" : "--";
            int limit = KEY_LIMITS[diaryTier];
            int displayedInventory = Math.max(0, inventoryKeys);
            int held = bankKeys < 0 ? -1 : bankKeys + displayedInventory;
            view.keys.put("Banked keys", !loggedIn ? "--" : bankKeys < 0 ? "Open bank" : Integer.toString(bankKeys));
            view.keys.put("Banked shards", !loggedIn ? "--" : bankShards < 0 ? "Open bank" : Integer.toString(bankShards));
            view.keys.put("Inventory keys", !loggedIn ? "--" : Integer.toString(displayedInventory));
            view.keys.put("Total held", !loggedIn ? "--" : (held < 0 ? "?" : Integer.toString(held)) + " / " + limit);
            view.keys.put("Remaining", !loggedIn || held < 0 ? "--" : Integer.toString(Math.max(0, limit - held)));
        }
        if (view.active || view.entrance)
        {
            view.trip.put("Total kills", Integer.toString(totalKills));
            view.trip.put("Keys dropped", Integer.toString(keyDrops));
            view.trip.put("Keys collected", Integer.toString(keysCollected));
            view.trip.put("Kills since last key", Integer.toString(killsSinceKey));
            if (config.showStats())
            {
                view.trip.put("Expected keys", String.format(Locale.US, "%.2f", expectedKeys));
                view.trip.put("Actual drop rate", keyDrops == 0 ? "--" : String.format(Locale.US, "1/%.1f", (double) totalKills / keyDrops));
            }
        }
        SwingUtilities.invokeLater(() -> panel.update(view));
    }

    private final class TrackerOverlay extends OverlayPanel
    {
        private TrackerOverlay()
        {
            super(WildernessGwdTrackerPlugin.this);
            setPosition(OverlayPosition.TOP_LEFT);
        }

        private void line(String label, String value)
        {
            panelComponent.getChildren().add(LineComponent.builder()
                .left(label).right(value).build());
        }

        private void heading(String title)
        {
            panelComponent.getChildren().add(TitleComponent.builder()
                .text(title).color(new Color(255, 152, 31)).build());
        }

        private void line(String label, String value, Color color)
        {
            panelComponent.getChildren().add(LineComponent.builder()
                .left(label).right(value).rightColor(color).build());
        }

        @Override
        public Dimension render(Graphics2D graphics)
        {
            if (!config.showOverlay() || !inside || client.getGameState() != GameState.LOGGED_IN)
            {
                return null;
            }
            panelComponent.getChildren().clear();
            panelComponent.setPreferredSize(new Dimension(155, 0));
            heading("Wildy GWD");
            line("Kills", Integer.toString(totalKills));
            line("Keys dropped", Integer.toString(keyDrops));
            line("Since last key", Integer.toString(killsSinceKey));
            return super.render(graphics);
        }
    }
}
