package net.onelitefeather.cygnus.camera;

import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.common.PostEffectsPacket;
import net.minestom.server.network.packet.server.play.SetTimePacket;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.TestConnection;
import net.minestom.testing.extension.MicrotusExtension;
import net.onelitefeather.cygnus.event.GameFinishEvent;
import net.onelitefeather.cygnus.posteffect.PostEffectService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static net.onelitefeather.cygnus.camera.WakeUpTransition.Kind.CLOSE;
import static net.onelitefeather.cygnus.camera.WakeUpTransition.Kind.OPEN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MicrotusExtension.class)
class WakeUpTransitionTest {

    private static final Pos SPAWN = new Pos(0.5, 41, 0.5);
    private static final List<Key> EYES = List.of(WakeUpTransition.EYES);
    private static final List<Key> SHUT = List.of(WakeUpTransition.SHUT);

    private Instance lobby;
    private Instance game;
    private TestConnection connection;
    private Player player;
    private Player other;
    private PostEffectService postEffects;
    private WakeUpTransition transition;
    private EventNode<Event> node;

    @BeforeEach
    void setUp(Env env) {
        this.lobby = env.createFlatInstance();
        this.game = env.createFlatInstance();
        this.connection = env.createConnection();
        this.player = this.connection.connect(this.lobby, SPAWN);
        this.other = env.createConnection().connect(this.lobby, SPAWN);
        this.postEffects = new PostEffectService(env.process().scheduler());
        this.transition = new WakeUpTransition(this.postEffects);
        this.node = EventNode.all("wake-up-test");
        this.transition.register(this.node);
        this.node.addChild(this.postEffects.node());
        env.process().eventHandler().addChild(this.node);
    }

    @AfterEach
    void tearDown(Env env) {
        this.transition.cancelAll();
        env.process().eventHandler().removeChild(this.node);
        env.destroyInstance(this.lobby, true);
        env.destroyInstance(this.game, true);
    }

    @Test
    @DisplayName("Closing starts the animation at once and stays shut in the lobby")
    void closeStaysInTheLobby(Env env) {
        tick(env, 100);
        this.transition.close(List.of(this.player), this.lobby);

        assertEquals(24000L, this.lobby.getWorldAge(), "The pack closes the eyes from a multiple of 24000 on");
        tick(env, WakeUpTransition.DURATION_TICKS * 2);
        assertEquals(EYES, this.postEffects.activeOf(this.player));
        assertTrue(this.transition.isRunning(this.player, CLOSE));
    }

    @Test
    @DisplayName("Leaving the lobby without waking up on the game map frees the view")
    void leavingTheLobbyEndsTheClose(Env env) {
        this.transition.close(List.of(this.player), this.lobby);

        this.player.setInstance(this.game, SPAWN).join();

        assertEquals(List.of(), this.postEffects.activeOf(this.player));
        assertFalse(this.transition.isRunning(this.player));
    }

    @Test
    @DisplayName("The eyes never open on the way to the game map")
    void eyesStayShutOnTheWay(Env env) {
        this.transition.close(List.of(this.player, this.other), this.lobby);
        Collector<PostEffectsPacket> packets = this.connection.trackIncoming(PostEffectsPacket.class);

        this.transition.open(List.of(this.player, this.other), this.game);
        this.player.setInstance(this.game, SPAWN).join();
        tick(env, 10);

        List<PostEffectsPacket> sent = packets.collect();
        assertFalse(sent.isEmpty(), "The client loses its effects with the change, so they are sent again");
        assertTrue(sent.stream().allMatch(packet -> packet.equals(new PostEffectsPacket(SHUT))),
                "Every list sent on the way must keep the eyes shut, got " + sent);
    }

    @Test
    @DisplayName("The eyes open for everybody at once, when the last one has arrived")
    void eyesOpenTogether(Env env) {
        this.transition.open(List.of(this.player, this.other), this.game);
        this.player.setInstance(this.game, SPAWN).join();
        tick(env, 20);
        assertEquals(SHUT, this.postEffects.activeOf(this.player), "The first one waits");

        Collector<SetTimePacket> times = this.connection.trackIncoming(SetTimePacket.class);
        this.other.setInstance(this.game, SPAWN).join();
        env.tick();

        assertEquals(EYES, this.postEffects.activeOf(this.player));
        assertEquals(EYES, this.postEffects.activeOf(this.other));
        assertEquals(1, times.collect().stream()
                        .filter(packet -> packet.gameTime() == WakeUpTransition.OPEN_BAND_START).count(),
                "The animation starts once for all, not once per player");
    }

