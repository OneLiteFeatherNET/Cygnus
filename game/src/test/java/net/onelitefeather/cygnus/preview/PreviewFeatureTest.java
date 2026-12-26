package net.onelitefeather.cygnus.preview;

import net.kyori.adventure.key.Key;
import net.minestom.server.command.CommandManager;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.BossBarPacket;
import net.minestom.server.network.packet.server.play.SystemChatPacket;
import net.minestom.server.potion.PotionEffect;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.TestConnection;
import net.minestom.testing.extension.MicrotusExtension;
import net.onelitefeather.cygnus.camera.WakeUpTransition;
import net.onelitefeather.cygnus.common.event.GamePreLaunchEvent;
import net.onelitefeather.cygnus.posteffect.PostEffectService;
import net.onelitefeather.cygnus.tunnelvision.TunnelVisionStage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs {@code /preview} the way a player does and looks at what reaches their screen.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.24.0
 */
@ExtendWith(MicrotusExtension.class)
class PreviewFeatureTest {

    private static final int LONGEST_PREVIEW = 3000;

    private Instance lobby;
    private TestConnection connection;
    private Player player;
    private PostEffectService postEffects;
    private EventNode<Event> node;
    private CommandManager commands;

    @BeforeEach
    void setUp(Env env) {
        System.setProperty(PreviewFeature.ENABLED_PROPERTY, "true");
        this.lobby = env.createFlatInstance();
        this.connection = env.createConnection();
        this.player = this.connection.connect(this.lobby, new Pos(0.5, 41, 0.5));
        this.postEffects = new PostEffectService(env.process().scheduler());
        WakeUpTransition wakeUp = new WakeUpTransition(this.postEffects);
        PreviewFeature feature = new PreviewFeature(this.postEffects, wakeUp, env.process().scheduler());
        this.node = EventNode.all("preview-test");
        this.node.addChild(this.postEffects.node());
        this.node.addChild(feature.node());
        wakeUp.register(this.node);
        env.process().eventHandler().addChild(this.node);
        this.commands = new CommandManager();
        feature.registerCommands(this.commands);
    }

    @AfterEach
    void tearDown(Env env) {
        System.clearProperty(PreviewFeature.ENABLED_PROPERTY);
        env.process().eventHandler().removeChild(this.node);
        env.destroyInstance(this.lobby, true);
    }

    @Test
    @DisplayName("Without the property there is no command")
    void hiddenByDefault(Env env) {
        System.clearProperty(PreviewFeature.ENABLED_PROPERTY);
        PreviewFeature feature = new PreviewFeature(this.postEffects, new WakeUpTransition(this.postEffects));
        CommandManager manager = new CommandManager();

        feature.registerCommands(manager);

        assertFalse(feature.enabled());
        assertFalse(manager.commandExists("preview"));
        assertTrue(this.commands.commandExists("preview"), "It exists on a server started for it");
    }

    @Test
    @DisplayName("A single glitch level is the one the pack counts")
    void singleGlitchLevel(Env env) {
        this.run("preview glitch 3");
        assertEquals(List.of(Key.key("cygnus", "glitch_3")), this.postEffects.activeOf(this.player));

        this.run("preview glitch 4 slender");
        assertEquals(List.of(Key.key("cygnus", "glitch_slender_4")), this.postEffects.activeOf(this.player));
    }

    @Test
    @DisplayName("Everything shows every effect once and leaves the player as they were")
    void allShowsEverything(Env env) {
        this.player.setHealth(14F);
        Set<Key> effects = new LinkedHashSet<>();
        Set<String> overlays = new HashSet<>();
        Set<String> hearts = new HashSet<>();

        this.run("preview all");
        for (int tick = 0; tick < LONGEST_PREVIEW; tick++) {
            effects.addAll(this.postEffects.activeOf(this.player));
            String overlay = this.overlay();
            // The blood fades by the clock and not by the tick, so which frame is seen here is chance
            if (overlay != null) overlays.add(overlay.contains("blood") ? overlay.replaceFirst("_\\d+$", "") : overlay);
            if (this.player.getHealth() < this.maxHealth() / 2) hearts.add(this.heartKind());
            env.tick();
        }

        assertEquals(List.of("glitch_1", "glitch_2", "glitch_3", "glitch_4", "glitch_slender_1", "glitch_slender_2",
                        "glitch_slender_3", "glitch_slender_4", "wake_eyes", "eyes_shut"),
                effects.stream().map(Key::value).distinct().toList());
        assertEquals(TunnelVisionStage.MAX_STAGE, overlays.stream().filter(key -> key.contains("tunnel")).count());
        assertEquals(8, overlays.stream().filter(key -> key.contains("blood")).count(), "Four sides, two variants each");
        assertEquals(Set.of("normal", "poisoned", "withered", "frozen", "golden"), hearts,
                "Every kind must lose hearts, or nothing blinks");
        this.assertClean(14F);
    }

