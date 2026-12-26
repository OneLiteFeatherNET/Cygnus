package net.onelitefeather.cygnus.camera;

import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.instance.RemoveEntityFromInstanceEvent;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.timer.Task;
import net.minestom.server.timer.TaskSchedule;
import net.onelitefeather.cygnus.attribute.AttributeHelper;
import net.onelitefeather.cygnus.event.GameFinishEvent;
import net.onelitefeather.cygnus.posteffect.PostEffectLayer;
import net.onelitefeather.cygnus.posteffect.PostEffectService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lets the players fall asleep in the lobby and wake up on the game map.
 *
 * <p>The resource pack draws the eyes as a post effect, which this class puts on its own
 * {@link #LAYER} of the {@link PostEffectService}:</p>
 * <ul>
 *   <li>{@link #close(Iterable, Instance)} shuts the eyes in the lobby. They stay shut until the
 *       player leaves it.</li>
 *   <li>{@link #open(Iterable, Instance)} keeps them shut while the players change to the game map.
 *       Once everybody has arrived they open for all at the same time.</li>
 * </ul>
 *
 * <p>{@link #EYES} has no start of its own. It reads the world age, which all players of an instance
 * share, see {@link #worldAgeFor(Kind, long)}. That is why the players are waited for: whoever
 * arrived later would join in the middle of the animation. {@link #SHUT} does not depend on the world
 * age and covers the wait.</p>
 *
 * <p>A player whose eyes open can look around but not walk. The transition ends early when the player
 * disconnects or leaves the instance it belongs to, and for everybody when the round finishes.</p>
 *
 * @version 2.0.0
 * @since 2.16.0
 */
public final class WakeUpTransition {

    private static final Logger LOGGER = LoggerFactory.getLogger(WakeUpTransition.class);

    /** The eyes closing or opening, depending on the world age. */
    public static final Key EYES = Key.key("cygnus", "wake_eyes");

    /** Shut eyes, whatever the world age is. */
    public static final Key SHUT = Key.key("cygnus", "eyes_shut");

    /** Above every other effect, since lids cover whatever is on the screen. */
    public static final PostEffectLayer LAYER = new PostEffectLayer("eyes", 1000);

    /** How long the eyes take to open, in server ticks. The pack is done after 4.5 seconds. */
    public static final int DURATION_TICKS = 100;

    /**
     * How long the arrived players wait for the others with their eyes shut, in server ticks. The
     * change to the game map loads its chunks and respawns the player, which can take seconds.
     */
    public static final int ARRIVAL_TIMEOUT_TICKS = 100;

    /** The world age after which the pack's clock starts over. */
    public static final long WORLD_AGE_PERIOD = 24000L;

    /** The world age within {@link #WORLD_AGE_PERIOD} at which the eyes start to open. */
    public static final long OPEN_BAND_START = 12000L;

    private final PostEffectService postEffects;
    private final Map<UUID, Transition> transitions;

    /**
     * What the eyes of a player do.
     */
    public enum Kind {
        /** They close in the lobby. */
        CLOSE,
        /** They open on the game map, or wait to do so. */
        OPEN
    }

    /**
     * Creates the transition.
     *
     * @param postEffects the owner of the players' post effects
     */
    public WakeUpTransition(PostEffectService postEffects) {
        this.postEffects = postEffects;
        this.transitions = new HashMap<>();
    }

    /**
     * Registers the listeners which end a transition early.
     *
     * @param node the node to listen on, the global event handler in production
     */
    public void register(EventNode<Event> node) {
        node.addListener(GameFinishEvent.class, _ -> this.cancelAll());
        node.addListener(PlayerDisconnectEvent.class, event -> this.cancel(event.getPlayer()));
        node.addListener(RemoveEntityFromInstanceEvent.class, event -> {
            if (!(event.getEntity() instanceof Player player)) return;
            Transition transition = this.transitions.get(player.getUuid());
            // Eyes about to open belong to the game map, so leaving the lobby does not end them
            if (transition != null && transition.instance() == event.getInstance()) {
                this.end(transition);
            }
        });
    }

    /**
     * Closes the players' eyes.
     *
     * @param players the players in the lobby
     * @param lobby   the lobby
     */
    public void close(Iterable<Player> players, Instance lobby) {
        moveWorldAge(Kind.CLOSE, lobby);
        for (Player player : players) {
            this.start(new Transition(player, lobby, Kind.CLOSE), EYES);
        }
    }

    /**
     * Opens the players' eyes as soon as all of them have arrived on the game map. Whoever is not
     * there after {@link #ARRIVAL_TIMEOUT_TICKS} is no longer waited for and arrives awake.
     *
     * @param players the players on their way to the game map
     * @param game    the instance of the game map
     */
    public void open(Iterable<Player> players, Instance game) {
        List<Transition> group = new ArrayList<>();
        for (Player player : players) {
            Transition transition = new Transition(player, game, Kind.OPEN);
            AttributeHelper.freeze(player);
            this.start(transition, SHUT);
            group.add(transition);
        }
        if (group.isEmpty()) return;
        Opening opening = new Opening(group, game);
        opening.task = MinecraftServer.getSchedulerManager()
                .buildTask(() -> this.tick(opening))
                .repeat(TaskSchedule.tick(1))
                .schedule();
    }

    /**
     * Ends the transition of one player, if there is any.
     *
     * @param player the player whose view is freed
     */
    public void cancel(Player player) {
        Transition transition = this.transitions.get(player.getUuid());
        if (transition != null) {
            this.end(transition);
        }
    }

    /**
     * Ends every transition.
     */
    public void cancelAll() {
        List.copyOf(this.transitions.values()).forEach(this::end);
    }

    /**
     * Checks whether a transition is running for the player.
     *
     * @param player the player to check
     * @return {@code true} if the player's eyes are closing, shut or opening
     */
    public boolean isRunning(Player player) {
        return this.transitions.containsKey(player.getUuid());
    }

    /**
     * Checks whether a transition of the given kind is running for the player.
     *
     * @param player the player to check
     * @param kind   the kind of transition
     * @return {@code true} if a transition of this kind is running
     */
    public boolean isRunning(Player player, Kind kind) {
        Transition transition = this.transitions.get(player.getUuid());
        return transition != null && transition.kind() == kind;
    }

    /**
     * Returns the next world age at which the pack starts the animation of the given kind. It never
     * lies in the past, so the time of an instance does not run backwards.
     *
     * @param kind    the animation to start
     * @param current the current world age of the instance
     * @return the world age to set
     */
    public static long worldAgeFor(Kind kind, long current) {
        long start = kind == Kind.OPEN ? OPEN_BAND_START : 0L;
        return Math.ceilDiv(current - start, WORLD_AGE_PERIOD) * WORLD_AGE_PERIOD + start;
    }

    private static void moveWorldAge(Kind kind, Instance instance) {
        // Minestom sends the new world age to the instance's players at once
        instance.setWorldAge(worldAgeFor(kind, instance.getWorldAge()));
    }

    /**
     * Replaces whatever the player's eyes did before.
     */
    private void start(Transition transition, Key effect) {
        this.transitions.put(transition.player().getUuid(), transition);
        this.postEffects.set(transition.player(), LAYER, List.of(effect));
    }

    private void end(Transition transition) {
        if (!this.isCurrent(transition)) return;
        Player player = transition.player();
        this.transitions.remove(player.getUuid());
        // The service forgets a player who left on its own
        if (!player.isOnline()) return;
        this.postEffects.clear(player, LAYER);
        if (transition.kind() == Kind.OPEN) {
            AttributeHelper.unfreeze(player);
        }
    }

    private boolean isCurrent(Transition transition) {
        // Identity, not equality: the same player can be sent to the same instance twice
        return this.transitions.get(transition.player().getUuid()) == transition;
    }

    /**
     * Runs once per server tick for the players whose eyes open together.
     */
    private void tick(Opening opening) {
        opening.group.removeIf(transition -> !this.isCurrent(transition));
        opening.ticks++;
        if (opening.started) {
            if (opening.ticks >= DURATION_TICKS) {
                opening.group.forEach(this::end);
                opening.group.clear();
            }
        } else if (opening.ticks >= ARRIVAL_TIMEOUT_TICKS || opening.group.stream().allMatch(Transition::hasArrived)) {
            this.openEyes(opening);
        }
        if (opening.group.isEmpty()) {
            opening.task.cancel();
        }
    }

    private void openEyes(Opening opening) {
        opening.group.removeIf(transition -> {
            if (transition.hasArrived()) return false;
            LOGGER.info("{} did not arrive on the game map in time and wakes up without the effect",
                    transition.player().getUsername());
            this.end(transition);
            return true;
        });
        if (opening.group.isEmpty()) return;
        // The world age first, or the client would show the first frame at the old one
        moveWorldAge(Kind.OPEN, opening.game);
        opening.group.forEach(transition -> this.postEffects.set(transition.player(), LAYER, List.of(EYES)));
        opening.started = true;
        opening.ticks = 0;
    }

    /**
     * What one player's eyes do, and the instance they do it in. A class rather than a record, so two
     * transitions of the same player stay two.
     */
    private static final class Transition {

        private final Player player;
        private final Instance instance;
        private final Kind kind;

        private Transition(Player player, Instance instance, Kind kind) {
            this.player = player;
            this.instance = instance;
            this.kind = kind;
        }

        private Player player() {
            return this.player;
        }

        private Instance instance() {
            return this.instance;
        }

        private Kind kind() {
            return this.kind;
        }

        /**
         * Minestom sets the instance only once the change is complete.
         */
        private boolean hasArrived() {
            return this.player.getInstance() == this.instance;
        }
    }

    /**
     * The players whose eyes open together.
     */
    private static final class Opening {

        private final List<Transition> group;
        private final Instance game;
        private Task task;
        private boolean started;
        /** Ticks spent waiting, then ticks since the eyes started to open. */
        private int ticks;

        private Opening(List<Transition> group, Instance game) {
            this.group = group;
            this.game = game;
        }
    }
}