    @Test
    @DisplayName("The view is free again once the eyes are open")
    void openEndsAfterItsDuration(Env env) {
        this.player.setInstance(this.game, SPAWN).join();
        this.transition.open(List.of(this.player), this.game);
        env.tick();
        assertEquals(EYES, this.postEffects.activeOf(this.player));

        tick(env, WakeUpTransition.DURATION_TICKS - 1);
        assertTrue(this.transition.isRunning(this.player, OPEN), "One tick early it still runs");
        env.tick();

        assertEquals(List.of(), this.postEffects.activeOf(this.player));
        assertFalse(this.transition.isRunning(this.player));
    }

    @Test
    @DisplayName("Nobody walks before their eyes are open")
    void playersCannotWalkWhileWakingUp(Env env) {
        double speed = this.player.getAttributeValue(Attribute.MOVEMENT_SPEED);
        this.player.setInstance(this.game, SPAWN).join();

        this.transition.open(List.of(this.player), this.game);
        assertEquals(0.0, this.player.getAttributeValue(Attribute.MOVEMENT_SPEED));
        tick(env, WakeUpTransition.DURATION_TICKS + 1);

        assertEquals(speed, this.player.getAttributeValue(Attribute.MOVEMENT_SPEED));
    }

    @Test
    @DisplayName("Whoever does not arrive in time is not waited for any longer")
    void missingPlayerDoesNotHoldUpTheOthers(Env env) {
        this.player.setInstance(this.game, SPAWN).join();
        this.transition.open(List.of(this.player, this.other), this.game);

        tick(env, WakeUpTransition.ARRIVAL_TIMEOUT_TICKS - 1);
        assertEquals(SHUT, this.postEffects.activeOf(this.player), "One tick before the timeout they still wait");
        env.tick();

        assertEquals(EYES, this.postEffects.activeOf(this.player));
        assertFalse(this.transition.isRunning(this.other));
        assertEquals(List.of(), this.postEffects.activeOf(this.other), "The late player must not stay blind");
    }

    @Test
    @DisplayName("A player who disconnects on the way is not waited for")
    void disconnectDoesNotHoldUpTheOthers(Env env) {
        this.transition.open(List.of(this.player, this.other), this.game);
        this.player.setInstance(this.game, SPAWN).join();

        env.process().eventHandler().call(new PlayerDisconnectEvent(this.other));
        env.tick();

        assertFalse(this.transition.isRunning(this.other));
        assertEquals(EYES, this.postEffects.activeOf(this.player));
    }

    @Test
    @DisplayName("Leaving the game map or the end of the round frees the view")
    void endsEarly(Env env) {
        this.player.setInstance(this.game, SPAWN).join();
        this.other.setInstance(this.game, SPAWN).join();
        this.transition.open(List.of(this.player, this.other), this.game);
        tick(env, 20);

        this.player.setInstance(this.lobby, SPAWN).join();
        assertEquals(List.of(), this.postEffects.activeOf(this.player));
        assertEquals(EYES, this.postEffects.activeOf(this.other), "The other one keeps waking up");

        env.process().eventHandler().call(new GameFinishEvent(GameFinishEvent.Reason.TIME_OVER));
        assertEquals(List.of(), this.postEffects.activeOf(this.other));
        assertFalse(this.transition.isRunning(this.other));
    }

    @Test
    @DisplayName("An ended opening does not cut a newer one short")
    void replacedOpeningDoesNotEndTheNewOne(Env env) {
        this.player.setInstance(this.game, SPAWN).join();
        this.transition.open(List.of(this.player), this.game);
        tick(env, 60);

        this.transition.open(List.of(this.player), this.game);
        tick(env, 60);

        assertEquals(EYES, this.postEffects.activeOf(this.player));
    }

    @Test
    @DisplayName("The world age only moves forward, to the next start of the animation")
    void worldAgeMovesForward() {
        assertEquals(24000L, WakeUpTransition.worldAgeFor(CLOSE, 1L));
        assertEquals(24000L, WakeUpTransition.worldAgeFor(CLOSE, 24000L));
        assertEquals(48000L, WakeUpTransition.worldAgeFor(CLOSE, 24001L));
        assertEquals(12000L, WakeUpTransition.worldAgeFor(OPEN, 0L));
        assertEquals(12000L, WakeUpTransition.worldAgeFor(OPEN, 12000L));
        assertEquals(36000L, WakeUpTransition.worldAgeFor(OPEN, 12001L));
        assertEquals(132000L, WakeUpTransition.worldAgeFor(OPEN, 114000L));
    }

    private static void tick(Env env, int ticks) {
        for (int i = 0; i < ticks; i++) {
            env.tick();
        }
    }
}
