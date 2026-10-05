package net.onelitefeather.cygnus.common.page;

import net.minestom.server.coordinate.Vec;
import net.minestom.server.utils.Direction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FloorPageFilterTest {

    private static PageResource floor(double x) {
        return new PageResource(new Vec(x, 64, 0), Direction.DOWN, Direction.NORTH);
    }

    private static PageResource wall(double x) {
        return new PageResource(new Vec(x, 70, 0), Direction.NORTH);
    }

    private static Set<PageResource> walls(int count) {
        Set<PageResource> walls = new HashSet<>();
        IntStream.range(0, count).forEach(i -> walls.add(wall(i)));
        return walls;
    }

    @Test
    @DisplayName("Without rules every floor page is dropped and every wall page kept")
    void noRules() {
        Set<PageResource> pages = new HashSet<>(walls(3));
        pages.add(floor(0));
        assertEquals(walls(3), FloorPageFilter.filter(pages, null));
    }

    @Test
    @DisplayName("Of two floor pages too close together, the one sorted later is dropped")
    void tooClose() {
        Set<PageResource> pages = new HashSet<>(walls(20));
        pages.add(floor(0));
        pages.add(floor(5));
        pages.add(floor(20));

        Set<PageResource> expected = new HashSet<>(walls(20));
        expected.add(floor(0));
        expected.add(floor(20));
        assertEquals(expected, FloorPageFilter.filter(pages, new FloorPageRules(1.0, 8)));
    }

    @Test
    @DisplayName("Floor pages beyond the quota are dropped, wall pages stay")
    void quota() {
        Set<PageResource> pages = new HashSet<>(walls(8));
        pages.add(floor(0));
        pages.add(floor(10));
        pages.add(floor(20));
        pages.add(floor(30));

        // 12 pages at 25 % allow 3 floor pages, the one with the largest x goes
        Set<PageResource> expected = new HashSet<>(walls(8));
        expected.add(floor(0));
        expected.add(floor(10));
        expected.add(floor(20));
        assertEquals(expected, FloorPageFilter.filter(pages, new FloorPageRules(0.25, 0)));
    }

    @Test
    @DisplayName("The same pages give the same result in any order")
    void deterministic() {
        List<PageResource> pages = new ArrayList<>(walls(8));
        IntStream.range(0, 6).forEach(i -> pages.add(floor(i * 10)));
        FloorPageRules rules = new FloorPageRules(0.25, 0);
        Set<PageResource> first = FloorPageFilter.filter(new LinkedHashSet<>(pages), rules);

        for (int run = 0; run < 10; run++) {
            Collections.shuffle(pages);
            assertEquals(first, FloorPageFilter.filter(new LinkedHashSet<>(pages), rules));
        }
    }
    @Test
    @DisplayName("Two floor pages on the same block keep only one, the same one in any order")
    void sameBlock() {
        PageResource north = new PageResource(new Vec(0, 64, 0), Direction.DOWN, Direction.NORTH);
        PageResource east = new PageResource(new Vec(0, 64, 0), Direction.DOWN, Direction.EAST);
        FloorPageRules rules = new FloorPageRules(1.0, 0);

        Set<PageResource> expected = new HashSet<>(walls(4));
        expected.add(north);
        for (List<PageResource> order : List.of(List.of(north, east), List.of(east, north))) {
            Set<PageResource> pages = new LinkedHashSet<>(order);
            pages.addAll(walls(4));
            assertEquals(expected, FloorPageFilter.filter(pages, rules));
        }
    }
}
