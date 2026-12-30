package net.onelitefeather.cygnus.creek;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.onelitefeather.cygnus.creek.body.CreekBody;
import net.onelitefeather.cygnus.creek.dread.HuntEnd;
import net.onelitefeather.cygnus.creek.state.CreekActions;
import net.onelitefeather.cygnus.creek.state.CreekContext;
import net.onelitefeather.cygnus.creek.state.CreekMood;
import net.onelitefeather.cygnus.creek.state.CreekState;
import net.onelitefeather.cygnus.creek.state.HuntState;
import net.onelitefeather.cygnus.creek.state.PatrolState;
import net.onelitefeather.cygnus.creek.state.StalkState;
import net.onelitefeather.cygnus.creek.state.SurvivorView;
import net.onelitefeather.cygnus.creek.state.VanishState;
import net.onelitefeather.cygnus.creek.world.CreekSight;
import net.onelitefeather.cygnus.creek.world.RouteProvider;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * One creek in the round: its body, what it is doing right now, and the step that moves it on.
 * <p>
 * The patrolling creek is one of these, and so is every variant. Each step it fills in who can see
 * it in the shared snapshot of the survivors and lets its current state decide what happens next.
 * </p>
 *
 * @author theEvilReaper
 * @version 1.2.0
 * @since 2.15.0
 */
final class Creek {

    /**
     * How close a survivor has to be before the line of sight to them is checked, in blocks. Only
     * picking someone out and catching them need it, and both happen well within this.
     */
    static final double SIGHT_CHECK_DISTANCE = 8.0D;

    private final CreekBody body;
    private final RouteProvider route;
    private final CreekRound round;
    private CreekState state;
    private Set<UUID> seenLastStep = Set.of();
    private boolean entered;
    private volatile @Nullable CreekSight boostedSight;
    private @Nullable HuntState huntState;

    /**
     * Sets up a creek.
     *
     * @param body    its body in the world
     * @param route   its own walker along the routes
     * @param round   what it shares with every other creek of the round
     * @param initial the state it starts in
     */
    Creek(CreekBody body, RouteProvider route, CreekRound round, CreekState initial) {
        this.body = body;
        this.route = route;
        this.round = round;
        this.state = initial;
    }

    /**
     * Runs one step.
     *
     * @param survivors the survivors of this step
     * @param now       the current time in milliseconds
     */
    void tick(SurvivorSnapshot survivors, long now) {
        this.tick(survivors, Set.of(), now);
    }

    /**
     * Runs one step, leaving some survivors out of it. The patrolling creek uses this for everyone
     * who is haunted by a variant: they do not see it, and it does not pick them out.
     *
     * @param survivors the survivors of this step
     * @param ignored   the survivors this creek leaves alone in this step
     * @param now       the current time in milliseconds
     */
    void tick(SurvivorSnapshot survivors, Set<UUID> ignored, long now) {
        CreekContext ctx = this.context(survivors, ignored, now);
        this.reportSightings(ctx.survivors());
        if (!this.entered) {
            this.state.enter(ctx);
            this.entered = true;
            // A hunt the creek starts in may be over within this very step.
            this.syncHunt(HuntEnd.TIMEOUT);
        }
        CreekState next = this.state.tick(ctx);
        if (next != this.state) this.switchTo(next, ctx);
        this.syncHunt(HuntEnd.TIMEOUT);
        // Reported after the step, so a stalk that just ended or turned into a hunt is not counted.
        if (this.state instanceof StalkState stalk) this.round.witness().stalked(stalk.target());
    }

    /**
     * Sends the creek away for the rest of the round. Calling it again changes nothing.
     *
     * @param survivors the survivors of this step
     * @param now       the current time in milliseconds
     */
    void vanishForGood(SurvivorSnapshot survivors, long now) {
        CreekContext ctx = this.context(survivors, Set.of(), now);
        if (this.state instanceof VanishState vanish && vanish.isForever()) return;
        // The state it had so far is never entered now, and never needs to be.
        this.entered = true;
        this.switchTo(VanishState.forever(), ctx);
        this.syncHunt(HuntEnd.SENT_AWAY);
    }

