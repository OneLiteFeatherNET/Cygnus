package net.onelitefeather.cygnus.common.page;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Sorts out the floor pages a map may not use before a round gets its pages.
 * <p>
 * The setup only warns about the quota, so a map file can hold more floor pages than its rules
 * allow. The pages come as a set without an order, so the floor pages are sorted by position first:
 * every start of the same map then keeps the same ones. Of two floor pages on one block only the
 * first in that order stays. Wall pages always stay.
 * </p>
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.17.0
 */
public final class FloorPageFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(FloorPageFilter.class);
    private static final Comparator<PageResource> BY_POSITION = Comparator
            .comparingDouble((PageResource page) -> page.position().x())
            .thenComparingDouble(page -> page.position().y())
            .thenComparingDouble(page -> page.position().z())
            .thenComparingInt(page -> page.rotation() == null ? -1 : page.rotation().ordinal());

    private FloorPageFilter() {
        // Prevent instantiation
    }

    /**
     * Returns the pages the game may use under the given rules.
     *
     * @param pages the pages of the map
     * @param rules the rules for floor pages, or {@code null} if the map allows none
     * @return every wall page and the floor pages that follow the rules
     */
    public static Set<PageResource> filter(Set<PageResource> pages, @Nullable FloorPageRules rules) {
        Set<PageResource> result = new HashSet<>();
        List<PageResource> floorPages = new ArrayList<>();
        for (PageResource page : pages) {
            if (page.isFloor()) {
                floorPages.add(page);
            } else {
                result.add(page);
            }
        }
        if (floorPages.isEmpty()) return result;

        if (rules == null) {
            floorPages.forEach(page ->
                    LOGGER.warn("Skipping the floor page at {}: the map does not allow floor pages", page.position()));
            return result;
        }

        floorPages.sort(BY_POSITION);
        List<PageResource> spaced = new ArrayList<>();
        for (PageResource page : floorPages) {
            // A hand-edited file can hold two floor pages on one block, the setup never creates that
            if (spaced.stream().anyMatch(kept -> kept.position().samePoint(page.position()))) {
                LOGGER.warn("Skipping the floor page at {}: another floor page lies on the same block", page.position());
                continue;
            }
            if (PagePlacementRules.checkMap(rules, spaced, page) == PagePlacementRules.MapResult.TOO_CLOSE) {
                LOGGER.warn("Skipping the floor page at {}: it is closer than {} blocks to another floor page",
                        page.position(), rules.minDistance());
                continue;
            }
            spaced.add(page);
        }

        int allowed = PagePlacementRules.maxFloorPages(rules, result.size() + spaced.size());
        for (int i = 0; i < spaced.size(); i++) {
            PageResource page = spaced.get(i);
            if (i < allowed) {
                result.add(page);
            } else {
                LOGGER.warn("Skipping the floor page at {}: the map allows at most {} floor pages", page.position(), allowed);
            }
        }
        return result;
    }
}
