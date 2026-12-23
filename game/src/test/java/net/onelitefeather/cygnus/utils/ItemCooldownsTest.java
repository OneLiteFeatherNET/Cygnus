package net.onelitefeather.cygnus.utils;

import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.SetCooldownPacket;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ItemCooldownsTest {

    @ParameterizedTest(name = "{0} ms are {1} ticks")
    @CsvSource({"0, 0", "1, 1", "50, 1", "51, 2", "60000, 1200"})
    @DisplayName("Milliseconds are rounded up to whole ticks")
    void millisAreRoundedUp(long millis, int ticks) {
        assertEquals(ticks, ItemCooldowns.ofMillis(Material.ENDER_EYE, millis).cooldownTicks());
    }

    @Test
    @DisplayName("The cooldown is filed under the item's key")
    void groupIsTheItemKey() {
        assertEquals(new SetCooldownPacket("minecraft:ender_eye", 10), ItemCooldowns.ofTicks(Material.ENDER_EYE, 10));
    }
}
