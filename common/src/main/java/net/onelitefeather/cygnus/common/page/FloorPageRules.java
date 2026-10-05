package net.onelitefeather.cygnus.common.page;

import net.minestom.server.utils.validate.Check;

/**
 * The rules a map sets for its floor pages, read from the {@code floorPages} block of its
 * {@code map.json}. A map without the block does not allow floor pages at all.
 * <p>
 * Unlike the atmosphere, wrong values are rejected rather than clamped: a share or distance the
 * builder did not mean would quietly change which pages the game uses.
 * </p>
 *
 * @param maxShare    the largest part of all pages that may be floor pages, in {@code (0, 1]}
 * @param minDistance how many blocks two floor pages stay apart at least, {@code 0} or more
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.17.0
 */
public record FloorPageRules(double maxShare, double minDistance) {

    /**
     * Creates the rules and checks their values.
     */
    public FloorPageRules {
        Check.argCondition(!(maxShare > 0 && maxShare <= 1), "maxShare must be in (0, 1], got " + maxShare);
        Check.argCondition(!(minDistance >= 0) || Double.isInfinite(minDistance),
                "minDistance must be a finite value of at least 0, got " + minDistance);
    }
}
