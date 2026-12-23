package net.onelitefeather.cygnus.setup.data;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.world.DimensionType;
import net.onelitefeather.cygnus.setup.map.MapDataCategory;
import net.onelitefeather.falco.anvil.FalcoAnvilLoader;
import net.onelitefeather.guira.data.SetupData;
import net.theevilreaper.aves.map.BaseMapBuilder;
import net.theevilreaper.aves.map.MapEntry;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.UUID;

/**
 * Base implementation for setup data working with a temporary map instance.
 *
 * <p>Provides shared functionality for managing setup state, boss bar updates,
 * instance lifecycle handling and map-related access. Subclasses implement
 * setup-specific interaction and update logic.</p>
 *
 * @author theEvilReaper
 * @version 2.0.0
 * @since 2.1.0
 */
public abstract class InstanceSetupData implements SetupData {

    protected static final Pos SPAWN_POINT = new Pos(0, 100, 0);

    protected Player player;
    protected MapEntry mapEntry;
    protected @Nullable InstanceContainer instance;
    protected @Nullable FalcoAnvilLoader chunkLoader;
    protected BossBar bossBar;

    /**
     * Creates a new setup data container.
     *
     * @param player   who owns the setup
     * @param mapEntry map entry associated with the setup
     * @param color    boss bar color used for setup feedback
     */
    protected InstanceSetupData(Player player, MapEntry mapEntry, BossBar.Color color) {
        this.player = player;
        this.mapEntry = mapEntry;
        this.bossBar = BossBar.bossBar(Component.empty(), 1, color, BossBar.Overlay.PROGRESS);
    }

    /**
     * Updates the boss bar title to the map's name.
     *
     * <p>If the map still has its default name, a fallback title is used.</p>
     */
    public void updateTitle() {
        String name = getMapBuilder().getName();
        Component title = name.equalsIgnoreCase("Map")
                ? Component.text("Please set a title", NamedTextColor.RED)
                : Component.text("Map: ").append(Component.text(name, MapDataCategory.NAME.getColor()));
        this.bossBar.name(title);
    }

    /**
     * Displays setup-related information to the given player.
     *
     * @param player target player
     */
    public void teleport(Player player) {
        player.showBossBar(this.bossBar);
    }

    /**
     * Opens the setup inventory for the given player.
     *
     */
    public abstract void openInventory(InventoryTarget target);

    /**
     * Triggers an update of the setup state and related visual feedback.
     */
    public abstract void triggerUpdate(InventoryTarget target);

    /**
     * Handles the position change of a player during the setup.
     *
     * @param category the category of the map data being modified
     * @param player   who is involved in the position change
     */
    public abstract void setPosition(MapDataCategory category, Player player);

    /**
     * Handles an item interaction by the given player during the setup process.
     * The default implementation opens the general inventory.
     * Subclasses may override this to handle additional tag values.
     *
     * @param player   the player who interacted with the item
     * @param tagValue the tag value of the used item
     * @see GameData#handleItemInteraction(Player, byte)
     */
    public void handleItemInteraction(Player player, byte tagValue) {
        openInventory(InventoryTarget.GENERAL);
    }

    public abstract void handleDataDelete(MapDataCategory category);

    public void handleDataContextDelete(MapDataCategory category, Point point) {
        // Nothing to do in the default implementation
    }

    /**
     * Checks whether a map file is available for this setup.
     *
     * @return true if a map file exists, otherwise false
     */
    public boolean hasMapFile() {
        return this.mapEntry.hasMapFile();
    }

    /**
     * Creates the instance this setup works on and attaches a {@link FalcoAnvilLoader} to it.
     *
     * <p>The loader reads the world below {@link MapEntry#getDirectoryRoot()} — the world root, not
     * its {@code region} directory. It is kept in {@link #chunkLoader} because it holds its region
     * files open and has to be closed again in {@link #reset()}.</p>
     */
    protected void createInstance() {
        this.instance = MinecraftServer.getInstanceManager().createInstanceContainer();
        this.chunkLoader = new FalcoAnvilLoader(this.mapEntry.getDirectoryRoot(), DimensionType.OVERWORLD.key());
        this.instance.setChunkLoader(this.chunkLoader);
    }

    /**
     * Resets this setup, unregisters its instance and closes its chunk loader if present.
     */
    @Override
    public void reset() {
        if (instance == null) return;
        MinecraftServer.getInstanceManager().unregisterInstance(instance);

        if (this.chunkLoader == null) return;

        try {
            this.chunkLoader.close();
        } catch (IOException exception) {
            MinecraftServer.getExceptionManager().handleException(exception);
        } finally {
            this.chunkLoader = null;
        }
    }

    /**
     * Returns the map entry this setup works on.
     *
     * @return the map entry, whose directory root is the world root of the map
     */
    public MapEntry getMapEntry() {
        return this.mapEntry;
    }

    /**
     * Returns the unique identifier of this setup.
     *
     * @return setup id
     */
    @Override
    public UUID getId() {
        return this.player.getUuid();
    }

    /**
     * Returns the map builder used by this setup.
     *
     * @return associated map builder
     */
    public abstract BaseMapBuilder getMapBuilder();

    public enum InventoryTarget {

        GENERAL,
        SURVIVOR,
        PAGE

    }
}