    /**
     * Tells the witness when the survivor this creek hunts changes: a hunt that starts, one that
     * ends, or a switch to another target. Called after every step, so each hunt is reported once.
     *
     * @param otherwise how a hunt ended that did not say so itself; the state a hunt leaves behind
     *                  knows whether it was a catch, a timeout or the survivor being gone
     */
    private void syncHunt(HuntEnd otherwise) {
        HuntState hunt = this.state instanceof HuntState current ? current : null;
        HuntState ended = this.huntState;
        UUID now = hunt == null ? null : hunt.target();
        UUID before = ended == null ? null : ended.target();
        if (Objects.equals(now, before)) return;
        this.huntState = hunt;
        if (ended != null) {
            HuntEnd how = ended.end() != null ? ended.end() : otherwise;
            this.round.witness().huntEnded(before, how);
        }
        if (now != null) this.round.witness().hunted(now);
    }

    /**
     * Tells the witness about everyone who has just spotted this creek. Only the moment it comes
     * into view counts; staring at it to hold it still is the survivor's defence, not a new scare.
     *
     * @param noticed the survivors this creek pays attention to in this step
     */
    private void reportSightings(List<SurvivorView> noticed) {
        // Nobody sees the creek in most steps, so the set is only made once someone does.
        Set<UUID> seen = Set.of();
        for (SurvivorView view : noticed) {
            if (!view.seesCreek()) continue;
            if (seen.isEmpty()) seen = new HashSet<>();
            seen.add(view.id());
            if (!this.seenLastStep.contains(view.id())) this.round.witness().sighted(view.id());
        }
        this.seenLastStep = seen;
    }

    /**
     * Fills in who sees this creek and builds the context for the states.
     */
    private CreekContext context(SurvivorSnapshot survivors, Set<UUID> ignored, long now) {
        List<SurvivorView> views = this.views(survivors);
        List<SurvivorView> noticed = ignored.isEmpty() ? views
                : views.stream().filter(view -> !ignored.contains(view.id())).toList();
        return new CreekContext(now, noticed, this.body, this.route, this.round.spots(),
                new Actions(this.round, survivors, ignored, this.body, now),
                this.round.config(), this.round.settings(), this.round.random(), this.round.hunts(), this.round.tuning().get());
    }

    /**
     * Tells for every survivor whether they see this creek, and whether any block stands between
     * them.
     * <p>
     * A survivor only counts as seeing the creek if it is shown to them at all. A variant is hidden
     * from everyone but its target, so the others must not be able to scare it off.
     * </p>
     * <p>
     * Whether a block stands in between is only worked out within {@link #SIGHT_CHECK_DISTANCE}.
     * Anyone farther away who does not see the creek counts as not having it in sight, and so does
     * anyone it is hidden from.
     * </p>
     *
     * @param survivors the survivors of this step
     * @return one view per survivor
     */
    List<SurvivorView> views(SurvivorSnapshot survivors) {
        List<Player> players = survivors.players();
        List<SurvivorView> base = survivors.views();
        List<SurvivorView> views = new ArrayList<>(players.size());
        double reach = Math.max(SIGHT_CHECK_DISTANCE, this.round.config().hunt().catchDistance());
        for (int index = 0; index < players.size(); index++) {
            Player survivor = players.get(index);
            boolean shown = this.body.isVisibleTo(survivor.getUuid());
            boolean facing = shown && this.sight().faces(survivor, this.body.entity());
            // Before its first step the creek is not shown to anyone yet, but may already catch someone.
            boolean near = (shown || !this.entered) && this.closeEnough(base.get(index), reach);
            // The ray is the expensive part, so it runs once at most and answers both questions.
            boolean inSight = (facing || near) && this.sight().clear(survivor, this.body.entity());
            views.add(base.get(index).withSight(facing && inSight, inSight));
        }
        return views;
    }

    /**
     * Tells whether a survivor saw this creek in the last step.
     *
     * @param survivor the survivor's id
     * @return {@code true} if they saw it and it is still shown to them
     */
    boolean isWatchedBy(UUID survivor) {
        return this.seenLastStep.contains(survivor) && this.body.isVisibleTo(survivor);
    }

    /**
     * Tells whether this creek is staring at a survivor it picked out.
     *
     * @param survivor the survivor's id
     * @return {@code true} while the stare lasts
     */
    boolean isStaringAt(UUID survivor) {
        return this.state instanceof PatrolState patrol && patrol.staring().filter(survivor::equals).isPresent();
    }

