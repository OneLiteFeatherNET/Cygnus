package net.onelitefeather.cygnus.setup.dialog.handler;

import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.IntBinaryTag;
import net.minestom.server.coordinate.Point;
import net.minestom.server.event.player.PlayerCustomClickEvent;
import net.onelitefeather.cygnus.common.page.PageResource;
import net.onelitefeather.cygnus.setup.data.InstanceSetupData;
import net.onelitefeather.cygnus.setup.map.MapDataCategory;
import net.onelitefeather.cygnus.setup.player.SetupPlayer;
import net.onelitefeather.guira.SetupDataService;

public final class DynamicDataHandler implements DialogHandler {

    /** The payload key that says whether the builder goes back to the list after a delete. */
    public static final String REOPEN_LIST = "reopen_list";

    private final SetupDataService dataService;

    public DynamicDataHandler(SetupDataService dataService) {
        this.dataService = dataService;
    }

    /**
     * Tells whether the builder goes back to the list after a delete. A payload without the flag is
     * from a list, like every delete before the page preview.
     *
     * @param payload the payload of the confirmed delete
     * @return {@code true} if the list opens again
     */
    public static boolean reopensList(CompoundBinaryTag payload) {
        return payload.getBoolean(REOPEN_LIST, true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void handle(PlayerCustomClickEvent event, CompoundBinaryTag payload) {
        if (!(payload.get("category_id") instanceof IntBinaryTag idTag)) return;
        MapDataCategory category = MapDataCategory.byId(idTag.value());
        SetupPlayer player = (SetupPlayer) event.getPlayer();

        dataService.get(player.getUuid()).ifPresent(data -> {
            InstanceSetupData setupData = (InstanceSetupData) data;
            switch (category) {
                case SURVIVOR -> deleteSurvivor(player, setupData);
                case PAGE -> deletePage(player, setupData, reopensList(payload));
                default -> {
                    // The other categories have no dynamic data
                }
            }
        });
    }

    /**
     * Deletes the survivor spawn the player marked and opens the survivor list again.
     *
     * @param player    the player who confirmed to delete
     * @param setupData the setup data which holds the spawn
     */
    private void deleteSurvivor(SetupPlayer player, InstanceSetupData setupData) {
        Point survivor = player.getSurvivorToDelete();
        if (survivor == null) return;
        setupData.handleDataContextDelete(MapDataCategory.SURVIVOR, survivor);
        player.setSurvivorToDelete(null);
        setupData.openInventory(InstanceSetupData.InventoryTarget.SURVIVOR);
    }

    /**
     * Deletes the page the player marked.
     *
     * @param player     the player who confirmed to delete
     * @param setupData  the setup data which holds the page
     * @param reopenList whether the page list opens again afterward
     */
    private void deletePage(SetupPlayer player, InstanceSetupData setupData, boolean reopenList) {
        PageResource page = player.getPageResource();
        if (page == null) return;
        // The setup data reads the page from the player, so it is cleared afterward
        setupData.handleDataContextDelete(MapDataCategory.PAGE, page.position());
        player.setPageResource(null);
        if (reopenList) {
            setupData.openInventory(InstanceSetupData.InventoryTarget.PAGE);
        }
    }
}
