package net.onelitefeather.cygnus.setup.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.PreProcess;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.minestom.server.coordinate.Point;
import net.minestom.server.utils.Direction;
import net.onelitefeather.cygnus.common.Messages;
import net.onelitefeather.cygnus.common.page.FloorPageRules;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The class contains method and static constant values to handle specific messages during the setup
 *
 * @author theEvilReaper
 * @version 1.3.0
 * @since 1.0.0
 */
public final class SetupMessages {

    public static final Component EMPTY_NAME;
    public static final Component MISSING_MAP_SELECTION;

    public static final Component DISABLED_PAGE_MODE;
    public static final Component SPACE_SEPARATOR;
    public static final Component NO_SPACE_SEPARATOR;
    public static final Component TELEPORT_CLICK;
    public static final Component DELETE_CLICK;
    public static final Component PAGE_MODE_ENABLED;
    public static final Component PAGE_MODE_DISABLED;
    public static final Component SURVIVOR_MODE_ENABLED;
    public static final Component SURVIVOR_MODE_DISABLED;
    public static final Component DUPLICATE_PAGE;
    public static final Component CREEK_MODE_ENABLED;
    public static final Component CREEK_MODE_DISABLED;
    public static final Component NO_ACTIVE_CREEK_ROUTE;
    public static final Component NO_CREEK_POINT_TO_REMOVE;
    public static final Component SELECT_CLICK;
    public static final Component CREEK_PAUSE_NEEDS_POINT;
    public static final Component CREEK_END_PAUSE_NEEDS_TWO_POINTS;
    public static final Component CREEK_ROUTE_NOT_USABLE;
    public static final Component CREEK_POINT_HINT;
    public static final Component FLOOR_PAGES_DISABLED;
    public static final Component FLOOR_PAGE_COVERED;
    public static final Component FLOOR_PAGE_NO_FULL_TOP;
    public static final Component FLOOR_PAGES_LOCKED_HINT;

