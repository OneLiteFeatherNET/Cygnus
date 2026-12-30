package net.onelitefeather.cygnus.lure;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LureStateTest {

    @Test
    @DisplayName("Asking whether a roll is due does not use it up")
    void askingKeepsTheRoll() {
        LureState state = new LureState();

        assertTrue(state.rollDue(0L));
        assertTrue(state.rollDue(0L));
    }

    @Test
    @DisplayName("After a roll the next one is due once the pause is over")
    void rollingSetsTheNextOne() {
        LureState state = new LureState();

        state.rolled(1_000L);

        assertFalse(state.rollDue(1_000L + LureState.ROLL_MILLIS - 1));
        assertTrue(state.rollDue(1_000L + LureState.ROLL_MILLIS));
    }
}
