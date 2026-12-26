package net.onelitefeather.cygnus.preview;

import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import net.onelitefeather.cygnus.blood.BloodDirection;
import net.onelitefeather.cygnus.blood.BloodSplatterService;
import net.onelitefeather.cygnus.camera.WakeUpTransition;
import net.onelitefeather.cygnus.gaze.PostEffectGazeSignal;
import net.onelitefeather.cygnus.overlay.EquipmentScreenOverlay;
import net.onelitefeather.cygnus.overlay.ScreenOverlay;
import net.onelitefeather.cygnus.posteffect.PostEffectService;
import net.onelitefeather.cygnus.telemetry.TickSections;
import net.onelitefeather.cygnus.tunnelvision.OverlayTunnelVisionRenderer;
import net.onelitefeather.cygnus.tunnelvision.TunnelVisionStage;
import net.onelitefeather.cygnus.utils.PlayerState;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * The scenes of the preview, one per effect.
 *
 * <p>Every scene drives the class the game itself uses for the effect, so a preview shows the
 * resource pack and the server's side of it together.</p>
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.24.0
 */
final class PreviewScenes {

    static final int GLITCH_LEVELS = 4;

    private static final int PAUSE_TICKS = 10;
    private static final int GLITCH_TICKS = 100;
    private static final int SINGLE_GLITCH_TICKS = 300;
    /** Longer than the eyes take to close, so the dark can be seen as well. */
    private static final int EYES_CLOSE_TICKS = 60;
    private static final int EYES_SHUT_TICKS = 40;
    private static final int TUNNEL_STAGE_TICKS = 2;
    private static final int TUNNEL_HOLD_TICKS = 40;
    private static final int BLOOD_VARIANTS = 2;
    private static final int BLOOD_TICKS = 30;
    private static final int HEARTS_TICKS = 30;
    /** What is left of the health after the hit that makes the lost hearts blink. */
    private static final float HIT_SHARE = 0.4F;
    /** From here on the client draws the frozen hearts. */
    static final int FULLY_FROZEN_TICKS = 140;
    private static final float GOLDEN_HEALTH = 8F;

    private final PostEffectService postEffects;
    private final WakeUpTransition wakeUp;
    private final PostEffectGazeSignal gaze;
    private final ScreenOverlay overlay;
    private final OverlayTunnelVisionRenderer tunnel;
    private final AtomicInteger bloodVariant;
    private final BloodSplatterService blood;
    private final PlayerState<Hearts> hearts;

    /**
     * Creates the scenes.
     *
     * @param postEffects the only sender of post effects
     * @param wakeUp      closes and opens the eyes
     */
    PreviewScenes(PostEffectService postEffects, WakeUpTransition wakeUp) {
        this.postEffects = postEffects;
        this.wakeUp = wakeUp;
        this.gaze = new PostEffectGazeSignal(postEffects);
        this.overlay = new EquipmentScreenOverlay();
        this.tunnel = new OverlayTunnelVisionRenderer(this.overlay);
        this.bloodVariant = new AtomicInteger();
        this.blood = new BloodSplatterService(this.overlay, _ -> this.bloodVariant.get(), TickSections.NONE);
        this.hearts = new PlayerState<>();
    }

    /**
     * Shows every level of the glitch one after another.
     *
     * @param slender whether to show the slender's own screen instead of a survivor's
     * @return the steps
     */
    List<PreviewStep> glitch(boolean slender) {
        List<PreviewStep> steps = new ArrayList<>();
        for (int level = 1; level <= GLITCH_LEVELS; level++) {
            steps.add(this.glitchStep(level, slender, GLITCH_TICKS));
        }
        steps.add(this.pause());
        return steps;
    }

    /**
     * Shows one level of the glitch.
     *
     * @param level   the level of the pack, from 1 to {@value #GLITCH_LEVELS}
     * @param slender whether to show the slender's own screen instead of a survivor's
     * @return the steps
     */
    List<PreviewStep> glitch(int level, boolean slender) {
        return List.of(this.glitchStep(level, slender, SINGLE_GLITCH_TICKS), this.pause());
    }

    private PreviewStep glitchStep(int level, boolean slender, int ticks) {
        String name = "Glitch " + level + (slender ? " (slender)" : "");
        return new PreviewStep(name, ticks, player -> {
            this.gaze.attach(player, !slender);
            // The gaze counts its levels from 0, the pack from 1
            this.gaze.level(player, level - 1);
        });
    }

    /**
     * Closes the eyes and opens them again.
     *
     * @return the steps
     */
    List<PreviewStep> eyes() {
        return List.of(
                new PreviewStep("Eyes closing", EYES_CLOSE_TICKS,
                        player -> this.wakeUp.close(List.of(player), player.getInstance())),
                // In a round this covers the way to the map; here nobody travels, so it is held by hand
                new PreviewStep("Eyes shut", EYES_SHUT_TICKS,
                        player -> this.postEffects.set(player, WakeUpTransition.LAYER, List.of(WakeUpTransition.SHUT))),
                new PreviewStep("Eyes opening", WakeUpTransition.DURATION_TICKS + PAUSE_TICKS,
                        player -> this.wakeUp.open(List.of(player), player.getInstance())),
                this.pause());
    }