    static {
        SPACE_SEPARATOR = Component.text("» ", NamedTextColor.GRAY);
        NO_SPACE_SEPARATOR = Component.text("»", NamedTextColor.GRAY);

        TELEPORT_CLICK = NO_SPACE_SEPARATOR
                .append(Component.space())
                .append(Component.text("Left", NamedTextColor.GREEN))
                .append(Component.space())
                .append(Component.text("click", NamedTextColor.GRAY))
                .append(Component.space())
                .append(Component.text("->", NamedTextColor.GRAY))
                .append(Component.space())
                .append(Component.text("teleport", NamedTextColor.GREEN));

        SELECT_CLICK = NO_SPACE_SEPARATOR
                .append(Component.space())
                .append(Component.text("Left", NamedTextColor.GREEN))
                .append(Component.space())
                .append(Component.text("click", NamedTextColor.GRAY))
                .append(Component.space())
                .append(Component.text("->", NamedTextColor.GRAY))
                .append(Component.space())
                .append(Component.text("edit", NamedTextColor.GREEN));

        DELETE_CLICK = NO_SPACE_SEPARATOR
                .append(Component.space())
                .append(Component.text("Right", NamedTextColor.RED))
                .append(Component.space())
                .append(Component.text("click", NamedTextColor.GRAY))
                .append(Component.space())
                .append(Component.text("->", NamedTextColor.GRAY))
                .append(Component.space())
                .append(Component.text("delete", NamedTextColor.RED));
        EMPTY_NAME = Messages.withPrefix(Component.text("An empty name is not allowed", NamedTextColor.RED));
        MISSING_MAP_SELECTION = Messages.withPrefix(
                Component.text("Please select a map to setup and try the command again", NamedTextColor.RED)
        );
        DISABLED_PAGE_MODE = Messages.withPrefix(
                Component.text("The page mode is now disabled", NamedTextColor.RED)
        );
        PAGE_MODE_ENABLED = Messages.withPrefix(
                Component.text("The page mode has been", NamedTextColor.GRAY)
                        .append(Component.space())
                        .append(Component.text("enabled", NamedTextColor.GREEN))
        );
        PAGE_MODE_DISABLED = Messages.withPrefix(
                Component.text("The page mode has been", NamedTextColor.GRAY)
                        .append(Component.space())
                        .append(Component.text("disabled", NamedTextColor.RED))
        );
        SURVIVOR_MODE_ENABLED = Messages.withPrefix(
                Component.text("The survivor mode has been", NamedTextColor.GRAY)
                        .append(Component.space())
                        .append(Component.text("enabled", NamedTextColor.GREEN))
        );
        SURVIVOR_MODE_DISABLED = Messages.withPrefix(
                Component.text("The survivor mode has been", NamedTextColor.GRAY)
                        .append(Component.space())
                        .append(Component.text("disabled", NamedTextColor.RED))
        );
        DUPLICATE_PAGE = Messages.withPrefix(
                Component.text("A page with this direction already exists at this position", NamedTextColor.RED)
        );
        CREEK_MODE_ENABLED = Messages.withPrefix(
                Component.text("The creek route mode has been", NamedTextColor.GRAY)
                        .append(Component.space())
                        .append(Component.text("enabled", NamedTextColor.GREEN))
        );
        CREEK_MODE_DISABLED = Messages.withPrefix(
                Component.text("The creek route mode has been", NamedTextColor.GRAY)
                        .append(Component.space())
                        .append(Component.text("disabled", NamedTextColor.RED))
        );
        NO_ACTIVE_CREEK_ROUTE = Messages.withPrefix(
                Component.text("Create or select a creek route first", NamedTextColor.RED)
        );
        NO_CREEK_POINT_TO_REMOVE = Messages.withPrefix(
                Component.text("The active creek route has no point to remove", NamedTextColor.RED)
        );
        CREEK_PAUSE_NEEDS_POINT = Messages.withPrefix(
                Component.text("Add a point to the creek route before setting its pauses", NamedTextColor.RED)
        );
        CREEK_END_PAUSE_NEEDS_TWO_POINTS = Messages.withPrefix(
                Component.text("The end pause needs a creek route with at least two points", NamedTextColor.RED)
        );
        CREEK_ROUTE_NOT_USABLE = Messages.withPrefix(
                Component.text("The creek route needs at least two points before the game uses it", NamedTextColor.RED)
        );
        CREEK_POINT_HINT = Messages.withPrefix(
                Component.text("Break a block to add a point on top of it, break it again to remove the point", NamedTextColor.GRAY)
        );
        FLOOR_PAGES_DISABLED = Messages.withPrefix(
                Component.text("This map does not allow floor pages. Set them up in the map overview first", NamedTextColor.RED)
        );
        FLOOR_PAGE_COVERED = Messages.withPrefix(
                Component.text("A floor page needs free space above the block", NamedTextColor.RED)
        );
        FLOOR_PAGE_NO_FULL_TOP = Messages.withPrefix(
                Component.text("A floor page needs a block with a full top surface", NamedTextColor.RED)
        );
        FLOOR_PAGES_LOCKED_HINT = Messages.withPrefix(
                Component.text("Floor pages are locked again. The existing ones stay saved, but the game skips them", NamedTextColor.GRAY)
        );
    }

    private SetupMessages() {
        throw new UnsupportedOperationException("This class cannot be instantiated");
    }

