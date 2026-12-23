package net.onelitefeather.cygnus.creek.state;

import net.minestom.server.coordinate.Pos;
import net.onelitefeather.cygnus.common.config.CreekConfig;
import net.onelitefeather.cygnus.creek.body.CreekBody;
import net.onelitefeather.cygnus.creek.world.RouteStep;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The creek on its rounds: it walks its routes, and every survivor can see it.
 * <p>
 * It stares at anyone who comes too close and then stuns them or flings them away, unless they get
 * behind a wall in time. Spotted from afar, it only stops and looks back. At a dead end, or when it
 * is stuck for good, it may vanish and turn up somewhere else.
 * </p>
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.15.0
 */
public final class PatrolState implements CreekState {

    /** How long it stares at the chosen survivor before anything happens, in milliseconds. */
    public static final long STARE_MILLIS = 1500L;

    /** How close counts as having reached a waypoint, in blocks. */
    static final double ARRIVED = 2.0D;

    /** How far it has to get to count as moving at all, in blocks. */
    static final double PROGRESS = 0.5D;

    /** How often it may get stuck in the same place before it turns up somewhere else. */
    static final int MAX_STUCK = 3;

    /** How close together two places count as the same one to be stuck in, in blocks. */
    static final double SAME_PLACE = 2.0D;

    private final Stare stare = new Stare();
    private @Nullable RouteStep goal;
    private boolean watched;
    private long pausedUntil;
    private long restingUntil;
    private Pos progressAt = Pos.ZERO;
    private long progressSince;
    private Pos stuckAt = Pos.ZERO;
    private int stuckCount;
    private Set<UUID> shownTo = Set.of();
    /**
     * Tells who the creek is staring at right now.
     *
     * @return the survivor's id, or empty while it stares at nobody
     */
    public Optional<UUID> staring() {
        return this.stare.target();
    }

    /**
     * Tells when the creek may pick someone out again.
     *
     * @return the time in milliseconds
     */
    public long selectAllowedAt() {
        return this.stare.allowedAt();
    }

    @Override
    public void enter(CreekContext ctx) {
        CreekBody body = ctx.body();
        body.setAggressive(false);
        body.setFrozen(false);
        this.showToSurvivors(ctx);
        this.markProgress(ctx.now(), body.position());
    }

    @Override
    public CreekState tick(CreekContext ctx) {
        CreekBody body = ctx.body();
        Pos here = body.position();
        this.showToSurvivors(ctx);

        if (this.isStaring(ctx, here) || this.isLookingBack(ctx)) return this;

        RouteStep reached = this.takeReached(here);
        if (reached != null) {
            if (this.vanishesAt(ctx, reached)) {
                ctx.actions().vanished(here);
                // Gone for as long as it would have rested here, then back somewhere else.
                return new VanishState(ctx.now() + reached.pauseMillis());
            }
            this.restingUntil = ctx.now() + this.restMillis(ctx, reached);
        }
        if (ctx.now() < this.restingUntil) {
            body.stop();
            return this;
        }

        if (this.goal != null && this.isStuck(ctx, here)) {
            boolean forGood = this.countStuck(here) >= MAX_STUCK;
            if (forGood && !this.watched) return new VanishState(ctx.now());
            // The route may offer the same point again, and without stopping first the body would
            // stick to the way that just failed.
            body.stop();
            this.goal = null;
        }
        this.walk(ctx, here);
        return this;
    }

    /**
     * Runs the stare, which goes before everything else.
     *
     * @return {@code true} while it stares at someone
     */
    private boolean isStaring(CreekContext ctx, Pos here) {
        Stare.Step step = this.stare.tick(ctx);
        if (step == Stare.Step.NONE) return false;
        // Standing still on purpose is not being stuck.
        this.markProgress(ctx.now(), here);
        if (step == Stare.Step.STARING) return true;
        // They are most likely still looking at it. Walk on rather than stop again to look back.
        this.watched = true;
        return false;
    }

