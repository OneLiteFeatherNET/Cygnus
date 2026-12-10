package net.onelitefeather.cygnus.gaze;

import net.kyori.adventure.key.Key;
import net.minestom.server.entity.Player;
import net.onelitefeather.cygnus.posteffect.PostEffectLayer;
import net.onelitefeather.cygnus.posteffect.PostEffectService;
import net.onelitefeather.cygnus.utils.PlayerState;

import java.util.List;

/**
 * Signals the gaze level to the client by switching on one of the resource pack's glitch post
 * effects.
 *
 * <p>Since Minecraft 26.3 the server can set the post processing effects of a single client; the
 * {@link PostEffectService} owns that list, and this sink puts the glitch on its {@link #LAYER}. The pack ships one pipeline per level, so the level travels as the
 * name of the pipeline:</p>
 * <ul>
 *   <li>{@code cygnus:glitch_<n>} for a player with the colour shift: the purple wash, the hue
 *       shift and the glitch bursts.</li>
 *   <li>{@code cygnus:glitch_slender_<n>} for a player without it: the bursts alone, at a quarter
 *       of their strength.</li>
 * </ul>
 * <p>{@code n} runs from 1 to 4, one above the {@link SlenderGaze} level, so the weakest level that
 * is shown is still visible. {@link SlenderGaze#NONE} sends an empty list, which switches every post
 * clears the layer, which leaves the effects of every other layer in place.</p>
 *
 * <p>This replaces the boss bar carrier of the 26.2 pack (a coloured glyph for the overlay and the
 * {@code darken_screen} flag for the world tint). On 26.3 the pack draws both halves in the one post
 * effect, which also really displaces the image instead of laying a veil over it.</p>
 *
 * @author theEvilReaper
 * @version 1.1.0
 * @since 2.22.0
 */
public final class PostEffectGazeSignal implements GazeSink {

    /** The namespace of the pack's post effect pipelines. */
    static final String NAMESPACE = "cygnus";

    /** Pipeline prefix for a player with the colour shift. */
    static final String WITH_COLOUR_SHIFT = "glitch_";

    /** Pipeline prefix for a player without the colour shift. */
    static final String WITHOUT_COLOUR_SHIFT = "glitch_slender_";

    /** How many levels the pack ships, {@code glitch_1} to {@code glitch_4}. */
    static final int PACK_LEVELS = 4;

    /**
     * The layer the glitch sits on. Low, because it tears the picture: effects that only tint it
     * belong after it.
     */
    public static final PostEffectLayer LAYER = new PostEffectLayer("gaze", 100);

    private final PostEffectService postEffects;

    /** Who gets the colour shift: the purple wash and the hue shift. */
    private final PlayerState<Boolean> colourShifts = new PlayerState<>();

    /** The level last reported for a player. */
    private final PlayerState<Integer> levels = new PlayerState<>();

    /**
     * Creates a sink that puts the glitch on the given service.
     *
     * @param postEffects the owner of the players' post effects
     */
    public PostEffectGazeSignal(PostEffectService postEffects) {
        this.postEffects = postEffects;
    }

    /**
     * Returns the post effects that show a level.
     *
     * @param level       the level to show, {@link SlenderGaze#NONE} for nothing
     * @param colourShift whether the purple wash and the hue shift are wanted
     * @return the post effects to send, empty for nothing to show
     */
    static List<Key> effectsFor(int level, boolean colourShift) {
        if (level == SlenderGaze.NONE) {
            return List.of();
        }
        int packLevel = Math.clamp(level + 1, 1, PACK_LEVELS);
        String prefix = colourShift ? WITH_COLOUR_SHIFT : WITHOUT_COLOUR_SHIFT;
        return List.of(Key.key(NAMESPACE, prefix + packLevel));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void attach(Player survivor) {
        this.attach(survivor, true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void attach(Player player, boolean colourShift) {
        this.colourShifts.put(player, colourShift);
        this.levels.put(player, SlenderGaze.NONE);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void detach(Player survivor) {
        this.colourShifts.remove(survivor);
        if (this.levels.remove(survivor) == null) return;
        this.postEffects.clear(survivor, LAYER);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void level(Player survivor, int level) {
        Boolean colourShift = this.colourShifts.get(survivor);
        if (colourShift == null) return;

        this.levels.put(survivor, level);
        this.postEffects.set(survivor, LAYER, effectsFor(level, colourShift));
    }

    /**
     * Returns the level last sent to a player.
     *
     * @param player the player to look up
     * @return their level, {@link SlenderGaze#NONE} if nothing is shown or they are not attached
     */
    public int levelOf(Player player) {
        Integer level = this.levels.get(player);
        return level == null ? SlenderGaze.NONE : level;
    }
}
