package net.onelitefeather.cygnus.common.page;

import net.minestom.server.coordinate.Vec;
import net.minestom.server.instance.block.Block;
import net.minestom.server.utils.Direction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PagePlacementRulesTest {

    private static final FloorPageRules RULES = new FloorPageRules(0.25, 8);

    private static PageResource floor(double x) {
        return new PageResource(new Vec(x, 64, 0), Direction.DOWN, Direction.NORTH);
    }

    private static PageResource wall(double x) {
        return new PageResource(new Vec(x, 64, 0), Direction.NORTH);
    }

    @Test
    @DisplayName("A full block with air above is a valid spot")
    void fullBlockWithAirAbove() {
        assertEquals(PagePlacementRules.BlockResult.OK, PagePlacementRules.checkBlock(Block.STONE, Block.AIR));
        assertEquals(PagePlacementRules.BlockResult.OK,
                PagePlacementRules.checkBlock(Block.STONE_SLAB.withProperty("type", "top"), Block.AIR));
    }

    @Test
    @DisplayName("Anything above the block covers the page")
    void coveredSpot() {
        assertEquals(PagePlacementRules.BlockResult.COVERED, PagePlacementRules.checkBlock(Block.STONE, Block.STONE));
        assertEquals(PagePlacementRules.BlockResult.COVERED, PagePlacementRules.checkBlock(Block.STONE, Block.TORCH));
    }

    @Test
    @DisplayName("A block without a full top surface is rejected")
    void noFullTop() {
        assertEquals(PagePlacementRules.BlockResult.NO_FULL_TOP, PagePlacementRules.checkBlock(Block.STONE_SLAB, Block.AIR));
        assertEquals(PagePlacementRules.BlockResult.NO_FULL_TOP, PagePlacementRules.checkBlock(Block.WHITE_CARPET, Block.AIR));
        assertEquals(PagePlacementRules.BlockResult.NO_FULL_TOP, PagePlacementRules.checkBlock(Block.OAK_FENCE, Block.AIR));
    }

    @Test
    @DisplayName("Without rules the map allows no floor pages")
    void disabledWithoutRules() {
        assertEquals(PagePlacementRules.MapResult.DISABLED, PagePlacementRules.checkMap(null, Set.of(), floor(0)));
    }

    @Test
    @DisplayName("Two floor pages keep the minimum distance")
    void minimumDistance() {
        assertEquals(PagePlacementRules.MapResult.TOO_CLOSE, PagePlacementRules.checkMap(RULES, Set.of(floor(0)), floor(7.9)));
        assertEquals(PagePlacementRules.MapResult.OK, PagePlacementRules.checkMap(RULES, Set.of(floor(0)), floor(8)));
    }

    @Test
    @DisplayName("Wall pages do not count for the distance")
    void wallPagesIgnored() {
        assertEquals(PagePlacementRules.MapResult.OK, PagePlacementRules.checkMap(RULES, Set.of(wall(1)), floor(0)));
    }

    @Test
    void nearestFloorPage() {
        assertEquals(3.0, PagePlacementRules.nearestFloorPage(List.of(floor(10), floor(3), wall(1)), new Vec(0, 64, 0)).orElseThrow());
        assertTrue(PagePlacementRules.nearestFloorPage(List.of(wall(1)), new Vec(0, 64, 0)).isEmpty());
    }

    @Test
    void countFloorPages() {
        assertEquals(2, PagePlacementRules.countFloorPages(List.of(floor(0), floor(10), wall(1))));
    }

    @Test
    @DisplayName("The quota rounds down, without falling for floating point errors")
    void quota() {
        assertEquals(3, PagePlacementRules.maxFloorPages(RULES, 12));
        assertEquals(0, PagePlacementRules.maxFloorPages(RULES, 3));
        assertEquals(29, PagePlacementRules.maxFloorPages(new FloorPageRules(0.29, 0), 100));
        assertEquals(5, PagePlacementRules.maxFloorPages(new FloorPageRules(1.0, 0), 5));
    }
}
