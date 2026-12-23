package net.onelitefeather.cygnus.creek.state;

import net.minestom.server.coordinate.Pos;
import net.onelitefeather.cygnus.common.config.CreekConfig;
import net.onelitefeather.cygnus.creek.body.CreekBody;
import net.onelitefeather.cygnus.creek.dread.HuntEnd;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The creek chases one survivor, but only moves while they are not looking at it. In the hunter
 * mood it keeps creeping on slowly while watched.
 * <p>
 * Look at it and it freezes. Let it get close enough, with nothing in between, and you are caught. The hunt is over after a
 * catch, when time runs out or when the survivor is gone. However it ends, the survivor's breather
 * in {@link HuntCooldowns} starts.
 * </p>
 *
 * @author theEvilReaper
 * @version 1.1.0
 * @since 2.15.0
 */
public final class HuntState implements CreekState {

    /** How close to the survivor the creek lands after a shortcut, at the least, in blocks. */
    static final double NEAR_MIN = 6.0D;

    /** How close to the survivor the creek lands after a shortcut, at the most, in blocks. */
    static final double NEAR_MAX = 10.0D;

    /**
     * How far the creek has to get to count as getting anywhere, in blocks. Wide enough that pacing
     * up and down in front of an obstacle does not count.
     */
    static final double PROGRESS = 3.0D;

    private final UUID target;
    private final long endsAt;
    private Pos progressAt = Pos.ZERO;
    private long progressSince;
    private @Nullable HuntEnd end;

    /**
     * Sets up the hunt.
     *
     * @param target the survivor being hunted
     * @param endsAt when the hunt is over, in milliseconds
     */
    public HuntState(UUID target, long endsAt) {
        this.target = target;
        this.endsAt = endsAt;
    }

    /**
     * Starts a hunt that lasts {@code huntMaxSeconds}.
     *
     * @param target the survivor to hunt
     * @param ctx    the current step
     * @return the state
     */
    static HuntState starting(UUID target, CreekContext ctx) {
        return new HuntState(target, ctx.now() + ctx.config().hunt().maxSeconds() * 1000L);
    }

    /**
     * Tells who is being hunted.
     *
     * @return the survivor's id
     */
    public UUID target() {
        return this.target;
    }

    /**
     * Tells when the hunt is over.
     *
     * @return the time in milliseconds
     */
    public long endsAt() {
        return this.endsAt;
    }

    /**
     * Tells how the hunt ended.
     *
     * @return the reason, or {@code null} while the hunt goes on or when it was cut short from outside
     * @since 2.15.0
     */
    public @Nullable HuntEnd end() {
        return this.end;
    }

    @Override
    public void enter(CreekContext ctx) {
        CreekBody body = ctx.body();
        body.showTo(Set.of(this.target));
        body.setAggressive(true);
        body.setFrozen(false);
        this.markProgress(ctx.now(), body.position());
    }

    @Override
    public CreekState tick(CreekContext ctx) {
        Optional<SurvivorView> found = ctx.survivor(this.target);
        if (found.isEmpty()) return this.over(ctx, HuntEnd.GONE);

        SurvivorView view = found.get();
        if (ctx.timeUp(this.endsAt, view)) return this.over(ctx, HuntEnd.TIMEOUT);

        CreekConfig config = ctx.config();
        CreekBody body = ctx.body();

        if (view.seesCreek()) {
            double creep = ctx.tuning().watchedHuntSpeed();
            if (creep > 0.0D) {
                // The hunter keeps creeping on. It still only catches once the survivor looks away.
                body.setFrozen(false);
                body.lookAt(view.eyes());
                body.moveTo(view.position(), creep);
                this.markProgress(ctx.now(), body.position());
                return this;
            }
            body.setFrozen(true);
            body.stop();
            this.markProgress(ctx.now(), body.position());
            return this;
        }
        body.setFrozen(false);

        Pos here = body.position();
        if (here.distance(view.position()) <= config.hunt().catchDistance() && view.inSight()) {
            ctx.actions().caught(this.target);
            return this.over(ctx, HuntEnd.CAUGHT);
        }

        // Measured by his own way, not by the distance to the survivor: outrunning him is not him being stuck.
        if (here.distance(this.progressAt) >= PROGRESS) {
            this.markProgress(ctx.now(), here);
        } else if (ctx.now() - this.progressSince >= ctx.tuning().stuckMillis()) {
            this.shortcut(ctx, view);
            return this;
        }

        body.lookAt(view.eyes());
        body.moveTo(view.position(), ctx.tuning().huntSpeed());
        return this;
    }

    /**
     * Ends the hunt and starts the survivor's breather.
     */
    private CreekState over(CreekContext ctx, HuntEnd how) {
        this.end = how;
        ctx.hunts().ended(this.target, ctx.now());
        return DoneState.INSTANCE;
    }

    /**
     * When walking there gets the creek nowhere, it jumps close to the survivor instead, out of their view.
     */
    private void shortcut(CreekContext ctx, SurvivorView view) {
        ctx.spots()
                .beside(view.position(), NEAR_MIN, NEAR_MAX, ctx.config().stalk().minAngle(), 180.0D,
                        List.of(view.eyes()), NEAR_MIN, ctx.random())
                .ifPresent(ctx.body()::teleport);
        this.markProgress(ctx.now(), ctx.body().position());
    }

    private void markProgress(long now, Pos here) {
        this.progressAt = here;
        this.progressSince = now;
    }
}