    @Test
    @DisplayName("Stopping in the middle of any scene cleans up at once")
    void stopCleansUp(Env env) {
        this.player.setHealth(14F);
        for (String scene : List.of("glitch", "eyes", "tunnel", "blood", "hearts")) {
            // Late enough for the eyes to be opening, which holds the player in place
            for (int ticks : new int[]{5, 40, 80, 130}) {
                this.run("preview " + scene);
                for (int tick = 0; tick < ticks; tick++) env.tick();
                this.run("preview stop");
                this.assertClean(14F);
            }
        }
        for (int tick = 0; tick < 200; tick++) env.tick();
        this.assertClean(14F);
    }

    @Test
    @DisplayName("A new preview replaces the running one")
    void newPreviewReplacesTheOld(Env env) {
        this.run("preview hearts");
        for (int tick = 0; tick < 80; tick++) env.tick();
        this.run("preview glitch 1");
        for (int tick = 0; tick < 100; tick++) env.tick();

        assertEquals(List.of(Key.key("cygnus", "glitch_1")), this.postEffects.activeOf(this.player));
        assertEquals("normal", this.heartKind());
        assertEquals(this.maxHealth(), this.player.getHealth());
    }

    @Test
    @DisplayName("The round ends the preview and allows no new one")
    void roundEndsThePreview(Env env) {
        this.run("preview glitch 2");

        env.process().eventHandler().call(new GamePreLaunchEvent());

        this.assertClean(this.maxHealth());
        Collector<SystemChatPacket> chat = this.connection.trackIncoming(SystemChatPacket.class);
        this.run("preview glitch 2");
        assertEquals(List.of(), this.postEffects.activeOf(this.player));
        assertEquals(List.of(PreviewCommand.ONLY_LOBBY), chat.collect().stream().map(SystemChatPacket::message).toList());
    }

    @Test
    @DisplayName("The name of the effect comes and goes with the preview")
    void bossBarNamesTheEffect(Env env) {
        Collector<BossBarPacket> bars = this.connection.trackIncoming(BossBarPacket.class);
        this.run("preview glitch 2");
        this.run("preview stop");

        List<BossBarPacket> sent = bars.collect();
        assertTrue(sent.toString().contains("Glitch 2"), sent.toString());
        assertTrue(sent.getLast().action() instanceof BossBarPacket.RemoveAction, sent.toString());
    }

    @Test
    @DisplayName("Leaving in the middle of a preview ends it")
    void leavingEndsThePreview(Env env) {
        this.run("preview all");
        env.tick();
        this.player.remove();
        for (int tick = 0; tick < 150; tick++) env.tick();
        assertEquals(List.of(), this.postEffects.activeOf(this.player), "No step may run for a player who left");
    }

    private void run(String command) {
        this.commands.execute(this.player, command);
    }

    private void assertClean(float health) {
        assertEquals(List.of(), this.postEffects.activeOf(this.player));
        assertNull(this.overlay());
        assertEquals("normal", this.heartKind());
        assertEquals(health, this.player.getHealth());
        assertTrue(this.player.getAttributeValue(Attribute.MOVEMENT_SPEED) > 0, "The player can walk again");
    }

    private float maxHealth() {
        return (float) this.player.getAttributeValue(Attribute.MAX_HEALTH);
    }

    private String overlay() {
        var equippable = this.player.getHelmet().get(DataComponents.EQUIPPABLE);
        return equippable == null ? null : equippable.cameraOverlay();
    }

    private String heartKind() {
        if (this.player.hasEffect(PotionEffect.POISON)) return "poisoned";
        if (this.player.hasEffect(PotionEffect.WITHER)) return "withered";
        if (this.player.getEntityMeta().getTickFrozen() >= PreviewScenes.FULLY_FROZEN_TICKS) return "frozen";
        return this.player.getAdditionalHearts() > 0 ? "golden" : "normal";
    }
}
