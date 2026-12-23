package net.onelitefeather.cygnus.setup.inventory.slot;

import net.minestom.server.entity.Player;
import net.minestom.server.inventory.click.Click;
import net.theevilreaper.aves.inventory.click.ClickHolder;
import net.theevilreaper.aves.inventory.slot.Slot;

import java.util.function.BiConsumer;

/**
 * A named entry of an overview. Left click closes the overview and selects the entry, right click deletes it.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.23.0
 */
abstract class SelectableSlot extends Slot {

    /**
     * Creates the slot.
     *
     * @param name   the entry's name
     * @param select called with the clicking player and the name on a left click
     * @param delete called with the clicking player and the name on a right click
     */
    protected SelectableSlot(String name, BiConsumer<Player, String> select, BiConsumer<Player, String> delete) {
        this.setClick((player, _, click, _, result) -> {
            result.accept(ClickHolder.cancelClick());
            switch (click) {
                case Click.Left _ -> {
                    player.closeInventory();
                    select.accept(player, name);
                }
                case Click.Right _ -> delete.accept(player, name);
                default -> {
                    // Nothing to do here
                }
            }
        });
    }
}
