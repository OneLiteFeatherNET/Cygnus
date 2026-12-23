package net.onelitefeather.cygnus.common.dimension;

import net.kyori.adventure.util.RGBLike;
import net.minestom.server.color.Color;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the marker the resource pack's lightmap reads to tell how dark a dimension should be.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.23.0
 */
class DimensionFactoryTest {

    @Test
    @DisplayName("No horror light keeps the vanilla night vision color")
    void zeroIsTheVanillaDefault() {
        assertEquals(new Color(153, 153, 153), Color.fromRGBLike(DimensionFactory.horrorLightMarker(0f)));
    }

    @Test
    @DisplayName("Full horror light is pure red")
    void oneIsPureRed() {
        assertEquals(new Color(255, 0, 0), Color.fromRGBLike(DimensionFactory.horrorLightMarker(1f)));
    }

    @Test
    @DisplayName("The pack reads back the share it was given")
    void thePackReadsBackTheShare() {
        RGBLike marker = DimensionFactory.horrorLightMarker(0.3f);

        // The lightmap computes red minus the larger of green and blue, on channels in [0, 1]
        float read = (marker.red() - Math.max(marker.green(), marker.blue())) / 255f;
        assertEquals(0.3f, read, 0.01f);
    }

    @Test
    @DisplayName("A share outside 0 to 1 is clamped")
    void outOfRangeIsClamped() {
        assertEquals(new Color(153, 153, 153), Color.fromRGBLike(DimensionFactory.horrorLightMarker(-1f)));
        assertEquals(new Color(255, 0, 0), Color.fromRGBLike(DimensionFactory.horrorLightMarker(2f)));
    }
}
