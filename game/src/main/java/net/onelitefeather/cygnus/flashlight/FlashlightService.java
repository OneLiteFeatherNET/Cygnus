package net.onelitefeather.cygnus.flashlight;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerDeathEvent;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.player.PlayerSwapItemEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.sound.SoundEvent;
import net.onelitefeather.cygnus.GameFeature;
import net.onelitefeather.cygnus.creek.dread.DreadSource;
import net.onelitefeather.cygnus.event.GameFinishEvent;
import net.onelitefeather.cygnus.event.GameStartEvent;
import net.onelitefeather.cygnus.event.SlenderReviveEvent;
import net.onelitefeather.cygnus.event.StaminaStateChangeEvent;
import net.onelitefeather.cygnus.posteffect.PostEffectLayer;
import net.onelitefeather.cygnus.posteffect.PostEffectService;
import net.onelitefeather.cygnus.telemetry.TickSectionNames;
import net.onelitefeather.cygnus.telemetry.TickSections;
import net.onelitefeather.cygnus.utils.PlayerState;
import net.onelitefeather.cygnus.utils.RepeatingTask;
import org.jetbrains.annotations.Nullable;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Gives every survivor a flashlight only they see.
 * <p>
 * The light is a post effect on its own layer, below the gaze glitch so the glitch tears the lit
 * picture. Its step follows the survivor's sanity, and the slender disturbs it: an invisible one
 * nearby makes it flicker, a visible one makes it flicker hard and puts it out once he is very
 * close. The survivor switches it with the swap-hands key (F); the slender putting it out never
 * flips that switch, so the light comes back by itself once he leaves.
 * </p>
 * <p>
 * The light is worked out every {@value #TICK_MILLIS} ms, and at once when the slender turns
 * visible or invisible, so it goes out the moment he shows himself next to a survivor. A packet
 * goes out only when the light changes.
 * </p>
 */
public final class FlashlightService implements GameFeature {

    /** The layer the light sits on, below the gaze glitch (order 100). */
    public static final PostEffectLayer LAYER = new PostEffectLayer("flashlight", 50);

    /** Interval the service updates at, the same as the gaze. */
    static final int TICK_MILLIS = 100;

    private static final Sound SWITCH_ON = Sound.sound(SoundEvent.BLOCK_LEVER_CLICK, Sound.Source.PLAYER, 0.4f, 1.4f);
    private static final Sound SWITCH_OFF = Sound.sound(SoundEvent.BLOCK_LEVER_CLICK, Sound.Source.PLAYER, 0.4f, 1.0f);

    private final EventNode<Event> node = EventNode.all("flashlight");
    private final PlayerState<Tracked> survivors = new PlayerState<>();
    private final PostEffectService postEffects;
    private final FlashlightEffects effects;
    private final DreadSource dread;
    private final LongSupplier clock;
    private final Supplier<@Nullable Player> slender;
    private final Supplier<Set<Player>> roundSurvivors;
    private final Predicate<Player> hidden;
    private final RepeatingTask task;

    /**
     * Creates the service.
     *
     * @param postEffects    the owner of the players' post effects, the light is sent through
     * @param effects        picks the light from sanity and the slender
     * @param dread          the survivors' dread, which sets the step of the light
     * @param clock          the current time in milliseconds, for the dread
     * @param slender        the current slender, or {@code null} without one
     * @param roundSurvivors the survivors of the round, lit when it starts
     * @param hidden         tells whether the given slender is invisible right now
     * @param sections       measures the update for the slow tick report
     */
    public FlashlightService(PostEffectService postEffects, FlashlightEffects effects, DreadSource dread,
                             LongSupplier clock, Supplier<@Nullable Player> slender,
                             Supplier<Set<Player>> roundSurvivors, Predicate<Player> hidden, TickSections sections) {
        this.postEffects = postEffects;
        this.effects = effects;
        this.dread = dread;
        this.clock = clock;
        this.slender = slender;
        this.roundSurvivors = roundSurvivors;
        this.hidden = hidden;
        this.task = new RepeatingTask(sections.wrap(TickSectionNames.FLASHLIGHT, this::tick));
        this.registerListeners();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public EventNode<Event> node() {
        return this.node;
    }

    /**
     * Registers the listeners that start, switch, update and end the lights.
     */
    private void registerListeners() {
        this.node.addListener(GameStartEvent.class, event -> {
            for (Player survivor : this.roundSurvivors.get()) {
                this.track(survivor);
            }
            this.task.start(TICK_MILLIS, ChronoUnit.MILLIS);
        });
        this.node.addListener(PlayerSwapItemEvent.class, this::onSwap);
        // The tag the predicate reads is flipped before this event is fired, so the light follows
        // the new state at once instead of on the next update.
        this.node.addListener(StaminaStateChangeEvent.class, event -> this.tick());
        this.node.addListener(PlayerDeathEvent.class, event -> this.remove(event.getPlayer()));
        this.node.addListener(PlayerDisconnectEvent.class, event -> this.remove(event.getPlayer()));
        // A survivor who takes over as the slender is no longer one of the hunted.
        this.node.addListener(SlenderReviveEvent.class, event -> this.remove(event.getPlayer()));
        this.node.addListener(GameFinishEvent.class, event -> {
            this.task.stop();
            this.cleanUp();
        });
    }

    /**
     * Switches the light of a tracked survivor with the swap-hands key. The hands are not swapped.
     *
     * @param event the key press
     */
    private void onSwap(PlayerSwapItemEvent event) {
        Player player = event.getPlayer();
        if (this.survivors.get(player) == null) return;
        event.setCancelled(true);
        player.playSound(this.toggle(player) ? SWITCH_ON : SWITCH_OFF);
    }

    /**
     * Gives a survivor a light, switched on.
     *
     * @param survivor the survivor
     */
    public void track(Player survivor) {
        this.survivors.put(survivor, new Tracked(survivor, true, null));
    }

    /**
     * Takes a player's light away and clears it from their screen. Does nothing for an untracked
     * player.
     *
     * @param player the player
     */
    public void remove(Player player) {
        if (this.survivors.remove(player) == null) return;
        this.postEffects.clear(player, LAYER);
    }

    /**
     * Switches a survivor's light and shows the result at once.
     *
     * @param player the survivor
     * @return {@code true} if the light is switched on afterwards, {@code false} if it is off or
     * the player has no light
     */
    public boolean toggle(Player player) {
        Tracked tracked = this.survivors.get(player);
        if (tracked == null) return false;
        Tracked switched = new Tracked(player, !tracked.on(), tracked.sent());
        this.survivors.put(player, switched);
        this.update(switched, this.slender.get());
        return switched.on();
    }

    /**
     * Returns whether a survivor's own switch is on. The slender putting the light out does not
     * change it.
     *
     * @param player the survivor
     * @return {@code true} if the survivor has a light and it is switched on
     */
    public boolean isOn(Player player) {
        Tracked tracked = this.survivors.get(player);
        return tracked != null && tracked.on();
    }

    /**
     * Works out every tracked survivor's light and sends the ones that changed.
     */
    void tick() {
        if (this.survivors.isEmpty()) return;
        Player currentSlender = this.slender.get();
        for (Tracked tracked : List.copyOf(this.survivors.values())) {
            this.update(tracked, currentSlender);
        }
    }

    /**
     * Works out one survivor's light and sends it if it changed.
     *
     * @param tracked        the survivor's state
     * @param currentSlender the current slender, or {@code null} without one
     */
    private void update(Tracked tracked, @Nullable Player currentSlender) {
        Player survivor = tracked.player();
        List<Key> light = tracked.on() ? this.lightFor(survivor, currentSlender) : List.of();
        if (light.equals(tracked.sent())) return;
        this.survivors.put(survivor, new Tracked(survivor, tracked.on(), light));
        this.postEffects.set(survivor, LAYER, light);
    }

    /**
     * Picks the light a switched-on survivor sees.
     *
     * @param survivor       the survivor
     * @param currentSlender the current slender, or {@code null} without one
     * @return the pipeline to show, or an empty list if the slender put the light out
     */
    private List<Key> lightFor(Player survivor, @Nullable Player currentSlender) {
        int step = this.effects.sanityStep(this.dread.dreadOf(survivor.getUuid(), this.clock.getAsLong()));
        Pos slenderPosition = null;
        boolean visible = false;
        if (currentSlender != null && sameInstance(survivor, currentSlender)) {
            slenderPosition = currentSlender.getPosition();
            visible = !this.hidden.test(currentSlender);
        }
        return FlashlightEffects.effectsFor(step, this.effects.disturbance(survivor.getPosition(), slenderPosition, visible));
    }

    /**
     * Tells whether two players stand in the same instance.
     *
     * @param first  one player
     * @param second the other player
     * @return {@code true} if both are in the same instance
     */
    private static boolean sameInstance(Player first, Player second) {
        Instance instance = first.getInstance();
        return instance != null && instance.equals(second.getInstance());
    }

    /**
     * Clears every survivor's light and forgets them.
     */
    public void cleanUp() {
        for (Tracked tracked : List.copyOf(this.survivors.values())) {
            this.postEffects.clear(tracked.player(), LAYER);
        }
        this.survivors.clear();
    }

    /**
     * A survivor with a light.
     *
     * @param player the survivor
     * @param on     whether the survivor's own switch is on
     * @param sent   the light last put on their screen, {@code null} before the first
     */
    private record Tracked(Player player, boolean on, @Nullable List<Key> sent) {
    }
}