    /**
     * Closes the tunnel vision stage by stage.
     *
     * @return the steps
     */
    List<PreviewStep> tunnel() {
        List<PreviewStep> steps = new ArrayList<>();
        for (int stage = 1; stage <= TunnelVisionStage.MAX_STAGE; stage++) {
            int shown = stage;
            int ticks = stage == TunnelVisionStage.MAX_STAGE ? TUNNEL_HOLD_TICKS : TUNNEL_STAGE_TICKS;
            steps.add(new PreviewStep("Tunnel vision", ticks, player -> this.tunnel.render(player, shown)));
        }
        steps.add(this.pause());
        return steps;
    }

    /**
     * Throws both splatters of blood from every side.
     *
     * @return the steps
     */
    List<PreviewStep> blood() {
        List<PreviewStep> steps = new ArrayList<>();
        for (BloodDirection direction : BloodDirection.getValues()) {
            for (int variant = 0; variant < BLOOD_VARIANTS; variant++) {
                int shown = variant;
                String name = "Blood " + direction.name().toLowerCase() + " " + (variant + 1);
                steps.add(new PreviewStep(name, BLOOD_TICKS, player -> {
                    this.bloodVariant.set(shown);
                    this.blood.splatter(player, direction);
                }));
            }
        }
        steps.add(this.pause());
        return steps;
    }

    /**
     * Shows every kind of heart, and takes some away: the client only blinks hearts that were just
     * lost. The golden ones never blink there.
     *
     * @return the steps
     */
    List<PreviewStep> hearts() {
        List<PreviewStep> steps = new ArrayList<>();
        this.addHearts(steps, "Hearts normal", _ -> { });
        this.addHearts(steps, "Hearts poisoned", player -> giveEffect(player, PotionEffect.POISON));
        this.addHearts(steps, "Hearts withered", player -> giveEffect(player, PotionEffect.WITHER));
        this.addHearts(steps, "Hearts frozen", player -> player.getEntityMeta().setTickFrozen(FULLY_FROZEN_TICKS));
        this.addHearts(steps, "Hearts golden", player -> player.setAdditionalHearts(GOLDEN_HEALTH));
        steps.add(this.pause());
        return steps;
    }

    private void addHearts(List<PreviewStep> steps, String name, Consumer<Player> kind) {
        steps.add(new PreviewStep(name, HEARTS_TICKS, player -> {
            this.restoreHearts(player);
            this.hearts.put(player, new Hearts(player.getHealth(), player.getAdditionalHearts()));
            player.setHealth(maxHealth(player));
            kind.accept(player);
        }));
        steps.add(new PreviewStep(name, HEARTS_TICKS, player -> player.setHealth(maxHealth(player) * HIT_SHARE)));
    }

    /**
     * Shows every scene one after another.
     *
     * @return the steps
     */
    List<PreviewStep> all() {
        List<PreviewStep> steps = new ArrayList<>();
        steps.addAll(this.glitch(false));
        steps.addAll(this.glitch(true));
        steps.addAll(this.eyes());
        steps.addAll(this.tunnel());
        steps.addAll(this.blood());
        steps.addAll(this.hearts());
        return steps;
    }

    /**
     * Takes everything a scene can put on a player off again.
     *
     * @param player the player to clean up
     */
    void reset(Player player) {
        this.gaze.detach(player);
        this.wakeUp.cancel(player);
        this.blood.clear(player);
        this.tunnel.clear(player);
        this.restoreHearts(player);
    }

    /**
     * Drops what is kept about a player who left, without sending them anything.
     *
     * @param player the player who left
     */
    void forget(Player player) {
        this.blood.clear(player);
        this.overlay.clear(player);
        this.hearts.remove(player);
    }

    private PreviewStep pause() {
        return new PreviewStep("Done", PAUSE_TICKS, this::reset);
    }

    private void restoreHearts(Player player) {
        Hearts before = this.hearts.remove(player);
        if (before == null) return;
        player.removeEffect(PotionEffect.POISON);
        player.removeEffect(PotionEffect.WITHER);
        player.getEntityMeta().setTickFrozen(0);
        player.setAdditionalHearts(before.additional());
        player.setHealth(before.health());
    }

    private static void giveEffect(Player player, PotionEffect effect) {
        // Minestom only shows the effect, it takes no health
        player.addEffect(new Potion(effect, 0, HEARTS_TICKS * 3));
    }

    private static float maxHealth(Player player) {
        return (float) player.getAttributeValue(Attribute.MAX_HEALTH);
    }

    /**
     * The health a player had before the preview touched it.
     */
    private record Hearts(float health, float additional) {
    }
}