    /**
     * Creates a new {@link Component} instance with the content of an invalid face.
     *
     * @param face which should be displayed
     * @return the created component
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull Component getInvalidFace(@NotNull String face) {
        PreProcess facePreProcess = Tag.preProcessParsed(face);
        TagResolver faceTag = TagResolver.builder().tag("face", (_, _) -> facePreProcess).build();
        return Messages.withMini("<red>You are looking in an invalid direction! <gray>(<gold><face><gray>)", faceTag);
    }

    /**
     * Creates a new {@link Component} instance which informs the player to disable the given mode.
     *
     * @param mode which should be displayed
     * @return the created component
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull Component getModeInform(@NotNull String mode) {
        PreProcess modePreProcess = Tag.preProcessParsed(mode);
        TagResolver modeTag = TagResolver.builder().tag("mode", (_, _) -> modePreProcess).build();
        return Messages.withMiniPrefix("<gray>Don't forget to disable <mode> mode", modeTag);
    }

    /**
     * Creates a new {@link Component} instance which confirms that a creek route was created.
     *
     * @param name of the created route
     * @return the created component
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull Component getCreekRouteCreated(@NotNull String name) {
        return Messages.withMiniPrefix("<gray>Created creek route <gold><name>", nameTag(name));
    }

    /**
     * Creates a new {@link Component} instance which informs the player that the route name is taken.
     *
     * @param name which is already taken
     * @return the created component
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull Component getDuplicateCreekRoute(@NotNull String name) {
        return Messages.withMiniPrefix("<red>A creek route with the name <gold><name> <red>already exists", nameTag(name));
    }

    /**
     * Creates a new {@link Component} instance which confirms that a point was added to a creek route.
     *
     * @param name  of the route
     * @param count of points the route has now
     * @return the created component
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static @NotNull Component getCreekPointAdded(@NotNull String name, int count) {
        return Messages.withMiniPrefix("<gray>Added point <gold><count> <gray>to <gold><name>",
                nameTag(name), countTag(count));
    }

    /**
     * Creates a new {@link Component} instance which confirms that the last point of a creek route was removed.
     *
     * @param name  of the route
     * @param count of points the route has left
     * @return the created component
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static @NotNull Component getCreekPointRemoved(@NotNull String name, int count) {
        return Messages.withMiniPrefix("<gray>Removed the last point of <gold><name> <gray>(<gold><count> <gray>left)",
                nameTag(name), countTag(count));
    }

    /**
     * Creates a new {@link Component} instance which confirms that a certain point of a creek route was removed.
     *
     * @param name   of the route
     * @param number of the removed point, counting from 1
     * @param count  of points the route has left
     * @return the created component
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Component getCreekPointRemovedAt(@NotNull String name, int number, int count) {
        return Messages.withMiniPrefix("<gray>Removed point <gold><number> <gray>of <gold><name> <gray>(<gold><count> <gray>left)",
                nameTag(name), countTag(count),
                TagResolver.builder().tag("number", Tag.inserting(Component.text(number))).build());
    }

    /**
     * Creates a new {@link Component} instance which confirms that a creek route is now being edited.
     *
     * @param name of the selected route
     * @return the created component
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull Component getCreekRouteSelected(@NotNull String name) {
        return Messages.withMiniPrefix("<gray>Now editing creek route <gold><name>", nameTag(name));
    }

    /**
     * Creates a new {@link Component} instance which confirms that a creek route was deleted.
     *
     * @param name of the deleted route
     * @return the created component
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull Component getCreekRouteDeleted(@NotNull String name) {
        return Messages.withMiniPrefix("<gray>Deleted creek route <gold><name>", nameTag(name));
    }

    /**
     * Creates a new {@link Component} instance which confirms that a creek route is no longer edited.
     *
     * @param name  of the route
     * @param count of points the route has
     * @return the created component
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static @NotNull Component getCreekRouteFinished(@NotNull String name, int count) {
        return Messages.withMiniPrefix("<gray>Finished creek route <gold><name> <gray>(<gold><count> <gray>points)",
                nameTag(name), countTag(count));
    }

    /**
     * Creates a new {@link Component} instance which confirms the pauses of a creek route.
     *
     * @param name        of the route
     * @param startMillis pause at the start, in milliseconds
     * @param endMillis   pause at the end, in milliseconds
     * @return the created component
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    public static @NotNull Component getCreekPausesSet(@NotNull String name, int startMillis, int endMillis) {
        return Messages.withMiniPrefix(
                "<gray>Set the pauses of <gold><name><gray>: start <gold><start> s<gray>, end <gold><end> s",
                nameTag(name), secondsTag("start", startMillis), secondsTag("end", endMillis));
    }

    /**
     * Creates a new {@link Component} instance which confirms the start pause of a creek route.
     *
     * @param name        of the route
     * @param startMillis pause at the start, in milliseconds
     * @return the created component
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static @NotNull Component getCreekStartPauseSet(@NotNull String name, int startMillis) {
        return Messages.withMiniPrefix("<gray>Set the start pause of <gold><name> <gray>to <gold><start> s",
                nameTag(name), secondsTag("start", startMillis));
    }

    /**
     * Route names come from player input, so they are inserted as plain text instead of being parsed.
     */
    /**
     * Creates the message that a floor page would lie too close to another one.
     *
     * @param distance    the distance to the closest floor page
     * @param minDistance the distance the map asks for
     * @return the created component
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static @NotNull Component getFloorPageTooClose(double distance, double minDistance) {
        return Messages.withMiniPrefix(
                "<red>This floor page would be <gold><distance></gold> blocks from the next one, the map asks for at least <gold><min>",
                numberTag("distance", distance), numberTag("min", minDistance));
    }

    /**
     * Creates the line that shows how many floor pages the map has against its quota.
     *
     * @param floorPages how many floor pages the map has
     * @param totalPages how many pages the map has in total
     * @param maxFloor   how many floor pages the game will use at most
     * @param maxShare   the share the map allows
     * @return the created component, red if the quota is exceeded
     */
    @Contract(value = "_, _, _, _ -> new", pure = true)
    public static @NotNull Component getFloorPageQuota(int floorPages, int totalPages, int maxFloor, double maxShare) {
        TagResolver tags = TagResolver.resolver(
                TagResolver.builder().tag("floor", Tag.inserting(Component.text(floorPages))).build(),
                TagResolver.builder().tag("total", Tag.inserting(Component.text(totalPages))).build(),
                TagResolver.builder().tag("share", Tag.inserting(Component.text(Math.round(maxShare * 100)))).build()
        );
        if (floorPages <= maxFloor) {
            return Messages.withMiniPrefix("<gray>Floor pages: <gold><floor></gold> of <gold><total></gold> (max <gold><share>%</gold>)", tags);
        }
        return Messages.withMiniPrefix(
                "<red>Floor pages: <gold><floor></gold> of <gold><total></gold> (max <gold><share>%</gold>). The game only uses <gold><max></gold> of them",
                tags, TagResolver.builder().tag("max", Tag.inserting(Component.text(maxFloor))).build());
    }

