package net.onelitefeather.cygnus.flashlight;

import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerSwapItemEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.network.packet.server.common.PostEffectsPacket;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.TestConnection;
import net.onelitefeather.cygnus.CygnusPlayerTestBase;
import net.onelitefeather.cygnus.event.GameFinishEvent;
import net.onelitefeather.cygnus.event.GameStartEvent;
import net.onelitefeather.cygnus.event.SlenderReviveEvent;
import net.onelitefeather.cygnus.event.StaminaStateChangeEvent;
import net.onelitefeather.cygnus.posteffect.PostEffectService;
import net.onelitefeather.cygnus.stamina.StaminaBar;
import net.onelitefeather.cygnus.telemetry.TickSections;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the flashlight service switches each survivor's light on the right layer.
 */
class FlashlightServiceTest extends CygnusPlayerTestBase {

    private static final List<Key> CALM = List.of(Key.key("cygnus", "flashlight_4"));

    private final AtomicReference<@Nullable Player> slender = new AtomicReference<>();
    private final AtomicBoolean hidden = new AtomicBoolean(true);

    private FlashlightService service(PostEffectService postEffects, Set<Player> survivors) {
        return new FlashlightService(postEffects, new FlashlightEffects(0.55, 12, 4), (id, now) -> 0.0,
                () -> 0L, this.slender::get, () -> survivors, player -> this.hidden.get(), TickSections.NONE);
    }

    private static Player connect(Env env, Instance instance, Pos position) {
        return env.createConnection().connect(instance, position);
    }

    @Test
    @DisplayName("A tracked survivor gets the calm light")
    void trackedSurvivorGetsTheCalmLight(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        Player survivor = connect(env, env.createFlatInstance(), new Pos(0, 40, 0));
        FlashlightService service = this.service(postEffects, Set.of(survivor));

        service.track(survivor);
        service.tick();

        assertEquals(CALM, postEffects.activeOf(survivor));
        assertTrue(service.isOn(survivor));
    }

    @Test
    @DisplayName("Toggling switches the light off and on again")
    void toggleOffClearsAndOnRestores(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        Player survivor = connect(env, env.createFlatInstance(), new Pos(0, 40, 0));
        FlashlightService service = this.service(postEffects, Set.of(survivor));
        service.track(survivor);
        service.tick();

        assertFalse(service.toggle(survivor));
        assertEquals(List.of(), postEffects.activeOf(survivor));
        assertFalse(service.isOn(survivor));

        assertTrue(service.toggle(survivor));
        assertEquals(CALM, postEffects.activeOf(survivor));
    }

    @Test
    @DisplayName("F toggles the light of a tracked survivor and is consumed")
    void swapKeyToggles(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        Player survivor = connect(env, env.createFlatInstance(), new Pos(0, 40, 0));
        FlashlightService service = this.service(postEffects, Set.of(survivor));
        env.process().eventHandler().addChild(service.node());
        service.track(survivor);
        service.tick();

        PlayerSwapItemEvent event = new PlayerSwapItemEvent(survivor, ItemStack.AIR, ItemStack.AIR);
        EventDispatcher.call(event);

        assertTrue(event.isCancelled());
        assertFalse(service.isOn(survivor));
        assertEquals(List.of(), postEffects.activeOf(survivor));
    }

    @Test
    @DisplayName("A slender turning visible close by puts the light out at once")
    void visibleSlenderCloseByPutsTheLightOutAtOnce(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        Instance instance = env.createFlatInstance();
        Player survivor = connect(env, instance, new Pos(0, 40, 0));
        Player theSlender = connect(env, instance, new Pos(2, 40, 0));
        this.slender.set(theSlender);
        FlashlightService service = this.service(postEffects, Set.of(survivor));
        env.process().eventHandler().addChild(service.node());
        service.track(survivor);
        service.tick();
        assertEquals(List.of(Key.key("cygnus", "flashlight_4_flicker_2")), postEffects.activeOf(survivor));

        this.hidden.set(false);
        EventDispatcher.call(new StaminaStateChangeEvent(theSlender, StaminaBar.State.DRAINING));

        assertEquals(List.of(), postEffects.activeOf(survivor), "no tick in between");
        assertTrue(service.isOn(survivor), "the slender does not flip the survivor's own switch");
    }

