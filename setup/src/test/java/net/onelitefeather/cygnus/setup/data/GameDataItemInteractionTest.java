package net.onelitefeather.cygnus.setup.data;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.instance.Instance;
import net.minestom.server.inventory.AbstractInventory;
import net.minestom.server.network.packet.server.play.SystemChatPacket;
import net.minestom.testing.Collector;
import net.minestom.testing.Env;
import net.minestom.testing.TestConnection;
import net.minestom.testing.extension.MicrotusExtension;
import net.onelitefeather.cygnus.common.Tags;
import net.onelitefeather.cygnus.setup.event.dialog.DialogContext;
import net.onelitefeather.cygnus.setup.event.dialog.DialogRequestEvent;
import net.onelitefeather.cygnus.setup.event.dialog.DialogTarget;
import net.onelitefeather.cygnus.setup.item.SetupItemId;
import net.onelitefeather.cygnus.setup.util.SetupMessages;
import net.theevilreaper.aves.map.MapEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers what each hotbar item of the game map setup does: the mode it switches, what it tells the
 * builder, and which items, inventory or dialog follow.
 */
@ExtendWith(MicrotusExtension.class)
class GameDataItemInteractionTest {

    private static final String ROUTE = "Waldweg";

    private Instance instance;
    private TestConnection connection;
    private Player player;
    private GameData gameData;
    private EventNode<Event> dialogNode;
    private List<DialogRequestEvent> dialogs;

    @BeforeEach
    void setUp(Env env) {
        this.instance = env.createFlatInstance();
        this.connection = env.createConnection();
        this.player = this.connection.connect(this.instance, new Pos(0, 40, 0));
        this.gameData = new GameData(this.player, MapEntry.of(Paths.get("")));
        this.dialogs = new ArrayList<>();
        this.dialogNode = EventNode.all("item-interaction-dialogs");
        this.dialogNode.addListener(DialogRequestEvent.class, this.dialogs::add);
        env.process().eventHandler().addChild(this.dialogNode);
    }

    @AfterEach
    void tearDown(Env env) {
        env.process().eventHandler().removeChild(this.dialogNode);
        this.gameData.reset();
        env.destroyInstance(this.instance, true);
    }