    /**
     * Remembers whether anyone sees the creek, and lets it look back at them at first.
     *
     * @return {@code true} while it is looking back
     */
    private boolean isLookingBack(CreekContext ctx) {
        Optional<SurvivorView> watcher = ctx.survivors().stream().filter(SurvivorView::seesCreek).findFirst();
        if (watcher.isPresent()) return this.pause(ctx, watcher.get());
        this.watched = false;
        return false;
    }

    /**
     * Gives up the goal once the creek is there.
     *
     * @return the point it reached, or {@code null} if it is still on its way
     */
    private @Nullable RouteStep takeReached(Pos here) {
        RouteStep current = this.goal;
        if (current == null || here.distance(current.target()) >= ARRIVED) return null;
        this.goal = null;
        return current;
    }

    private boolean vanishesAt(CreekContext ctx, RouteStep reached) {
        return reached.deadEnd() && ctx.random().nextDouble() < ctx.tuning().deadEndVanishChance();
    }

    /**
     * Walks on towards the goal, or to the next point of the route if there is none.
     */
    private void walk(CreekContext ctx, Pos here) {
        if (this.goal == null) {
            this.goal = ctx.route().next(here, _ -> true, ctx.random()).orElse(null);
            this.markProgress(ctx.now(), here);
        }
        RouteStep next = this.goal;
        if (next == null) {
            ctx.body().stop();
        } else {
            ctx.body().moveTo(next.target(), ctx.config().wander().speed());
        }
    }

    /**
     * Stops and looks back for a moment when someone spots the creek from afar.
     *
     * @return {@code true} while it is looking back
     */
    private boolean pause(CreekContext ctx, SurvivorView watcher) {
        if (!this.watched) {
            this.watched = true;
            this.pausedUntil = ctx.now() + ctx.config().wander().pauseMillis();
        }
        if (ctx.now() >= this.pausedUntil) return false;

        ctx.body().stop();
        ctx.body().lookAt(watcher.eyes());
        // Keep heading for the same point. Dropping it made the route hand out the next one, so the
        // creek skipped points or turned around. Standing still on purpose is not being stuck.
        this.markProgress(ctx.now(), ctx.body().position());
        return true;
    }

    /**
     * How long to rest at the point just reached: the route's pause, or a random stop if that
     * is longer.
     */
    private long restMillis(CreekContext ctx, RouteStep reached) {
        CreekConfig config = ctx.config();
        int rest = reached.pauseMillis();
        if (config.wander().stopChance() > 0.0D && ctx.random().nextDouble() < config.wander().stopChance()) {
            int spread = config.wander().stopMaxMillis() - config.wander().stopMinMillis();
            rest = Math.max(rest, config.wander().stopMinMillis() + ctx.random().nextInt(spread + 1));
        }
        return rest;
    }

    /**
     * Tells whether the creek has hardly moved for too long.
     */
    private boolean isStuck(CreekContext ctx, Pos here) {
        if (here.distance(this.progressAt) >= PROGRESS) this.markProgress(ctx.now(), here);
        return ctx.now() - this.progressSince >= ctx.config().stuckMillis();
    }

    /**
     * Counts how often the creek got stuck in this place, starting over in a new one.
     */
    private int countStuck(Pos here) {
        if (here.distance(this.stuckAt) > SAME_PLACE) {
            this.stuckAt = here;
            this.stuckCount = 0;
        }
        return ++this.stuckCount;
    }

    /**
     * Shows the creek to exactly the current survivors. Anyone who stops being one (dead, or now
     * the slender) loses sight of it right away.
     */
    private void showToSurvivors(CreekContext ctx) {
        // Compared first without building a set, since the survivors stay the same almost every step.
        if (this.showsExactly(ctx.survivors())) return;
        this.shownTo = ctx.survivorIds();
        ctx.body().showTo(this.shownTo);
    }

    private boolean showsExactly(List<SurvivorView> survivors) {
        if (survivors.size() != this.shownTo.size()) return false;
        for (SurvivorView view : survivors) {
            if (!this.shownTo.contains(view.id())) return false;
        }
        return true;
    }

    private void markProgress(long now, Pos here) {
        this.progressAt = here;
        this.progressSince = now;
    }
}
