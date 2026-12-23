package net.onelitefeather.cygnus.flashlight;

/**
 * What the slender does to a survivor's flashlight, the plainer the danger the stronger.
 * <p>
 * An invisible slender nearby only makes it flicker, so the survivor senses something without
 * knowing. A visible one, hunting, makes it flicker hard and puts it out once he is very close.
 * </p>
 */
public enum Disturbance {

    /** The slender is out of range or not there: the light is steady. */
    NONE,

    /** Rare, light dips: an invisible slender in the far half of the range. */
    FLICKER_1,

    /** More frequent, deeper dips: an invisible slender from the middle of the range on. */
    FLICKER_2,

    /** Frequent, hard dips: a visible slender in range. */
    FLICKER_3,

    /** The light is out: a visible slender very close. */
    OFF
}
