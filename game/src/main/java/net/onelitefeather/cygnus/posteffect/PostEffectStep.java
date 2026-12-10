package net.onelitefeather.cygnus.posteffect;

import net.kyori.adventure.key.Key;

import java.util.List;

/**
 * One step of a post effect sequence: what a layer shows, and for how long.
 *
 * <p>A shader cannot tell when its effect was switched on, so anything with a beginning and an end -
 * a fade in, a fade out, a short scare - is played by the server switching between pipelines. See
 * {@link PostEffectService#sequence(net.minestom.server.entity.Player, PostEffectLayer, List)}.</p>
 *
 * @param effects the post effects the layer shows during this step, in the order they run; empty for
 *                a pause in which the layer shows nothing
 * @param ticks   how long the step lasts, in server ticks, at least 1
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.22.0
 */
public record PostEffectStep(List<Key> effects, int ticks) {

    /**
     * Creates a step.
     *
     * @param effects the post effects of the step, empty for a pause
     * @param ticks   how long the step lasts, at least 1
     */
    public PostEffectStep {
        effects = List.copyOf(effects);
        if (ticks < 1) {
            throw new IllegalArgumentException("A step lasts at least one tick, not " + ticks);
        }
    }

    /**
     * Creates a step from its effects.
     *
     * @param ticks   how long the step lasts, at least 1
     * @param effects the post effects of the step, none for a pause
     * @return the step
     */
    public static PostEffectStep of(int ticks, Key... effects) {
        return new PostEffectStep(List.of(effects), ticks);
    }
}
