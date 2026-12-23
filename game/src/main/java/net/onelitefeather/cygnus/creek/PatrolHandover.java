package net.onelitefeather.cygnus.creek;

import net.minestom.server.entity.Player;
import net.onelitefeather.cygnus.creek.state.CreekState;
import net.onelitefeather.cygnus.creek.state.PatrolState;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Hands a survivor over between the patrolling creek and a variant without them noticing.
 * <p>
 * A haunted survivor does not see the patrolling creek. It must neither disappear nor turn up while
 * they look at it, so a variant waits for the survivor to look away from the patrol, and after a
 * variant the patrol stays hidden until they look elsewhere. Nobody can drag that out for longer
 * than {@link CreekState#MAX_WATCHED_MILLIS}.
 * </p>
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.21.0
 */
final class PatrolHandover {

    private final double minDistance;
    private final Set<UUID> hidden;
    private final Map<UUID, Long> variantHeldSince;
    private final Map<UUID, Long> patrolHeldSince;

    /**
     * Sets up the handover for a round.
     *
     * @param minDistance how far away from a survivor the patrol has to be to turn up again, in blocks
     */
    PatrolHandover(double minDistance) {
        this.minDistance = minDistance;
        this.hidden = new HashSet<>();
        this.variantHeldSince = new HashMap<>();
        this.patrolHeldSince = new HashMap<>();
    }

    /**
     * Works out who does not see the patrol in this step: everyone who is haunted, and everyone it
     * can not turn up for yet.
     *
     * @param patrol    the patrolling creek
     * @param haunted   the survivors with a variant
     * @param survivors the survivors of this step
     * @param now       the current time in milliseconds
     * @return the ids of those survivors
     */
    Set<UUID> hiddenFrom(Creek patrol, Set<UUID> haunted, SurvivorSnapshot survivors, long now) {
        this.variantHeldSince.keySet().removeIf(id -> !patrol.isWatchedBy(id));
        this.hidden.addAll(haunted);
        this.hidden.removeIf(id -> !haunted.contains(id) && this.mayReturn(patrol, survivors.player(id), now));
        this.patrolHeldSince.keySet().removeIf(id -> haunted.contains(id) || !this.hidden.contains(id));
        return Set.copyOf(this.hidden);
    }

    /**
     * Tells whether a variant may take over a survivor from the patrol right now.
     *
     * @param patrol the patrolling creek
     * @param id     the survivor's id
     * @param now    the current time in milliseconds
     * @return {@code false} while the patrol stares at them or they look at it
     */
    boolean mayHaunt(Creek patrol, UUID id, long now) {
        if (patrol.isStaringAt(id)) return false;
        return !patrol.isWatchedBy(id) || waitedLongEnough(this.variantHeldSince, id, now);
    }

    private boolean mayReturn(Creek patrol, @Nullable Player survivor, long now) {
        // Someone who left the round has nothing to notice, and neither has anyone while it is away.
        if (survivor == null || !(patrol.state() instanceof PatrolState)) return true;
        if (survivor.getPosition().distance(patrol.body().position()) < this.minDistance) return false;
        return !patrol.isInViewOf(survivor) || waitedLongEnough(this.patrolHeldSince, survivor.getUuid(), now);
    }

    private static boolean waitedLongEnough(Map<UUID, Long> heldSince, UUID id, long now) {
        Long since = heldSince.putIfAbsent(id, now);
        return since != null && now - since >= CreekState.MAX_WATCHED_MILLIS;
    }
}
