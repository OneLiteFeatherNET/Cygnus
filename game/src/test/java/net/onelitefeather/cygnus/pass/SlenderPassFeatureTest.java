package net.onelitefeather.cygnus.pass;

import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.testing.Env;
import net.minestom.testing.extension.MicrotusExtension;
import net.onelitefeather.cygnus.stats.InMemorySlenderPassRepository;
import net.onelitefeather.cygnus.utils.Items;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.Clock;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the lobby item of the slender pass on real inventories: who carries it before, during and after a
 * reservation.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.22.0
 */
@ExtendWith(MicrotusExtension.class)
class SlenderPassFeatureTest {

    private Player holder;
    private Player other;
    private SlenderPassService service;
    private SlenderPassFeature feature;

    @BeforeEach
    void setUp(Env env) {
        Instance instance = env.createFlatInstance();
        this.holder = env.createPlayer(instance);
        this.other = env.createPlayer(instance);
        InMemorySlenderPassRepository repository = new InMemorySlenderPassRepository(Clock.systemUTC());
        repository.give(this.holder.getUuid(), 1).join();
        var connections = env.process().connection();
        this.service = new SlenderPassService(repository, Runnable::run, connections::getOnlinePlayerByUuid,
                connections::getOnlinePlayers, () -> true, new ConnectionPassFeedback(connections), (_, _, _) -> {
        });
        this.feature = new SlenderPassFeature(this.service, connections);
        this.service.onLobbyJoin(this.holder);
        this.service.onLobbyJoin(this.other);
    }

    private static ItemStack item(Player player) {
        return player.getInventory().getItemStack(Items.PASS_SLOT);
    }

    private void use() {
        this.feature.node().call(new PlayerUseItemEvent(this.holder, PlayerHand.MAIN, item(this.holder), 0L));
    }

    @Test
    @DisplayName("A right click reserves and takes the item from everybody")
    void useTakesTheItemFromEverybody() {
        assertTrue(Items.isPassItem(item(this.holder)));
        assertTrue(Items.isPassItem(item(this.other)));

        use();

        assertEquals(Optional.of(this.holder.getUuid()), this.service.reservedBy());
        assertFalse(Items.isPassItem(item(this.holder)));
        assertFalse(Items.isPassItem(item(this.other)));
    }

    @Test
    @DisplayName("A second click that was already on its way does not cancel")
    void lateSecondClickKeepsTheReservation() {
        ItemStack stack = item(this.holder);
        use();

        this.feature.node().call(new PlayerUseItemEvent(this.holder, PlayerHand.MAIN, stack, 0L));

        assertEquals(Optional.of(this.holder.getUuid()), this.service.reservedBy());
    }

    @Test
    @DisplayName("When the holder leaves, the others get the item back")
    void disconnectGivesTheItemBack() {
        use();

        this.feature.node().call(new PlayerDisconnectEvent(this.holder));

        assertEquals(Optional.empty(), this.service.reservedBy());
        assertTrue(Items.isPassItem(item(this.other)));
    }
}
