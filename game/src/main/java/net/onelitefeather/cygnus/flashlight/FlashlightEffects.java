package net.onelitefeather.cygnus.flashlight;

import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Picks the flashlight a survivor sees: the step from their sanity, the flicker from the slender.
 * <p>
 * The pack draws every combination as a post effect of its own, {@code cygnus:flashlight_<step>}
 * when steady and {@code cygnus:flashlight_<step>_flicker_<m>} when disturbed, because a post
 * effect takes no parameters at runtime. Step 4 is calm and the strongest, step 1 the most scared
 * and the weakest, but never off: only a visible slender very close puts the light out.
 * </p>
 */
public final class FlashlightEffects {

    /** The namespace of the pack's pipelines. */
    static final String NAMESPACE = "cygnus";

    /** The strongest step, for a calm survivor. */
    static final int STRONGEST_STEP = 4;

    private final double floorCap;
    private final double range;
    private final double closeRange;

    /**
     * Creates the picker.
     *
     * @param floorCap   the sanity floor cap; dread from 0 to it is split into four even steps. A cap
     *                   of 0 means there is no fear floor, and the whole dread range is split instead
     * @param range      how close the slender has to be before he disturbs the light, in blocks
     * @param closeRange below this distance a visible slender puts the light out, in blocks
     * @throws IllegalArgumentException if {@code closeRange} is not below {@code range} or
     *                                  {@code floorCap} is negative
     */
    public FlashlightEffects(double floorCap, int range, int closeRange) {
        if (closeRange >= range) {
            throw new IllegalArgumentException(
                    "The close range (" + closeRange + ") must be below the range (" + range + ")");
        }
        if (floorCap < 0.0D) {
            throw new IllegalArgumentException("The floor cap must not be negative: " + floorCap);
        }
        // The sanity config allows a cap of 0, which turns the fear floor off: the steps then span
        // the whole dread range rather than dividing by zero.
        this.floorCap = floorCap > 0.0D ? floorCap : 1.0D;
        this.range = range;
        this.closeRange = closeRange;
    }

    /**
     * Works out the step of the light from a survivor's dread.
     *
     * @param dread the survivor's dread, 0 (calm) to 1 (scared)
     * @return the step, {@value #STRONGEST_STEP} for calm down to 1 for the most scared
     */
    public int sanityStep(double dread) {
        int band = (int) Math.floor(dread / (this.floorCap / STRONGEST_STEP));
        return Math.clamp(STRONGEST_STEP - band, 1, STRONGEST_STEP);
    }

    /**
     * Works out what the slender does to the light from where he stands and whether he is visible.
     *
     * @param survivor       the survivor's position, or {@code null} if unknown
     * @param slender        the slender's position, or {@code null} without a slender nearby
     * @param slenderVisible whether the slender is visible, which means he is hunting
     * @return the disturbance, {@link Disturbance#NONE} out of range or without a slender
     */
    public Disturbance disturbance(@Nullable Pos survivor, @Nullable Pos slender, boolean slenderVisible) {
        if (survivor == null || slender == null) return Disturbance.NONE;
        double distance = survivor.distance(slender);
        if (distance > this.range) return Disturbance.NONE;
        if (slenderVisible) {
            return distance < this.closeRange ? Disturbance.OFF : Disturbance.FLICKER_3;
        }
        double midpoint = (this.range + this.closeRange) / 2.0D;
        return distance <= midpoint ? Disturbance.FLICKER_2 : Disturbance.FLICKER_1;
    }

    /**
     * Names the pack's pipeline for a step and a disturbance.
     *
     * @param sanityStep  the step, 1 to {@value #STRONGEST_STEP}
     * @param disturbance what the slender does to the light
     * @return the pipeline to switch on, or an empty list if the light is out
     */
    public static List<Key> effectsFor(int sanityStep, Disturbance disturbance) {
        return switch (disturbance) {
            case OFF -> List.of();
            case NONE -> List.of(Key.key(NAMESPACE, "flashlight_" + sanityStep));
            case FLICKER_1 -> List.of(Key.key(NAMESPACE, "flashlight_" + sanityStep + "_flicker_1"));
            case FLICKER_2 -> List.of(Key.key(NAMESPACE, "flashlight_" + sanityStep + "_flicker_2"));
            case FLICKER_3 -> List.of(Key.key(NAMESPACE, "flashlight_" + sanityStep + "_flicker_3"));
        };
    }
}