    /**
     * Tells whether a survivor would see this creek if it was shown to them.
     *
     * @param survivor the survivor
     * @return {@code true} if they look at where it is
     */
    boolean isInViewOf(Player survivor) {
        return this.sight().sees(survivor, this.body.entity());
    }

    private boolean closeEnough(SurvivorView view, double reach) {
        return view.position().distance(this.body.position()) <= reach;
    }

    /**
     * Lets survivors notice this creek with another sight, or with the round's again.
     *
     * @param sight the sight to use instead of the round's, or {@code null} for the round's
     */
    void boost(@Nullable CreekSight sight) {
        this.boostedSight = sight;
    }

    /**
     * The sight survivors notice this creek with right now.
     *
     * @return the boosted sight while there is one, the round's otherwise
     */
    CreekSight sight() {
        CreekSight boosted = this.boostedSight;
        return boosted != null ? boosted : this.round.sight();
    }

    CreekState state() {
        return this.state;
    }

    CreekBody body() {
        return this.body;
    }

    RouteProvider route() {
        return this.route;
    }

    void remove() {
        HuntState ended = this.huntState;
        this.huntState = null;
        if (ended != null) this.round.witness().huntEnded(ended.target(), HuntEnd.REMOVED);
        this.body.remove();
    }

    private void switchTo(CreekState next, CreekContext ctx) {
        this.state = next;
        next.enter(ctx);
    }

    /**
     * Applies the consequences to the survivors of one step. Anyone who is no longer among them is
     * left alone, and so is everyone this creek ignores in that step.
     *
     * @param round     what the creek shares with the others of the round
     * @param survivors the survivors of the step
     * @param ignored   the survivors the creek leaves alone in the step
     * @param body      the creek's body
     * @param now       the time of the step in milliseconds
     */
    private record Actions(CreekRound round, SurvivorSnapshot survivors, Set<UUID> ignored, CreekBody body, long now)
            implements CreekActions {

        @Override
        public void caught(UUID survivor) {
            this.with(survivor, player -> {
                this.round.consequence().apply(player);
                this.round.witness().caught(survivor);
            });
        }

        @Override
        public void selected(UUID survivor) {
            this.with(survivor, player -> {
                boolean teleported = this.round.tuning().get().mood() == CreekMood.TRICKSTER
                        && this.round.stareTrick().perform(player);
                if (!teleported) this.round.patrol().selected(player, this::eyes, this.survivors.players());
                this.round.marks().stared(player, this.now);
                this.round.witness().selected(survivor);
            });
        }

        @Override
        public void spotted(UUID survivor) {
            this.with(survivor, player -> this.round.marks().spotted(player, this.now));
        }

        @Override
        public void decoy(UUID survivor, Pos where) {
            this.with(survivor, player -> this.round.decoys().spawn(player, where, this.now));
        }

        @Override
        public void stareBeat(UUID survivor, int beat) {
            this.with(survivor, player -> this.round.patrol().stareBeat(player, beat, this.body.position()));
        }

        @Override
        public void stareBroken(UUID survivor) {
            this.with(survivor, this.round.patrol()::stareBroken);
        }

        @Override
        public void stalkSound(UUID survivor, double progress) {
            this.with(survivor, player -> this.round.stalk().play(player, this.body.position(), progress));
        }

        @Override
        public void vanished(Pos where) {
            // Whoever this creek leaves alone does not see it, so they do not see it vanish either.
            List<Player> noticing = this.survivors.players().stream()
                    .filter(player -> !this.ignored.contains(player.getUuid()))
                    .toList();
            this.round.patrol().vanished(where, noticing);
        }

        /**
         * Runs the action for a survivor who is still part of the step, and does nothing otherwise.
         */
        private void with(UUID survivor, Consumer<Player> action) {
            Player player = this.survivors.player(survivor);
            if (player != null) action.accept(player);
        }

        /**
         * Where the creek's eyes are right now. Asked for again whenever needed, so it follows the
         * creek as it walks on.
         */
        private Pos eyes() {
            Entity entity = this.body.entity();
            return entity.getPosition().add(0, entity.getEyeHeight(), 0);
        }
    }
}
