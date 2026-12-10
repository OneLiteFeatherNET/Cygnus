package net.onelitefeather.cygnus.gaze;

import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.common.PostEffectsPacket;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.TestConnection;
import net.onelitefeather.cygnus.CygnusPlayerTestBase;
import net.onelitefeather.cygnus.posteffect.PostEffectService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the post effects the gaze is signalled through.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.22.0
 */
class PostEffectGazeSignalTest extends CygnusPlayerTestBase {

    @Test
    @DisplayName("Every gaze level maps to the pack's pipeline one above it")
    void levelsMapToThePacksPipelines() {
        assertEquals(List.of(Key.key("cygnus", "glitch_1")), PostEffectGazeSignal.effectsFor(0, true));
        assertEquals(List.of(Key.key("cygnus", "glitch_4")), PostEffectGazeSignal.effectsFor(3, true),
                "the strongest gaze level is the pack's strongest pipeline");
        assertEquals(List.of(Key.key("cygnus", "glitch_slender_2")), PostEffectGazeSignal.effectsFor(1, false),
                "without the colour shift the pack draws the bursts alone");
    }

    @Test
    @DisplayName("No gaze switches every post effect off, with or without colour shift")
    void noGazeSendsAnEmptyList() {
        assertEquals(List.of(), PostEffectGazeSignal.effectsFor(SlenderGaze.NONE, true));
        assertEquals(List.of(), PostEffectGazeSignal.effectsFor(SlenderGaze.NONE, false));
    }

    @Test
    @DisplayName("A level reaches the survivor as a post effects packet")
    void levelIsSentAsPacket(Env env) {
        PostEffectGazeSignal signal = new PostEffectGazeSignal(new PostEffectService(env.process().scheduler()));
        TestConnection connection = env.createConnection();
        Player survivor = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
        signal.attach(survivor);

        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
        signal.level(survivor, 2);
        signal.level(survivor, SlenderGaze.NONE);

        assertEquals(List.of(
                        new PostEffectsPacket(List.of(Key.key("cygnus", "glitch_3"))),
                        new PostEffectsPacket(List.of())),
                packets.collect());
        assertEquals(SlenderGaze.NONE, signal.levelOf(survivor));
    }

    @Test
    @DisplayName("A player attached without colour shift gets the slender pipeline")
    void withoutColourShiftTheSlenderPipelineIsSent(Env env) {
        PostEffectGazeSignal signal = new PostEffectGazeSignal(new PostEffectService(env.process().scheduler()));
        TestConnection connection = env.createConnection();
        Player slender = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
        signal.attach(slender, false);

        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
        signal.level(slender, 0);

        packets.assertSingle(packet -> assertEquals(
                List.of(Key.key("cygnus", "glitch_slender_1")), packet.postEffects(),
                "a purple wash would tint the view of the one player who must not have it"));
    }

    @Test
    @DisplayName("One survivor's level is not sent to another")
    void levelsAreNotShared(Env env) {
        PostEffectGazeSignal signal = new PostEffectGazeSignal(new PostEffectService(env.process().scheduler()));
        Instance instance = env.createFlatInstance();
        TestConnection firstConnection = env.createConnection();
        TestConnection secondConnection = env.createConnection();
        Player first = firstConnection.connect(instance, new Pos(0, 40, 0));
        Player second = secondConnection.connect(instance, new Pos(0, 40, 0));
        signal.attach(first);
        signal.attach(second);

        Collector<PostEffectsPacket> secondPackets = secondConnection.trackIncoming(PostEffectsPacket.class);
        signal.level(first, 3);

        assertEquals(3, signal.levelOf(first));
        assertEquals(SlenderGaze.NONE, signal.levelOf(second));
        secondPackets.assertEmpty();
    }

    @Test
    @DisplayName("Detaching clears a screen that shows the glitch")
    void detachingClearsTheEffect(Env env) {
        PostEffectGazeSignal signal = new PostEffectGazeSignal(new PostEffectService(env.process().scheduler()));
        TestConnection connection = env.createConnection();
        Player survivor = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
        signal.attach(survivor);
        signal.level(survivor, 1);

        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
        signal.detach(survivor);

        packets.assertSingle(packet -> assertTrue(packet.postEffects().isEmpty(),
                "a detached survivor must not keep the glitch until the next round"));
        assertEquals(SlenderGaze.NONE, signal.levelOf(survivor));
    }

    @Test
    @DisplayName("Detaching a survivor whose screen is clean sends nothing")
    void detachingACleanScreenSendsNothing(Env env) {
        PostEffectGazeSignal signal = new PostEffectGazeSignal(new PostEffectService(env.process().scheduler()));
        TestConnection connection = env.createConnection();
        Player survivor = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));
        signal.attach(survivor);

        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
        signal.detach(survivor);

        packets.assertEmpty();
    }

    @Test
    @DisplayName("A level for an unattached survivor is ignored rather than sent")
    void levelWithoutAttachIsIgnored(Env env) {
        PostEffectGazeSignal signal = new PostEffectGazeSignal(new PostEffectService(env.process().scheduler()));
        TestConnection connection = env.createConnection();
        Player survivor = connection.connect(env.createFlatInstance(), new Pos(0, 40, 0));

        Collector<PostEffectsPacket> packets = connection.trackIncoming(PostEffectsPacket.class);
        signal.level(survivor, 1);

        packets.assertEmpty();
        assertEquals(SlenderGaze.NONE, signal.levelOf(survivor));
    }
}
