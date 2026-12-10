package net.onelitefeather.cygnus.posteffect;

import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.common.PostEffectsPacket;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.TestConnection;
import net.onelitefeather.cygnus.CygnusPlayerTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies how {@link PostEffectService} merges layers and bursts and when it sends.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.22.0
 */
class PostEffectServiceTest extends CygnusPlayerTestBase {

    private static final PostEffectLayer LOW = new PostEffectLayer("low", 10);
    private static final PostEffectLayer HIGH = new PostEffectLayer("high", 20);

    private static final Key TEAR = Key.key("cygnus", "glitch/tear_2");
    private static final Key WASH = Key.key("cygnus", "glitch/wash_1");
    private static final Key DREAD = Key.key("cygnus", "dread_2");
    private static final Key DROPOUT = Key.key("cygnus", "glitch/dropout_4");

    @Test
    @DisplayName("Layers are merged by their order, not by when they were set")
    void layersAreMergedByOrder(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));

        service.set(player, HIGH, List.of(WASH));
        service.set(player, LOW, List.of(TEAR));

        assertEquals(List.of(TEAR, WASH), service.activeOf(player));
    }

    @Test
    @DisplayName("Setting one layer leaves the others on the screen")
    void layersDoNotOverwriteEachOther(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        TestConnection connection = env.createConnection();
        Player player = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
        service.set(player, LOW, List.of(TEAR));

        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
        service.set(player, HIGH, List.of(DREAD));
        service.clear(player, LOW);

        assertEquals(List.of(
                        new PostEffectsPacket(List.of(TEAR, DREAD)),
                        new PostEffectsPacket(List.of(DREAD))),
                packets.collect(),
                "the packet replaces the client's whole list, so every packet carries every layer");
    }

    @Test
    @DisplayName("An unchanged list is not sent again")
    void unchangedListIsNotResent(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        TestConnection connection = env.createConnection();
        Player player = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
        service.set(player, LOW, List.of(TEAR));

        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
        service.set(player, LOW, List.of(TEAR));

        packets.assertEmpty();
    }

    @Test
    @DisplayName("Clearing a screen that never showed anything sends nothing")
    void clearingAnEmptyScreenSendsNothing(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        TestConnection connection = env.createConnection();
        Player player = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));

        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
        service.clear(player, LOW);

        packets.assertEmpty();
    }

    @Test
    @DisplayName("An effect two layers ask for runs once")
    void duplicatesRunOnce(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));

        service.set(player, LOW, List.of(TEAR, WASH));
        service.set(player, HIGH, List.of(WASH, DREAD));

        assertEquals(List.of(TEAR, WASH, DREAD), service.activeOf(player));
    }

    @Test
    @DisplayName("A burst lies on top and ends on its own")
    void burstEndsOnItsOwn(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));
        service.set(player, HIGH, List.of(WASH));

        service.burst(player, List.of(DROPOUT), 3);
        assertEquals(List.of(WASH, DROPOUT), service.activeOf(player), "a burst runs after every layer");

        for (int tick = 0; tick < 4; tick++) {
            env.tick();
        }
        assertEquals(List.of(WASH), service.activeOf(player));
    }

    @Test
    @DisplayName("Overlapping bursts both show and end one by one")
    void burstsStack(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));

        service.burst(player, List.of(TEAR), 2);
        service.burst(player, List.of(DROPOUT), 6);
        assertEquals(List.of(TEAR, DROPOUT), service.activeOf(player));

        for (int tick = 0; tick < 3; tick++) {
            env.tick();
        }
        assertEquals(List.of(DROPOUT), service.activeOf(player), "the short burst is over, the long one is not");

        for (int tick = 0; tick < 4; tick++) {
            env.tick();
        }
        assertEquals(List.of(), service.activeOf(player));
    }

    @Test
    @DisplayName("A burst of no ticks is refused")
    void burstNeedsATick(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));

        assertThrows(IllegalArgumentException.class, () -> service.burst(player, List.of(TEAR), 0));
    }

    @Test
    @DisplayName("Spawning in another instance sends the list again")
    void spawnResendsTheList(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        env.process().eventHandler().addChild(service.node());
        try {
            TestConnection connection = env.createConnection();
            Player player = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
            service.set(player, LOW, List.of(TEAR));

            Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
            Instance other = env.createFlatInstance();
            player.setInstance(other, new Pos(0, 40, 0)).join();

            packets.assertSingle(packet -> assertEquals(List.of(TEAR), packet.postEffects(),
                    "a respawn packet gives the client a new player whose list starts empty"));
        } finally {
            env.process().eventHandler().removeChild(service.node());
        }
    }

    @Test
    @DisplayName("Respawning after a death sends the list again")
    void respawnResendsTheList(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        env.process().eventHandler().addChild(service.node());
        try {
            TestConnection connection = env.createConnection();
            Player player = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
            service.set(player, LOW, List.of(TEAR));
            player.kill();

            Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
            player.respawn();

            packets.assertSingle(packet -> assertEquals(List.of(TEAR), packet.postEffects()));
        } finally {
            env.process().eventHandler().removeChild(service.node());
        }
    }

    @Test
    @DisplayName("Clearing everything sends an empty list once")
    void clearAllSendsAnEmptyList(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        TestConnection connection = env.createConnection();
        Player player = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
        service.set(player, LOW, List.of(TEAR));
        service.burst(player, List.of(DROPOUT), 20);

        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
        service.clearAll(player);

        packets.assertSingle(packet -> assertEquals(List.of(), packet.postEffects()));
        assertEquals(List.of(), service.activeOf(player));
    }

    @Test
    @DisplayName("A sequence plays its steps one after another and clears the layer at the end")
    void sequencePlaysItsSteps(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));

        service.sequence(player, LOW, List.of(
                PostEffectStep.of(5, WASH),
                PostEffectStep.of(5, WASH, TEAR)));

        assertEquals(List.of(WASH), service.activeOf(player), "the first step starts at once");
        ticks(env, 8);
        assertEquals(List.of(WASH, TEAR), service.activeOf(player));
        ticks(env, 10);
        assertEquals(List.of(), service.activeOf(player), "the layer is cleared after the last step");
    }

    @Test
    @DisplayName("An empty step is a pause, and other layers stay while a sequence plays")
    void sequencePausesAndLeavesOtherLayers(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));
        service.set(player, HIGH, List.of(DREAD));

        service.sequence(player, LOW, List.of(
                PostEffectStep.of(5),
                PostEffectStep.of(20, TEAR)));

        assertEquals(List.of(DREAD), service.activeOf(player));
        ticks(env, 8);
        assertEquals(List.of(TEAR, DREAD), service.activeOf(player), "the sequence's layer still runs first");
    }

    @Test
    @DisplayName("Setting the layer by hand stops the sequence playing on it")
    void setStopsTheSequence(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));
        service.sequence(player, LOW, List.of(
                PostEffectStep.of(5, WASH),
                PostEffectStep.of(5, TEAR)));

        service.set(player, LOW, List.of(DREAD));
        ticks(env, 15);

        assertEquals(List.of(DREAD), service.activeOf(player),
                "a stopped sequence must neither advance nor clear the layer it lost");
    }

    @Test
    @DisplayName("A new sequence on the same layer replaces the running one")
    void newSequenceReplacesTheOld(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));
        service.sequence(player, LOW, List.of(
                PostEffectStep.of(3, WASH),
                PostEffectStep.of(3, TEAR)));

        service.sequence(player, LOW, List.of(PostEffectStep.of(20, DROPOUT)));
        ticks(env, 10);

        assertEquals(List.of(DROPOUT), service.activeOf(player),
                "the old sequence's timers must not touch the new one");
    }

    @Test
    @DisplayName("A sequence needs steps, and every step at least one tick")
    void sequenceValidatesItsSteps(Env env) {
        PostEffectService service = new PostEffectService(env.process().scheduler());
        Player player = env.createConnection().connect(env.createFlatInstance(), new Pos(0, 40, 0));

        assertThrows(IllegalArgumentException.class, () -> service.sequence(player, LOW, List.of()));
        assertThrows(IllegalArgumentException.class, () -> PostEffectStep.of(0, TEAR));
    }

    private static void ticks(Env env, int count) {
        for (int tick = 0; tick < count; tick++) {
            env.tick();
        }
    }
}
