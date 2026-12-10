package net.onelitefeather.cygnus.posteffect;

import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.player.PlayerRespawnEvent;
import net.minestom.server.event.player.PlayerSpawnEvent;
import net.minestom.server.network.ConnectionState;
import net.minestom.server.network.packet.server.common.PostEffectsPacket;
import net.minestom.server.timer.Scheduler;
import net.minestom.server.timer.TaskSchedule;
import net.onelitefeather.cygnus.GameFeature;
import net.onelitefeather.cygnus.utils.PlayerState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Owns the post effects on every player's screen.
 *
 * <p>Since Minecraft 26.3 the server sets a client's post effects with a {@link PostEffectsPacket}.
 * The packet always carries the complete list and replaces whatever the client had, so two features
 * sending it on their own would switch each other's effects off. This service is therefore the only
 * sender: a feature claims a {@link PostEffectLayer}, puts its effects there with
 * {@link #set(Player, PostEffectLayer, List)}, and the service merges all layers of the player and
 * sends the result whenever it changes.</p>
 *
 * <p>{@link #burst(Player, List, int)} lays effects on top of everything for a number of ticks, for a
 * scare the game times itself. Bursts end on their own and stack: two overlapping bursts show both.
 * {@link #sequence(Player, PostEffectLayer, List)} plays steps one after another on a layer, for a
 * fade or anything else with a beginning and an end; the service counts the ticks.</p>
 *
 * <p>Three rules of the client are handled here, so no feature has to know them:</p>
 * <ul>
 *   <li>The client throws, and drops the connection, if the packet arrives before its player
 *       exists. Nothing is sent outside the play state or before the player is in an instance;
 *       the list is sent once the player spawns.</li>
 *   <li>A respawn packet gives the client a new player whose list starts empty - after a death and
 *       on a dimension change. The list is sent again on {@link PlayerRespawnEvent} and
 *       {@link PlayerSpawnEvent}, which Minestom fires after that packet.</li>
 *   <li>An unchanged list is not sent again, so a feature may set its layer every tick.</li>
 * </ul>
 *
 * <p>Usage:</p>
 * <pre>{@code
 * PostEffectLayer gaze = new PostEffectLayer("gaze", 100);
 * service.set(player, gaze, List.of(Key.key("cygnus", "glitch_3")));
 * service.burst(player, List.of(Key.key("cygnus", "glitch/tear_hold_4"), Key.key("cygnus", "glitch/dropout_3")), 6);
 * service.sequence(player, scare, List.of(
 *         PostEffectStep.of(4, Key.key("cygnus", "glitch/wash_1")),
 *         PostEffectStep.of(10, Key.key("cygnus", "glitch/wash_4"), Key.key("cygnus", "glitch/tear_hold_4")),
 *         PostEffectStep.of(4, Key.key("cygnus", "glitch/wash_2"))));
 * service.clear(player, gaze);
 * }</pre>
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.22.0
 */
public final class PostEffectService implements GameFeature {

    private static final Comparator<PostEffectLayer> LAYER_ORDER =
            Comparator.comparingInt(PostEffectLayer::order).thenComparing(PostEffectLayer::name);

    private final EventNode<Event> node = EventNode.all("post-effects");
    private final PlayerState<Screen> screens = new PlayerState<>();
    private final Scheduler scheduler;

    /**
     * Creates a service whose bursts end on the server's scheduler.
     */
    public PostEffectService() {
        this(MinecraftServer.getSchedulerManager());
    }

    /**
     * Creates a service whose bursts end on the given scheduler.
     *
     * @param scheduler runs the end of a burst
     */
    public PostEffectService(Scheduler scheduler) {
        this.scheduler = scheduler;
        this.node.addListener(PlayerSpawnEvent.class, event -> this.resend(event.getPlayer()));
        this.node.addListener(PlayerRespawnEvent.class, event -> this.resend(event.getPlayer()));
        this.node.addListener(PlayerDisconnectEvent.class, event -> this.screens.remove(event.getPlayer()));
    }

    @Override
    public EventNode<Event> node() {
        return this.node;
    }

    /**
     * Replaces the effects of one layer on a player's screen.
     *
     * @param player  the player whose screen changes
     * @param layer   the layer to set
     * @param effects the post effects of the layer, in the order they run; empty clears the layer
     */
    public void set(Player player, PostEffectLayer layer, List<Key> effects) {
        Screen screen = this.screens.computeIfAbsent(player, Screen::new);
        synchronized (screen) {
            // Setting a layer by hand takes it over from a sequence playing on it.
            screen.sequences.remove(layer);
            this.putLayer(player, screen, layer, effects);
        }
    }

    /**
     * Plays a sequence of steps on one layer: each step shows its effects for its ticks, then the
     * next one follows, and after the last step the layer is cleared.
     *
     * <p>A shader cannot tell when its effect was switched on, so a fade or a short scare with a
     * beginning and an end is played this way. The service counts the ticks, so no caller has to.
     * The sequence owns the layer while it plays: {@link #set}, {@link #clear}, {@link #clearAll} or
     * another sequence on the same layer stop it, and so does the player leaving.</p>
     *
     * <p>Steps advance in server ticks, so a sequence moves in steps of 1/20 s at the finest.</p>
     *
     * @param player the player whose screen changes
     * @param layer  the layer to play on
     * @param steps  the steps in the order they play, not empty
     */
    public void sequence(Player player, PostEffectLayer layer, List<PostEffectStep> steps) {
        if (steps.isEmpty()) {
            throw new IllegalArgumentException("A sequence needs at least one step");
        }
        Screen screen = this.screens.computeIfAbsent(player, Screen::new);
        Sequence sequence = new Sequence(List.copyOf(steps));
        synchronized (screen) {
            screen.sequences.put(layer, sequence);
        }
        this.playStep(player, screen, layer, sequence, 0);
    }

    /**
     * Plays one step of a sequence and schedules the next, unless the sequence was stopped.
     */
    private void playStep(Player player, Screen screen, PostEffectLayer layer, Sequence sequence, int index) {
        synchronized (screen) {
            if (!this.isPlaying(player, screen, layer, sequence)) return;
            if (index >= sequence.steps().size()) {
                screen.sequences.remove(layer);
                this.putLayer(player, screen, layer, List.of());
                return;
            }
            this.putLayer(player, screen, layer, sequence.steps().get(index).effects());
        }
        this.scheduler.buildTask(() -> this.playStep(player, screen, layer, sequence, index + 1))
                .delay(TaskSchedule.tick(sequence.steps().get(index).ticks()))
                .schedule();
    }

    /**
     * Whether a sequence still owns its layer. Must be called while holding the screen's lock.
     */
    private boolean isPlaying(Player player, Screen screen, PostEffectLayer layer, Sequence sequence) {
        // Identity, not equality: the same steps played twice are two sequences.
        return screen.sequences.get(layer) == sequence && this.screens.get(player) == screen;
    }

    /**
     * Puts the effects on a layer and sends the result. Must be called while holding the screen's
     * lock.
     */
    private void putLayer(Player player, Screen screen, PostEffectLayer layer, List<Key> effects) {
        if (effects.isEmpty()) {
            screen.layers.remove(layer);
        } else {
            screen.layers.put(layer, List.copyOf(effects));
        }
        this.update(player, screen, false);
    }

    /**
     * Takes one layer off a player's screen.
     *
     * @param player the player whose screen changes
     * @param layer  the layer to clear
     */
    public void clear(Player player, PostEffectLayer layer) {
        this.set(player, layer, List.of());
    }

    /**
     * Lays effects on top of a player's screen for a while.
     *
     * @param player  the player whose screen changes
     * @param effects the post effects to show, in the order they run
     * @param ticks   how long they stay, in server ticks, at least 1
     */
    public void burst(Player player, List<Key> effects, int ticks) {
        if (ticks < 1) {
            throw new IllegalArgumentException("A burst lasts at least one tick, not " + ticks);
        }
        if (effects.isEmpty()) return;

        Screen screen = this.screens.computeIfAbsent(player, Screen::new);
        Burst burst = new Burst(List.copyOf(effects));
        synchronized (screen) {
            screen.bursts.add(burst);
            this.update(player, screen, false);
        }
        this.scheduler.buildTask(() -> this.endBurst(player, screen, burst))
                .delay(TaskSchedule.tick(ticks))
                .schedule();
    }

    /**
     * Takes every layer, sequence and burst off a player's screen.
     *
     * @param player the player whose screen is cleared
     */
    public void clearAll(Player player) {
        Screen screen = this.screens.get(player);
        if (screen == null) return;
        synchronized (screen) {
            screen.layers.clear();
            screen.bursts.clear();
            screen.sequences.clear();
            this.update(player, screen, false);
        }
    }

    /**
     * Returns the post effects a player's screen shows right now, merged from all layers and bursts.
     *
     * @param player the player to ask about
     * @return the effects in the order they run, empty if there are none
     */
    public List<Key> activeOf(Player player) {
        Screen screen = this.screens.get(player);
        if (screen == null) return List.of();
        synchronized (screen) {
            return screen.merged();
        }
    }

    /**
     * Sends a player's effects again, because the client lost them with a respawn.
     *
     * @param player the player to send to
     */
    void resend(Player player) {
        Screen screen = this.screens.get(player);
        if (screen == null) return;
        synchronized (screen) {
            this.update(player, screen, true);
        }
    }

    private void endBurst(Player player, Screen screen, Burst burst) {
        synchronized (screen) {
            // Identity, not equality: two bursts of the same effects are two bursts.
            if (!screen.bursts.removeIf(running -> running == burst)) return;
            if (this.screens.get(player) != screen) return;
            this.update(player, screen, false);
        }
    }

    /**
     * Sends the merged list if it changed, or always when {@code force} is set and there is anything
     * to show. Must be called while holding the screen's lock.
     */
    private void update(Player player, Screen screen, boolean force) {
        List<Key> merged = screen.merged();
        if (!canReceive(player)) {
            // Sent on the next spawn instead. Forgetting what was sent makes sure it goes out then.
            screen.sent = null;
            return;
        }
        boolean changed = !merged.equals(screen.sent);
        boolean lost = force && !merged.isEmpty();
        if (!changed && !lost) return;
        // The client starts with no effects, so an empty list it has never had needs no packet.
        if (screen.sent == null && merged.isEmpty() && !force) {
            screen.sent = merged;
            return;
        }
        player.sendPacket(new PostEffectsPacket(merged));
        screen.sent = merged;
    }

    /**
     * Whether the client has a player to put the effects on. The client throws otherwise.
     */
    private static boolean canReceive(Player player) {
        return player.isOnline()
                && player.getPlayerConnection().getServerState() == ConnectionState.PLAY
                && player.getInstance() != null;
    }

    /**
     * What one player's screen shows: the layers of all owners and the bursts on top.
     */
    private static final class Screen {

        private final Map<PostEffectLayer, List<Key>> layers = new LinkedHashMap<>();
        private final List<Burst> bursts = new ArrayList<>();
        /** The sequence playing on a layer, if any. */
        private final Map<PostEffectLayer, Sequence> sequences = new HashMap<>();
        /** The list last sent to the client, {@code null} if nothing is known to be on it. */
        private @Nullable List<Key> sent;

        private Screen() {
        }

        private List<Key> merged() {
            LinkedHashSet<Key> merged = new LinkedHashSet<>();
            this.layers.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(LAYER_ORDER))
                    .forEach(entry -> merged.addAll(entry.getValue()));
            for (Burst burst : this.bursts) {
                merged.addAll(burst.effects());
            }
            return List.copyOf(merged);
        }
    }

    /**
     * The steps of a sequence. A class rather than a record, so the same steps played twice are two
     * sequences, and a stopped one never advances a newer one.
     */
    private static final class Sequence {

        private final List<PostEffectStep> steps;

        private Sequence(List<PostEffectStep> steps) {
            this.steps = steps;
        }

        private List<PostEffectStep> steps() {
            return this.steps;
        }
    }

    /**
     * Effects laid on top for a while. A class rather than a record, so two equal bursts stay two.
     */
    private static final class Burst {

        private final List<Key> effects;

        private Burst(List<Key> effects) {
            this.effects = effects;
        }

        private List<Key> effects() {
            return this.effects;
        }
    }
}
