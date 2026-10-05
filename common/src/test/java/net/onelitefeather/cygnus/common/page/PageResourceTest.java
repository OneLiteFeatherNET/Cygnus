package net.onelitefeather.cygnus.common.page;

import net.minestom.server.coordinate.Vec;
import net.minestom.server.utils.Direction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

class PageResourceTest {

    @Test
    void testPageResourceCreation() {
        PageResource resource = new PageResource(Vec.ZERO, Direction.EAST);
        assertEquals(Vec.ZERO, resource.position());
        assertNotEquals(Direction.NORTH, resource.face());
        assertNull(resource.rotation());
        assertFalse(resource.isFloor());
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "EAST", "SOUTH", "WEST"})
    @DisplayName("A floor page carries a horizontal rotation")
    void floorPageWithRotation(Direction rotation) {
        PageResource resource = new PageResource(Vec.ZERO, Direction.DOWN, rotation);
        assertTrue(resource.isFloor());
        assertEquals(rotation, resource.rotation());
    }

    @Test
    @DisplayName("A floor page without a rotation is rejected")
    void floorPageWithoutRotation() {
        assertThrows(IllegalArgumentException.class, () -> new PageResource(Vec.ZERO, Direction.DOWN));
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"UP", "DOWN"})
    @DisplayName("A floor page with a vertical rotation is rejected")
    void floorPageWithVerticalRotation(Direction rotation) {
        assertThrows(IllegalArgumentException.class, () -> new PageResource(Vec.ZERO, Direction.DOWN, rotation));
    }

    @Test
    @DisplayName("A wall page with a rotation is rejected")
    void wallPageWithRotation() {
        assertThrows(IllegalArgumentException.class, () -> new PageResource(Vec.ZERO, Direction.NORTH, Direction.EAST));
    }

    @Test
    @DisplayName("UP is never a valid face")
    void upIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PageResource(Vec.ZERO, Direction.UP));
        assertThrows(IllegalArgumentException.class, () -> new PageResource(Vec.ZERO, Direction.UP, Direction.NORTH));
    }
}
