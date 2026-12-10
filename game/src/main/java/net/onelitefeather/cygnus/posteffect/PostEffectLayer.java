package net.onelitefeather.cygnus.posteffect;

import java.util.Objects;

/**
 * One owner's share of a player's post effects.
 *
 * <p>Every feature that wants post effects on a player's screen claims a layer of its own and only
 * ever changes that layer. {@link PostEffectService} merges the layers of a player into the one list
 * the client gets, lowest {@link #order()} first: the client applies the list front to back, so a
 * layer that moves the picture (tears, displacement) belongs below one that tints it.</p>
 *
 * @param name  what the layer is for, used to tell layers apart and in logs
 * @param order where the layer sits in the merged list, lower runs first
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.22.0
 */
public record PostEffectLayer(String name, int order) {

    /**
     * Creates a layer.
     *
     * @param name  what the layer is for, not blank
     * @param order where the layer sits in the merged list, lower runs first
     */
    public PostEffectLayer {
        Objects.requireNonNull(name, "name");
        if (name.isBlank()) {
            throw new IllegalArgumentException("A post effect layer needs a name");
        }
    }
}
