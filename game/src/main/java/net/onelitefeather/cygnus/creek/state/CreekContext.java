package net.onelitefeather.cygnus.creek.state;

import net.minestom.server.coordinate.Pos;
import net.onelitefeather.cygnus.common.config.CreekConfig;
import net.onelitefeather.cygnus.common.map.settings.CreekSettings;
import net.onelitefeather.cygnus.creek.body.CreekBody;
import net.onelitefeather.cygnus.creek.world.RouteProvider;
import net.onelitefeather.cygnus.creek.world.SpotFinder;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Everything a state needs for one step.
 * <p>
 * A fresh context is built for every step. It holds no server objects, so the states can be tested
 * without a running server.
 * </p>
 *
 * @param now       the current time in milliseconds
 * @param survivors the survivors of the round
 * @param body      the creek's body
 * @param route     decides where the creek walks next
 * @param spots     finds places where nobody can see the creek
 * @param actions   what the states can do to a survivor
 * @param config    the settings
 * @param settings  the distances the map sets for the creek
 * @param random    the random source
 * @param hunts     when each survivor's last hunt ended, shared by every creek of the round
 * @param tuning    the values the creek acts on right now
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.15.0
 */
public record CreekContext(
        long now,
        List<SurvivorView> survivors,
        CreekBody body,
        RouteProvider route,
        SpotFinder spots,
        CreekActions actions,
        CreekConfig config,
        CreekSettings settings,
        RandomGenerator random,
        HuntCooldowns hunts,
        CreekTuning tuning
) {

    /**
     * Looks up a survivor by id. A spared survivor counts as gone, so whatever the creek is doing
     * to them ends.
     *
     * @param id the id to look for
     * @return the survivor, or empty if they are no longer in the round or spared for now
     */
    public Optional<SurvivorView> survivor(UUID id) {
        for (SurvivorView view : this.survivors) {
            if (view.id().equals(id)) return view.spared() ? Optional.empty() : Optional.of(view);
        }
        return Optional.empty();
    }

    /**
     * Tells whether something the creek does to a survivor is over. While they look at the creek it
     * goes on a little longer, so the creek does not disappear before their eyes.
     *
     * @param endsAt when the time is up, in milliseconds
     * @param view   the survivor
     * @return {@code true} once it is over
     */
    public boolean timeUp(long endsAt, SurvivorView view) {
        if (this.now < endsAt) return false;
        return !view.seesCreek() || this.now - endsAt >= CreekState.MAX_WATCHED_MILLIS;
    }

    /**
     * The ids of every survivor.
     *
     * @return the ids
     */
    public Set<UUID> survivorIds() {
        Set<UUID> ids = new HashSet<>();
        for (SurvivorView view : this.survivors) {
            ids.add(view.id());
        }
        return Set.copyOf(ids);
    }

    /**
     * Where every survivor's eyes are.
     *
     * @return the eye positions
     */
    public List<Pos> observerEyes() {
        return this.survivors.stream().map(SurvivorView::eyes).toList();
    }
}
