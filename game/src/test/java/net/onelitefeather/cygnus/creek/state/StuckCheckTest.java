package net.onelitefeather.cygnus.creek.state;

import net.minestom.server.coordinate.Pos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StuckCheckTest {

    private static final long PATIENCE = 3000L;
    private static final Pos START = new Pos(10, 40, 0);

    private final RecordingBody body = new RecordingBody(START);
    private final StuckCheck check = new StuckCheck(1.0D);

    private CreekContext at(long now) {
        return Contexts.context(now, this.body, Contexts.route(), new ArrayList<>());
    }

    @Test
    @DisplayName("Standing still for too long is being stuck")
    void standingStillIsStuck() {
        this.check.restart(this.at(0L));

        assertFalse(this.check.isStuck(this.at(2999L), PATIENCE));
        assertTrue(this.check.isStuck(this.at(3000L), PATIENCE));
    }

    @Test
    @DisplayName("Getting far enough starts the time over, a small shift does not")
    void onlyRealProgressCounts() {
        this.check.restart(this.at(0L));

        this.body.position = START.add(0.9D, 0, 0);
        assertTrue(this.check.isStuck(this.at(3000L), PATIENCE));

        this.body.position = START.add(1.0D, 0, 0);
        assertFalse(this.check.isStuck(this.at(3000L), PATIENCE));
        assertFalse(this.check.isStuck(this.at(5999L), PATIENCE));
        assertTrue(this.check.isStuck(this.at(6000L), PATIENCE));
    }

    @Test
    @DisplayName("It counts per place and starts over in a new one")
    void countsPerPlace() {
        assertEquals(1, this.check.countAt(START));
        assertEquals(2, this.check.countAt(START.add(StuckCheck.SAME_PLACE, 0, 0)));
        assertEquals(1, this.check.countAt(START.add(20, 0, 0)));
    }
}
