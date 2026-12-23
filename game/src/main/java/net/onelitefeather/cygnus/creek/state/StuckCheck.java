package net.onelitefeather.cygnus.creek.state;

import net.minestom.server.coordinate.Pos;

/**
 * Notices when the creek wants to walk but hardly gets anywhere.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.21.0
 */
final class StuckCheck {

    /** How close together two places count as the same one to be stuck in, in blocks. */
    static final double SAME_PLACE = 2.0D;

    private final double progress;
    private Pos lastPlace;
    private long since;
    private Pos stuckAt;
    private int stuckCount;

    /**
     * Sets up the check.
     *
     * @param progress how far the creek has to get to count as moving, in blocks
     */
    StuckCheck(double progress) {
        this.progress = progress;
        this.lastPlace = Pos.ZERO;
        this.stuckAt = Pos.ZERO;
    }

    /**
     * Starts over from where the creek is now, for example while it stands still on purpose.
     *
     * @param ctx the current step
     */
    void restart(CreekContext ctx) {
        this.lastPlace = ctx.body().position();
        this.since = ctx.now();
    }

    /**
     * Tells whether the creek has hardly moved for too long.
     *
     * @param ctx      the current step
     * @param patience how long it may take to get anywhere, in milliseconds
     * @return {@code true} if it is stuck
     */
    boolean isStuck(CreekContext ctx, long patience) {
        if (ctx.body().position().distance(this.lastPlace) >= this.progress) this.restart(ctx);
        return ctx.now() - this.since >= patience;
    }

    /**
     * Counts how often the creek got stuck in this place, starting over in a new one.
     *
     * @param here where it is stuck
     * @return the count, this time included
     */
    int countAt(Pos here) {
        if (here.distance(this.stuckAt) > SAME_PLACE) {
            this.stuckAt = here;
            this.stuckCount = 0;
        }
        return ++this.stuckCount;
    }
}
