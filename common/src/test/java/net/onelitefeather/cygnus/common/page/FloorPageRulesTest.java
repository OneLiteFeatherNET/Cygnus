package net.onelitefeather.cygnus.common.page;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FloorPageRulesTest {

    @Test
    void validValues() {
        assertDoesNotThrow(() -> new FloorPageRules(0.25, 8));
        assertDoesNotThrow(() -> new FloorPageRules(1.0, 0));
    }

    @ParameterizedTest
    @ValueSource(doubles = { 0, -0.1, 1.01, Double.NaN })
    void invalidShare(double share) {
        assertThrows(IllegalArgumentException.class, () -> new FloorPageRules(share, 8));
    }

    @ParameterizedTest
    @ValueSource(doubles = { -1, Double.NaN, Double.POSITIVE_INFINITY })
    void invalidDistance(double distance) {
        assertThrows(IllegalArgumentException.class, () -> new FloorPageRules(0.25, distance));
    }
}
