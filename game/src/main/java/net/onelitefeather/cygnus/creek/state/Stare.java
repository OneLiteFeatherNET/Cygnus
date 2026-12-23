package net.onelitefeather.cygnus.creek.state;

import net.minestom.server.coordinate.Pos;
import net.onelitefeather.cygnus.creek.body.CreekBody;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * How the patrolling creek picks someone out: it stares at them for
 * {@link PatrolState#STARE_MILLIS}, and then the consequence hits them.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.21.0
 */
final class Stare {

    /** How close a survivor has to come before the creek picks them out, in blocks. */
    static final double SELECT_RADIUS = 4.0D;

    /** How long between two heartbeats during the stare, in milliseconds. */
    static final long BEAT_MILLIS = 500L;

    /** How long it leaves everyone alone after picking someone out, in milliseconds. */
    static final long COOLDOWN_MILLIS = 10_000L;

    private @Nullable UUID target;
    private long startedAt;
    private int nextBeat;
    private long allowedAt;

    /**
     * What came of a step.
     */
    enum Step {
        /** It stares at nobody. */
        NONE,
        /** It is staring at someone. */
        STARING,
        /** The stare is over and the consequence hit them. */
        DONE
    }

    /**
     * Tells who the creek is staring at right now.
     *
     * @return the survivor's id, or empty while it stares at nobody
     */
    Optional<UUID> target() {
        return Optional.ofNullable(this.target);
    }

    /**
     * Tells when the creek may pick someone out again.
     *
     * @return the time in milliseconds
     */
    long allowedAt() {
        return this.allowedAt;
    }

    /**
     * Runs one step: goes on with the stare, or picks someone out if there is none.
     *
     * @param ctx the current step
     * @return what came of it
     */
    Step tick(CreekContext ctx) {
        UUID current = this.target;
        if (current != null) {
            Optional<SurvivorView> view = ctx.survivor(current);
            if (view.isPresent() && view.get().inSight()) return this.hold(ctx, view.get());
            // They left or ducked behind a wall in time. No cooldown starts, so anyone still in
            // sight may be picked out right away.
            this.end(ctx);
            if (view.isPresent()) ctx.actions().stareBroken(current);
        }
        if (ctx.now() < this.allowedAt) return Step.NONE;
        SurvivorView nearest = nearest(ctx);
        if (nearest == null) return Step.NONE;
        this.begin(ctx, nearest);
        return Step.STARING;
    }

    private void begin(CreekContext ctx, SurvivorView view) {
        this.target = view.id();
        this.startedAt = ctx.now();
        this.nextBeat = 0;
        ctx.body().setAggressive(true);
        this.lookAt(ctx, view);
    }

    private Step hold(CreekContext ctx, SurvivorView view) {
        if (ctx.now() < this.startedAt + PatrolState.STARE_MILLIS) {
            this.lookAt(ctx, view);
            return Step.STARING;
        }
        this.end(ctx);
        this.allowedAt = ctx.now() + COOLDOWN_MILLIS;
        ctx.actions().selected(view.id());
        return Step.DONE;
    }

    private void lookAt(CreekContext ctx, SurvivorView view) {
        CreekBody body = ctx.body();
        body.stop();
        body.lookAt(view.eyes());
        if (ctx.now() < this.startedAt + this.nextBeat * BEAT_MILLIS) return;
        ctx.actions().stareBeat(view.id(), this.nextBeat);
        this.nextBeat++;
    }

    private void end(CreekContext ctx) {
        this.target = null;
        ctx.body().setAggressive(false);
    }

    /**
     * Finds the closest survivor within {@link #SELECT_RADIUS} with nothing in between.
     */
    private static @Nullable SurvivorView nearest(CreekContext ctx) {
        Pos here = ctx.body().position();
        SurvivorView nearest = null;
        double best = SELECT_RADIUS;
        for (SurvivorView view : ctx.survivors()) {
            if (!view.inSight() || view.spared()) continue;
            double distance = view.position().distance(here);
            if (distance > best) continue;
            best = distance;
            nearest = view;
        }
        return nearest;
    }
}