    /**
     * Creates the message that a floor page was created.
     *
     * @param position the block the page lies on
     * @param rotation where the top edge of the page points
     * @return the created component
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static @NotNull Component getFloorPageCreated(@NotNull Point position, @NotNull Direction rotation) {
        String point = "%d, %d, %d".formatted(position.blockX(), position.blockY(), position.blockZ());
        return Messages.withMiniPrefix("<gray>Created floor page at <gold><point></gold> facing <green><rotation>",
                TagResolver.builder().tag("point", Tag.inserting(Component.text(point))).build(),
                TagResolver.builder().tag("rotation", Tag.inserting(Component.text(rotation.name()))).build());
    }

    /**
     * Creates the message that the floor page rules of the map were saved.
     *
     * @param rules the saved rules
     * @return the created component
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull Component getFloorPagesSet(@NotNull FloorPageRules rules) {
        return Messages.withMiniPrefix(
                "<gray>Floor pages allowed: at most <gold><share>%</gold> of all pages, at least <gold><distance></gold> blocks apart",
                TagResolver.builder().tag("share", Tag.inserting(Component.text(Math.round(rules.maxShare() * 100)))).build(),
                numberTag("distance", rules.minDistance()));
    }

    private static TagResolver nameTag(String name) {
        return TagResolver.builder().tag("name", Tag.inserting(Component.text(name))).build();
    }

    private static TagResolver numberTag(String key, double value) {
        String formatted = String.format(Locale.ROOT, "%.1f", value);
        return TagResolver.builder().tag(key, Tag.inserting(Component.text(formatted))).build();
    }

    private static TagResolver countTag(int count) {
        return TagResolver.builder().tag("count", Tag.inserting(Component.text(count))).build();
    }

    private static TagResolver secondsTag(String key, int millis) {
        String seconds = String.format(Locale.ROOT, "%.1f", millis / 1000.0D);
        return TagResolver.builder().tag(key, Tag.inserting(Component.text(seconds))).build();
    }

    /**
     * Returns a list that contains the given components which some additional empty components
     *
     * @param components to add
     * @return the list with the {@link Component}s
     */
    @Contract(value = "_ -> new", pure = true)
    public static List<Component> getLore(@NotNull Component... components) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.addAll(Arrays.asList(components));
        lore.add(Component.empty());
        return lore;
    }
}
