package net.onelitefeather.cygnus.flashlight;

import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies which flashlight a survivor gets from their sanity and from where the slender is.
 */
class FlashlightEffectsTest {

    /** The shipped defaults: a floor cap of 0.55, 12 blocks of range, very close below 4. */
    private final FlashlightEffects effects = new FlashlightEffects(0.55, 12, 4);

    private static Pos at(double x) {
        return new Pos(x, 40, 0);
    }

    @Test
    @DisplayName("A calm survivor gets the strongest step")
    void calmIsTheStrongestStep() {
        assertEquals(4, this.effects.sanityStep(0.0));
    }

    @Test
    @DisplayName("The steps are even quarters of the floor cap")
    void quartersOfTheFloorCap() {
        assertEquals(4, this.effects.sanityStep(0.13));
        assertEquals(3, this.effects.sanityStep(0.14));
        assertEquals(2, this.effects.sanityStep(0.30));
        assertEquals(1, this.effects.sanityStep(0.42));
    }

    @Test
    @DisplayName("Dread above the floor cap is the weakest step, never off")
    void aboveTheCapIsTheWeakestStep() {
        assertEquals(1, this.effects.sanityStep(0.9));
    }

    @Test
    @DisplayName("Without a slender nothing disturbs the light")
    void noSlenderMeansNoDisturbance() {
        assertEquals(Disturbance.NONE, this.effects.disturbance(at(0), null, true));
    }

    @Test
    @DisplayName("A slender beyond the range leaves the light steady")
    void beyondRangeIsSteady() {
        assertEquals(Disturbance.NONE, this.effects.disturbance(at(0), at(12.5), true));
    }

    @Test
    @DisplayName("A slender exactly at the range already counts")
    void exactlyAtRangeCounts() {
        assertEquals(Disturbance.FLICKER_3, this.effects.disturbance(at(0), at(12), true));
    }

    @Test
    @DisplayName("An invisible slender in the far half makes the light flicker lightly")
    void invisibleFarHalfFlickersLightly() {
        assertEquals(Disturbance.FLICKER_1, this.effects.disturbance(at(0), at(10), false));
    }

    @Test
    @DisplayName("An invisible slender from the midpoint on makes the light flicker more")
    void invisibleNearHalfFlickersMore() {
        assertEquals(Disturbance.FLICKER_2, this.effects.disturbance(at(0), at(8), false));
        assertEquals(Disturbance.FLICKER_2, this.effects.disturbance(at(0), at(6), false));
    }

    @Test
    @DisplayName("An invisible slender very close never puts the light out")
    void invisibleCloseStaysAtTwo() {
        assertEquals(Disturbance.FLICKER_2, this.effects.disturbance(at(0), at(2), false));
    }

    @Test
    @DisplayName("A visible slender in range makes the light flicker hard")
    void visibleInRangeFlickersHard() {
        assertEquals(Disturbance.FLICKER_3, this.effects.disturbance(at(0), at(8), true));
        assertEquals(Disturbance.FLICKER_3, this.effects.disturbance(at(0), at(4), true));
    }

    @Test
    @DisplayName("A visible slender very close puts the light out")
    void visibleCloseIsOff() {
        assertEquals(Disturbance.OFF, this.effects.disturbance(at(0), at(3.9), true));
    }

    @Test
    @DisplayName("Every step and disturbance maps to the pack's pipeline")
    void keys() {
        assertEquals(List.of(Key.key("cygnus", "flashlight_4")), FlashlightEffects.effectsFor(4, Disturbance.NONE));
        assertEquals(List.of(Key.key("cygnus", "flashlight_2_flicker_3")),
                FlashlightEffects.effectsFor(2, Disturbance.FLICKER_3));
        assertEquals(List.of(Key.key("cygnus", "flashlight_1_flicker_1")),
                FlashlightEffects.effectsFor(1, Disturbance.FLICKER_1));
        assertEquals(List.of(), FlashlightEffects.effectsFor(1, Disturbance.OFF));
    }

    @Test
    @DisplayName("The close range has to be below the range")
    void closeRangeMustBeBelowRange() {
        assertThrows(IllegalArgumentException.class, () -> new FlashlightEffects(0.55, 4, 4));
    }

    @Test
    @DisplayName("Without a fear floor the steps are quarters of the whole dread range")
    void zeroFloorCapUsesTheWholeRange() {
        FlashlightEffects noFloor = new FlashlightEffects(0.0, 12, 4);
        assertEquals(4, noFloor.sanityStep(0.2));
        assertEquals(3, noFloor.sanityStep(0.3));
        assertEquals(1, noFloor.sanityStep(0.8));
    }

    @Test
    @DisplayName("A negative floor cap is rejected")
    void negativeFloorCapIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new FlashlightEffects(-0.1, 12, 4));
    }
}