    /** Uses the item and checks everything the builder is told, in order. */
    private void useAndExpect(byte item, Component... messages) {
        Collector<SystemChatPacket> chat = this.connection.trackIncoming(SystemChatPacket.class);
        this.gameData.handleItemInteraction(this.player, item);
        assertEquals(Stream.of(messages).map(GameDataItemInteractionTest::plain).toList(),
                chat.collect().stream().map(packet -> plain(packet.message())).toList());
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    private void assertItem(int slot, byte item) {
        assertEquals(item, this.player.getInventory().getItemStack(slot).getTag(Tags.ITEM_TAG));
    }

    private AbstractInventory opened(Runnable action) {
        this.player.closeInventory();
        action.run();
        AbstractInventory inventory = this.player.getOpenInventory();
        assertNotNull(inventory);
        return inventory;
    }

    private AbstractInventory openedBy(byte item) {
        return opened(() -> this.gameData.handleItemInteraction(this.player, item));
    }

    @Test
    @DisplayName("The page item switches the page mode on and off")
    void pageItemTogglesThePageMode() {
        useAndExpect(SetupItemId.PAGE, SetupMessages.PAGE_MODE_ENABLED, SetupMessages.getModeInform("page"),
                SetupMessages.NO_ACTIVE_PAGE_POOL);
        assertTrue(this.gameData.hasPageMode());
        assertItem(0, SetupItemId.PAGE_POOL_NEW);

        useAndExpect(SetupItemId.PAGE, SetupMessages.PAGE_MODE_DISABLED);
        assertFalse(this.gameData.hasPageMode());
        assertItem(1, SetupItemId.PAGE);
    }

    @Test
    @DisplayName("The leave item ends the page mode and never starts it")
    void leavePageItemEndsThePageMode() {
        this.gameData.swapPageMode();

        useAndExpect(SetupItemId.LEAVE_PAGE, SetupMessages.PAGE_MODE_DISABLED);
        assertFalse(this.gameData.hasPageMode());
        assertItem(1, SetupItemId.PAGE);

        useAndExpect(SetupItemId.LEAVE_PAGE, SetupMessages.PAGE_MODE_DISABLED);
        assertFalse(this.gameData.hasPageMode());
    }

    @Test
    @DisplayName("The survivor item switches the survivor mode on and off")
    void survivorItemTogglesTheSurvivorMode() {
        useAndExpect(SetupItemId.SURVIVOR, SetupMessages.SURVIVOR_MODE_ENABLED, SetupMessages.getModeInform("survivor"));
        assertTrue(this.gameData.hasSurvivorMode());
        assertItem(2, SetupItemId.SPAWNS);

        useAndExpect(SetupItemId.SURVIVOR, SetupMessages.SURVIVOR_MODE_DISABLED);
        assertFalse(this.gameData.hasSurvivorMode());
        assertItem(1, SetupItemId.PAGE);
    }

    @Test
    @DisplayName("The leave item ends the survivor mode and never starts it")
    void leaveModeItemEndsTheSurvivorMode() {
        this.gameData.swapSurvivorMode();

        useAndExpect(SetupItemId.LEAVE_MODE, SetupMessages.SURVIVOR_MODE_DISABLED);
        assertFalse(this.gameData.hasSurvivorMode());
        assertItem(1, SetupItemId.PAGE);

        useAndExpect(SetupItemId.LEAVE_MODE, SetupMessages.SURVIVOR_MODE_DISABLED);
        assertFalse(this.gameData.hasSurvivorMode());
    }

    @Test
    @DisplayName("The creek item switches the creek route mode on and off")
    void creekItemTogglesTheCreekRouteMode() {
        useAndExpect(SetupItemId.CREEK_ROUTES, SetupMessages.CREEK_MODE_ENABLED, SetupMessages.getModeInform("creek route"));
        assertTrue(this.gameData.hasCreekRouteMode());
        assertItem(0, SetupItemId.CREEK_NEW);
        this.gameData.createCreekRoute(ROUTE);

        useAndExpect(SetupItemId.CREEK_ROUTES, SetupMessages.CREEK_MODE_DISABLED);
        assertFalse(this.gameData.hasCreekRouteMode());
        assertEquals(0, this.gameData.activeCreekPointCount());
        assertItem(1, SetupItemId.PAGE);
    }

    @Test
    @DisplayName("The creek item is refused while another mode is on")
    void creekItemIsRefusedInAnotherMode() {
        this.gameData.swapSurvivorMode();
        useAndExpect(SetupItemId.CREEK_ROUTES, SetupMessages.getModeInform("survivor"));

        this.gameData.swapPageMode();
        useAndExpect(SetupItemId.CREEK_ROUTES, SetupMessages.getModeInform("page"));

        assertFalse(this.gameData.hasCreekRouteMode());
    }

    @Test
    @DisplayName("The leave item ends the creek route mode and never starts it")
    void creekLeaveItemEndsTheCreekRouteMode() {
        this.gameData.swapCreekRouteMode();

        useAndExpect(SetupItemId.CREEK_LEAVE, SetupMessages.CREEK_MODE_DISABLED);
        assertFalse(this.gameData.hasCreekRouteMode());
        assertItem(1, SetupItemId.PAGE);

        useAndExpect(SetupItemId.CREEK_LEAVE, SetupMessages.CREEK_MODE_DISABLED);
        assertFalse(this.gameData.hasCreekRouteMode());
    }

    @Test
    @DisplayName("Each list item opens its own inventory, any other item the general one")
    void listItemsOpenTheirInventories() {
        AbstractInventory general = openedBy(SetupItemId.DATA);
        AbstractInventory spawns = openedBy(SetupItemId.SPAWNS);
        AbstractInventory pages = openedBy(SetupItemId.PAGES);
        AbstractInventory pools = openedBy(SetupItemId.PAGE_POOLS);
        AbstractInventory routes = openedBy(SetupItemId.CREEK_LIST);

        assertSame(opened(() -> this.gameData.openInventory(InstanceSetupData.InventoryTarget.GENERAL)), general);
        assertSame(opened(() -> this.gameData.openInventory(InstanceSetupData.InventoryTarget.SURVIVOR)), spawns);
        assertSame(opened(() -> this.gameData.openInventory(InstanceSetupData.InventoryTarget.PAGE)), pages);
        assertEquals(5, new HashSet<>(List.of(general, spawns, pages, pools, routes)).size());
    }

    @Test
    @DisplayName("The new items ask for a name")
    void newItemsRequestTheNameDialogs() {
        useAndExpect(SetupItemId.PAGE_POOL_NEW);
        useAndExpect(SetupItemId.CREEK_NEW);

        assertEquals(List.of(DialogTarget.PAGE_POOL_NAME, DialogTarget.CREEK_ROUTE_NAME),
                this.dialogs.stream().map(DialogRequestEvent::getTarget).toList());
    }

    @Test
    @DisplayName("Finishing a page pool names it, without one the builder is told nothing")
    void poolFinishItemNamesThePool() {
        this.gameData.createPagePool("nord");

        useAndExpect(SetupItemId.PAGE_POOL_FINISH, SetupMessages.getPagePoolFinished("nord"));
        useAndExpect(SetupItemId.PAGE_POOL_FINISH);

        assertItem(0, SetupItemId.PAGE_POOL_NEW);
    }

    @Test
    @DisplayName("Undo removes the last point, or says why it cannot")
    void undoItemRemovesTheLastPoint() {
        useAndExpect(SetupItemId.CREEK_UNDO, SetupMessages.NO_ACTIVE_CREEK_ROUTE);
        this.gameData.createCreekRoute(ROUTE);
        useAndExpect(SetupItemId.CREEK_UNDO, SetupMessages.NO_CREEK_POINT_TO_REMOVE);
        this.gameData.addCreekPoint(new Vec(1, 80, 1));
        this.gameData.addCreekPoint(new Vec(5, 80, 1));

        useAndExpect(SetupItemId.CREEK_UNDO, SetupMessages.getCreekPointRemoved(ROUTE, 1));

        assertEquals(1, this.gameData.activeCreekPointCount());
    }

    @Test
    @DisplayName("Finishing a route warns when it has too few points")
    void creekFinishItemWarnsAboutShortRoutes() {
        useAndExpect(SetupItemId.CREEK_FINISH);
        this.gameData.createCreekRoute("Kurz");
        this.gameData.addCreekPoint(new Vec(1, 80, 1));
        useAndExpect(SetupItemId.CREEK_FINISH, SetupMessages.getCreekRouteFinished("Kurz", 1),
                SetupMessages.CREEK_ROUTE_NOT_USABLE);
        this.gameData.createCreekRoute(ROUTE);
        this.gameData.addCreekPoint(new Vec(1, 80, 1));
        this.gameData.addCreekPoint(new Vec(5, 80, 1));

        useAndExpect(SetupItemId.CREEK_FINISH, SetupMessages.getCreekRouteFinished(ROUTE, 2));

        assertItem(0, SetupItemId.CREEK_NEW);
    }

    @Test
    @DisplayName("The pause item opens the dialog with the pauses of the active route")
    void pauseItemRequestsThePauseDialog() {
        useAndExpect(SetupItemId.CREEK_PAUSE, SetupMessages.NO_ACTIVE_CREEK_ROUTE);
        this.gameData.createCreekRoute(ROUTE);
        useAndExpect(SetupItemId.CREEK_PAUSE);
        this.gameData.addCreekPoint(new Vec(1, 80, 1));
        this.gameData.setCreekStartPause(1000);
        useAndExpect(SetupItemId.CREEK_PAUSE);
        this.gameData.addCreekPoint(new Vec(5, 80, 1));
        this.gameData.setCreekEndPause(2000);
        useAndExpect(SetupItemId.CREEK_PAUSE);

        assertEquals(Set.of(DialogTarget.CREEK_ROUTE_PAUSE),
                Set.copyOf(this.dialogs.stream().map(DialogRequestEvent::getTarget).toList()));
        assertEquals(List.of(new DialogContext.CreekPauseContext(ROUTE, 0, 0),
                        new DialogContext.CreekPauseContext(ROUTE, 1000, 0),
                        new DialogContext.CreekPauseContext(ROUTE, 1000, 2000)),
                this.dialogs.stream().map(DialogRequestEvent::getContext).toList());
    }
}
