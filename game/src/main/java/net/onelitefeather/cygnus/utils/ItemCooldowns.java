package net.onelitefeather.cygnus.utils;

import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.SetCooldownPacket;

/**
 * Builds the packets that show a cooldown on an item. They only change what the client shows, the
 * server has to check the cooldown itself.
 *
 * @author theEvilReaper
 * @since 2.22.0
 */
public final class ItemCooldowns {

    private static final double MILLIS_PER_TICK = 50.0D;

    /**
     * Rounds up to whole ticks, so the client never hands the item back before the server does.
     *
     * @param material the item's material
     * @param millis   the cooldown in milliseconds, {@code 0} clears it
     * @return the packet
     */
    public static SetCooldownPacket ofMillis(Material material, long millis) {
        return ofTicks(material, (int) Math.ceil(millis / MILLIS_PER_TICK));
    }

    /**
     * @param material the item's material
     * @param ticks    the cooldown in ticks, {@code 0} clears it
     * @return the packet
     */
    public static SetCooldownPacket ofTicks(Material material, int ticks) {
        // Without a cooldown component the client files the cooldown under the item's key.
        return new SetCooldownPacket(material.key().asString(), ticks);
    }

    private ItemCooldowns() {
        throw new UnsupportedOperationException("This class cannot be instantiated");
    }
}
