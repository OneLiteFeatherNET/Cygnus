package net.onelitefeather.cygnus.common.map.adapter;

import net.minestom.server.color.Color;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.utils.Direction;
import net.onelitefeather.cygnus.common.dimension.MapAtmosphere;
import net.onelitefeather.cygnus.common.dimension.StaticDimensionPreset;
import net.onelitefeather.cygnus.common.map.GameMap;
import net.onelitefeather.cygnus.common.page.FloorPageRules;
import net.onelitefeather.cygnus.common.page.PageResource;
import net.onelitefeather.cygnus.common.util.GsonHelper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameMapAdapterTest {

    @Test
    void testDeserializeCompleteMap() {
        String json = """
                {
                  "name": "Forest",
                  "spawn": { "x": 0.0, "y": 64.0, "z": 0.0, "yaw": 0.0, "pitch": 0.0 },
                  "slenderSpawn": { "x": 10.0, "y": 64.0, "z": 10.0, "yaw": 0.0, "pitch": 0.0 },
                  "pageFaces": [],
                  "survivorSpawns": [],
                  "builders": ["Builder1"]
                }
                """;

        GameMap gameMap = GsonHelper.GSON.fromJson(json, GameMap.class);

        assertNotNull(gameMap);
        assertEquals("Forest", gameMap.name());
        assertNotNull(gameMap.spawn());
        assertNotNull(gameMap.getSlenderSpawn());
        assertNotNull(gameMap.getPageFaces());
        assertTrue(gameMap.getPageFaces().isEmpty());
        assertNotNull(gameMap.getSurvivorSpawns());
        assertTrue(gameMap.getSurvivorSpawns().isEmpty());
        assertEquals(1, gameMap.builders().size());
    }

    @Test
    void testDeserializeIncompleteMapWithMissingFields() {
        String json = """
                {
                  "name": "IncompleteMap"
                }
                """;

        GameMap gameMap = GsonHelper.GSON.fromJson(json, GameMap.class);

        assertNotNull(gameMap);
        assertEquals("IncompleteMap", gameMap.name());
        assertNull(gameMap.getSlenderSpawn());
        assertNotNull(gameMap.getPageFaces());
        assertTrue(gameMap.getPageFaces().isEmpty());
        assertNotNull(gameMap.getSurvivorSpawns());
        assertTrue(gameMap.getSurvivorSpawns().isEmpty());
        assertNotNull(gameMap.builders());
        assertTrue(gameMap.builders().isEmpty());
    }

    @Test
    void testDeserializeMapWithNullCollections() {
        String json = """
                {
                  "name": "NullCollectionsMap",
                  "pageFaces": null,
                  "survivorSpawns": null,
                  "builders": null
                }
                """;

        GameMap gameMap = GsonHelper.GSON.fromJson(json, GameMap.class);

        assertNotNull(gameMap);
        assertEquals("NullCollectionsMap", gameMap.name());
        assertNotNull(gameMap.getPageFaces());
        assertTrue(gameMap.getPageFaces().isEmpty());
        assertNotNull(gameMap.getSurvivorSpawns());
        assertTrue(gameMap.getSurvivorSpawns().isEmpty());
        assertNotNull(gameMap.builders());
        assertTrue(gameMap.builders().isEmpty());
    }

    @Test
    void readsTheAtmosphereBlock() {
        String json = """
                {
                  "name": "Granskoga",
                  "atmosphere": {
                    "fogColor": "#0F6034",
                    "skyLightColor": "#12693C",
                    "skyColor": "#000000",
                    "skyLightFactor": 0.008,
                    "fogStartDistance": 0.0,
                    "fogEndDistance": 48.0,
                    "skyFogEndDistance": 32.0
                  }
                }
                """;

        GameMap gameMap = GsonHelper.GSON.fromJson(json, GameMap.class);

        assertNotNull(gameMap.getAtmosphere());
        assertEquals(new Color(15, 96, 52), gameMap.getAtmosphere().fogColor());
        assertEquals(48f, gameMap.getAtmosphere().fogEndDistance());
        assertEquals(0.008f, gameMap.getAtmosphere().skyLightFactor());
    }

    @Test
    void leavesTheAtmosphereNullWhenAbsent() {
        GameMap gameMap = GsonHelper.GSON.fromJson("{ \"name\": \"Granskoga\" }", GameMap.class);

        assertNull(gameMap.getAtmosphere());
    }

    @Test
    void survivesARoundTripThroughJson() {
        MapAtmosphere atmosphere = MapAtmosphere.from(StaticDimensionPreset.DENSE_FOG);
        GameMap map = new GameMap("Granskoga", null, null, Set.of(), Set.of(), List.of(), atmosphere);

        GameMap parsed = GsonHelper.GSON.fromJson(GsonHelper.GSON.toJson(map), GameMap.class);

        assertEquals(atmosphere, parsed.getAtmosphere());
    }

    @Test
    void omitsPageFacesFromTheSerializedJson() {
        PageResource page = new PageResource(new Vec(1, 2, 3), net.minestom.server.utils.Direction.NORTH);
        GameMap map = new GameMap("Forest", null, null, Set.of(page), Set.of(), List.of(), null);

        String json = GsonHelper.GSON.toJson(map);

        assertFalse(json.contains("pageFaces"));
    }

    @Test
    void stillReadsPageFacesInlinedByAnOldMapFile() {
        String json = """
                {
                  "name": "Forest",
                  "pageFaces": [ { "face": "NORTH", "position": { "x": 1.0, "y": 2.0, "z": 3.0 } } ]
                }
                """;

        GameMap gameMap = GsonHelper.GSON.fromJson(json, GameMap.class);

        assertEquals(Set.of(new PageResource(new Vec(1, 2, 3), Direction.NORTH)), gameMap.getPageFaces());
    }
    @Test
    void testMapWithoutFloorPagesHasNoRules() {
        GameMap gameMap = GsonHelper.GSON.fromJson("{\"name\":\"Forest\"}", GameMap.class);
        assertNull(gameMap.getFloorPages());
    }

    @Test
    void testFloorPagesAreRead() {
        GameMap gameMap = GsonHelper.GSON.fromJson("""
                { "name": "Forest", "floorPages": { "maxShare": 0.25, "minDistance": 8.0 } }
                """, GameMap.class);
        assertEquals(new FloorPageRules(0.25, 8.0), gameMap.getFloorPages());
    }

    @Test
    void testInvalidFloorPagesAreRejected() {
        assertThrows(RuntimeException.class, () -> GsonHelper.GSON.fromJson("""
                { "name": "Forest", "floorPages": { "maxShare": 2.0, "minDistance": 8.0 } }
                """, GameMap.class));
    }

    @Test
    void testFloorPagesSurviveARoundTrip() {
        GameMap map = new GameMap("Forest", null, null, Set.of(), Set.of(), List.of(), null, List.of(),
                new FloorPageRules(0.5, 4.0));
        GameMap read = GsonHelper.GSON.fromJson(GsonHelper.GSON.toJson(map), GameMap.class);
        assertEquals(new FloorPageRules(0.5, 4.0), read.getFloorPages());
    }
}
