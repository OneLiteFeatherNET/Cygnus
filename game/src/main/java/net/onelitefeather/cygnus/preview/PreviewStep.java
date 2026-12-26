package net.onelitefeather.cygnus.preview;

import net.minestom.server.entity.Player;

import java.util.function.Consumer;

/**
 * One step of a preview: what happens to the player, and how long it stays before the next step.
 *
 * @param name   what the player is told they are looking at
 * @param ticks  how long the step lasts, in server ticks, at least 1
 * @param action puts the step on the player's screen
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.24.0
 */
record PreviewStep(String name, int ticks, Consumer<Player> action) {

    PreviewStep {
        if (ticks < 1) {
            throw new IllegalArgumentException("A step lasts at least one tick, not " + ticks);
        }
    }
}
