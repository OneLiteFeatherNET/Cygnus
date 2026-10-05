package net.onelitefeather.cygnus.setup.listener;

import net.onelitefeather.cygnus.setup.data.GameData;
import net.onelitefeather.cygnus.setup.util.SetupTags;
import net.onelitefeather.guira.SetupDataService;
import net.onelitefeather.guira.data.SetupData;
import net.theevilreaper.aves.util.Components;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.event.player.PlayerBlockBreakEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.utils.Direction;
import net.minestom.server.utils.MathUtils;
import net.onelitefeather.cygnus.common.Messages;
import net.onelitefeather.cygnus.common.page.FloorPageRules;
import net.onelitefeather.cygnus.common.page.PagePlacementRules;
import net.onelitefeather.cygnus.common.page.PageResource;
import net.onelitefeather.cygnus.common.util.DirectionFaceHelper;
import net.onelitefeather.cygnus.setup.util.SetupMessages;

import java.util.function.Consumer;

public final class PageCreationListener implements Consumer<PlayerBlockBreakEvent> {

    private final SetupDataService setupData;

    public PageCreationListener(SetupDataService setupData) {
        this.setupData = setupData;
    }

    @Override
    public void accept(PlayerBlockBreakEvent event) {
        event.setCancelled(true);

        Player player = event.getPlayer();

        if (!player.hasTag(SetupTags.SETUP_ID_TAG)) return;

        SetupData setupData = this.setupData.get(player.getUuid()).orElse(null);

        if (setupData == null) return;

        if (!(setupData instanceof GameData gameData) || !gameData.hasPageMode()) return;

        Direction direction = MathUtils.getHorizontalDirection(player.getPosition().yaw());

        Vec dir = player.getPosition().direction();

        double directionPitch = Math.toDegrees(-Math.atan2(dir.y(), Math.sqrt(dir.x() * dir.x() + dir.z() * dir.z())));

        if (DirectionFaceHelper.isFloorFace(directionPitch)) {
            Instance instance = player.getInstance();
            if (instance == null) return;
            Vec blockPosition = event.getBlockPosition().asVec();
            Block above = instance.getBlock(blockPosition.add(0, 1, 0));
            placeFloorPage(player, gameData, blockPosition, event.getBlock(), above, direction);
            return;
        }

        if (!DirectionFaceHelper.isValidFace(directionPitch)) {
            String indirectDirection = DirectionFaceHelper.getInvalidDirection(directionPitch).name();
            player.sendMessage(SetupMessages.getInvalidFace(indirectDirection));
            return;
        }

        Vec position = event.getBlockPosition().asVec();
        if (!gameData.addPage(position, direction)) {
            player.sendMessage(SetupMessages.DUPLICATE_PAGE);
            return;
        }

        Component component = Component.text("Created page at: ", NamedTextColor.GRAY)
                .append(Components.convertPoint(position).style(Style.style(NamedTextColor.GOLD)))
                .append(Component.text(" with direction: ", NamedTextColor.GRAY))
                .append(Component.text(direction.name(), NamedTextColor.GREEN));
        player.sendMessage(Messages.withPrefix(component));
    }

    /**
     * Creates a floor page on top of the given block, if the map and the block allow it. The
     * checks run in the order a builder fixes them: the map's permission, the block, the distance.
     *
     * @param player        the builder
     * @param gameData      the setup data of the map
     * @param blockPosition the block the page lies on
     * @param block         that block
     * @param above         the block right above it
     * @param rotation      the horizontal way the builder looks
     */
    static void placeFloorPage(Player player, GameData gameData, Vec blockPosition, Block block, Block above, Direction rotation) {
        FloorPageRules rules = gameData.getFloorPageRules();
        if (rules == null) {
            player.sendMessage(SetupMessages.FLOOR_PAGES_DISABLED);
            return;
        }

        switch (PagePlacementRules.checkBlock(block, above)) {
            case COVERED -> {
                player.sendMessage(SetupMessages.FLOOR_PAGE_COVERED);
                return;
            }
            case NO_FULL_TOP -> {
                player.sendMessage(SetupMessages.FLOOR_PAGE_NO_FULL_TOP);
                return;
            }
            case OK -> {
                // The block works, go on with the map rules
            }
        }

        PageResource page = new PageResource(blockPosition, Direction.DOWN, rotation);
        if (PagePlacementRules.checkMap(rules, gameData.getPageFaces(), page) == PagePlacementRules.MapResult.TOO_CLOSE) {
            double nearest = PagePlacementRules.nearestFloorPage(gameData.getPageFaces(), blockPosition).orElse(0);
            player.sendMessage(SetupMessages.getFloorPageTooClose(nearest, rules.minDistance()));
            return;
        }

        if (!gameData.addPage(page)) {
            player.sendMessage(SetupMessages.DUPLICATE_PAGE);
            return;
        }
        player.sendMessage(SetupMessages.getFloorPageCreated(blockPosition, rotation));
        gameData.sendFloorPageQuota(player);
    }
}