    @Test
    @DisplayName("A light switched off stays off when the slender walks away")
    void ownSwitchSurvivesTheSlender(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        Instance instance = env.createFlatInstance();
        Player survivor = connect(env, instance, new Pos(0, 40, 0));
        Player theSlender = connect(env, instance, new Pos(2, 40, 0));
        this.slender.set(theSlender);
        this.hidden.set(false);
        FlashlightService service = this.service(postEffects, Set.of(survivor));
        service.track(survivor);
        service.toggle(survivor);
        service.tick();

        theSlender.teleport(new Pos(20, 40, 0)).join();
        service.tick();

        assertEquals(List.of(), postEffects.activeOf(survivor));
        assertFalse(service.isOn(survivor));
    }

    @Test
    @DisplayName("A slender in another instance leaves the light steady")
    void slenderElsewhereLeavesTheLightSteady(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        Player survivor = connect(env, env.createFlatInstance(), new Pos(0, 40, 0));
        Player theSlender = connect(env, env.createFlatInstance(), new Pos(1, 40, 0));
        this.slender.set(theSlender);
        this.hidden.set(false);
        FlashlightService service = this.service(postEffects, Set.of(survivor));
        service.track(survivor);
        service.tick();

        assertEquals(CALM, postEffects.activeOf(survivor));
    }

    @Test
    @DisplayName("Only tracked survivors can toggle a light")
    void onlyTrackedSurvivorsToggle(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        Player stranger = connect(env, env.createFlatInstance(), new Pos(0, 40, 0));
        FlashlightService service = this.service(postEffects, Set.of());
        env.process().eventHandler().addChild(service.node());

        assertFalse(service.toggle(stranger));
        PlayerSwapItemEvent event = new PlayerSwapItemEvent(stranger, ItemStack.AIR, ItemStack.AIR);
        service.node().call(event);

        assertFalse(event.isCancelled(), "the service leaves F alone for players it does not track");
        assertEquals(List.of(), postEffects.activeOf(stranger));
    }

    @Test
    @DisplayName("A survivor revived as the slender loses the light")
    void revivedSlenderLosesTheLight(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        Player survivor = connect(env, env.createFlatInstance(), new Pos(0, 40, 0));
        FlashlightService service = this.service(postEffects, Set.of(survivor));
        env.process().eventHandler().addChild(service.node());
        service.track(survivor);
        service.tick();

        EventDispatcher.call(new SlenderReviveEvent(survivor));

        assertEquals(List.of(), postEffects.activeOf(survivor));
        assertFalse(service.toggle(survivor), "no longer tracked");
    }

    @Test
    @DisplayName("The start of a round lights every survivor and its end clears them")
    void startLightsAndFinishClearsEveryone(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        Instance instance = env.createFlatInstance();
        Player first = connect(env, instance, new Pos(0, 40, 0));
        Player second = connect(env, instance, new Pos(5, 40, 0));
        FlashlightService service = this.service(postEffects, Set.of(first, second));
        env.process().eventHandler().addChild(service.node());

        EventDispatcher.call(new GameStartEvent());
        service.tick();
        assertEquals(CALM, postEffects.activeOf(first));
        assertEquals(CALM, postEffects.activeOf(second));

        EventDispatcher.call(new GameFinishEvent(GameFinishEvent.Reason.TIME_OVER));

        assertEquals(List.of(), postEffects.activeOf(first));
        assertEquals(List.of(), postEffects.activeOf(second));
    }

    @Test
    @DisplayName("An unchanged light is not sent again")
    void unchangedKeyIsNotResent(Env env) {
        PostEffectService postEffects = new PostEffectService(env.process().scheduler());
        TestConnection connection = env.createConnection();
        Player survivor = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
        FlashlightService service = this.service(postEffects, Set.of(survivor));
        service.track(survivor);
        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);

        service.tick();
        service.tick();

        assertEquals(List.of(new PostEffectsPacket(CALM)), packets.collect());
    }
}
