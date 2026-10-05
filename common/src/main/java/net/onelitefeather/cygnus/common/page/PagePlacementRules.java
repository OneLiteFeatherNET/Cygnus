package net.onelitefeather.cygnus.common.page;

import net.minestom.server.coordinate.Point;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.OptionalDouble;

/**
 * The rules a floor page has to follow, shared by the setup, the loading of a map and anything
 * else that puts a page on the floor.
 * <p>
 * The block rules need the world, the map rules only need the pages, so they are two checks. Both
 * name the reason a spot fails, so the caller can tell the builder or write it to the log.
 * </p>
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.17.0
 */
public final class PagePlacementRules {

    /**
     * Keeps a share like {@code 0.29} of {@code 100} pages from rounding down to 28, since the
     * product is {@code 28.999...} in floating point.
     */
    private static final double QUOTA_EPSILON = 1e-9;

    /**
     * The outcome of the block rules.
     */
    public enum BlockResult {
        OK,
        COVERED,
        NO_FULL_TOP
    }

    /**
     * The outcome of the map rules.
     */
    public enum MapResult {
        OK,
        DISABLED,
        TOO_CLOSE
    }

    private PagePlacementRules() {
        // Prevent instantiation
    }

    /**
     * Checks whether a floor page can lie on top of the given block.
     *
     * @param target the block the page lies on
     * @param above  the block right above it
     * @return {@link BlockResult#OK}, or the reason the spot does not work
     */
    public static BlockResult checkBlock(Block target, Block above) {
        if (!above.isAir()) return BlockResult.COVERED;
        if (!target.collisionShape().isFaceFull(BlockFace.TOP)) return BlockResult.NO_FULL_TOP;
        return BlockResult.OK;
    }

    /**
     * Checks whether the map allows a floor page at the candidate's spot.
     *
     * @param rules     the rules of the map, or {@code null} if it allows no floor pages
     * @param existing  the pages the map already has
     * @param candidate the floor page to check
     * @return {@link MapResult#OK}, or the reason the page is not allowed
     */
    public static MapResult checkMap(@Nullable FloorPageRules rules, Collection<PageResource> existing, PageResource candidate) {
        if (rules == null) return MapResult.DISABLED;
        OptionalDouble nearest = nearestFloorPage(existing, candidate.position());
        if (nearest.isPresent() && nearest.getAsDouble() < rules.minDistance()) return MapResult.TOO_CLOSE;
        return MapResult.OK;
    }

    /**
     * Returns the distance from the given position to the closest floor page.
     *
     * @param pages    the pages to look through; wall pages are skipped
     * @param position the position to measure from
     * @return the distance in blocks, or empty if there is no floor page
     */
    public static OptionalDouble nearestFloorPage(Collection<PageResource> pages, Point position) {
        return pages.stream()
                .filter(PageResource::isFloor)
                .mapToDouble(page -> page.position().distance(position))
                .min();
    }

    /**
     * Counts the floor pages among the given pages.
     *
     * @param pages the pages to count
     * @return how many of them lie on the floor
     */
    public static int countFloorPages(Collection<PageResource> pages) {
        return (int) pages.stream().filter(PageResource::isFloor).count();
    }

    /**
     * Returns how many floor pages a map with the given number of pages may use.
     *
     * @param rules      the rules of the map
     * @param totalPages all pages of the map, wall pages included
     * @return the largest allowed number of floor pages
     */
    public static int maxFloorPages(FloorPageRules rules, int totalPages) {
        return (int) Math.floor(rules.maxShare() * totalPages + QUOTA_EPSILON);
    }
}
