package net.onelitefeather.cygnus.creek.state;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.onelitefeather.cygnus.common.creek.CreekRoute;
import net.onelitefeather.cygnus.creek.world.CreekPaths;
import net.onelitefeather.cygnus.creek.world.PathRoute;
import net.onelitefeather.cygnus.creek.world.RouteProvider;
import net.onelitefeather.cygnus.creek.world.SpotFinder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VanishStateTest {

    private static final UUID SURVIVOR = UUID.randomUUID();
    /** At the origin, looking towards positive Z. */
    private static final SurvivorView WATCHER = new SurvivorView(SURVIVOR, new Pos(0, 40, 0, 0, 0), 0.0D, false);
    private static final Pos AHEAD = new Pos(0, 40, 20);
    private static final Pos BEHIND = new Pos(0, 40, -40);

    @Test
    @DisplayName("Entering hides and calms him")
    void enterHidesHim() {
        RecordingBody body = new RecordingBody(new Pos(50, 40, 50));
        body.viewers = Set.of(SURVIVOR);
        body.aggressive = true;
        body.frozen = true;

        new VanishState(1000L).enter(Contexts.context(0L, body, Contexts.route(), new ArrayList<>(), WATCHER));

        assertTrue(body.viewers.isEmpty());
        assertFalse(body.aggressive);
        assertFalse(body.frozen);
        assertEquals(1, body.stops);
    }

    @Test
    @DisplayName("He stays away until the cooldown is over")
    void staysAwayUntilTheCooldown() {
        RecordingBody body = new RecordingBody(new Pos(50, 40, 50));
        VanishState state = new VanishState(1000L);

        assertSame(state, state.tick(Contexts.context(999L, body, Contexts.route(BEHIND), new ArrayList<>(), WATCHER)));
        assertTrue(body.teleports.isEmpty());
    }

    @Test
    @DisplayName("He comes back at a hidden point far from everyone")
    void comesBackHidden() {
        RecordingBody body = new RecordingBody(new Pos(50, 40, 50));
        VanishState state = new VanishState(1000L);

        CreekState next = state.tick(Contexts.context(1000L, body, Contexts.route(AHEAD, BEHIND), new ArrayList<>(), WATCHER));

        assertInstanceOf(PatrolState.class, next);
        assertEquals(List.of(BEHIND), body.teleports);
    }

    @Test
    @DisplayName("Without a fitting point he stays away")
    void staysAwayWithoutAPoint() {
        RecordingBody body = new RecordingBody(new Pos(50, 40, 50));
        VanishState state = new VanishState(1000L);

        assertSame(state, state.tick(Contexts.context(1000L, body, Contexts.route(AHEAD), new ArrayList<>(), WATCHER)));
    }

    @Test
    @DisplayName("Without a fitting point he looks again only after a short pause")
    void pausesAfterAFailedSearch() {
        RecordingBody body = new RecordingBody(new Pos(50, 40, 50));
        VanishState state = new VanishState(1000L);
        state.tick(Contexts.context(1000L, body, Contexts.route(AHEAD), new ArrayList<>(), WATCHER));

        long retry = 1000L + CreekState.SEARCH_RETRY_MILLIS;
        assertSame(state, state.tick(Contexts.context(retry - 1L, body, Contexts.route(BEHIND), new ArrayList<>(), WATCHER)));
        assertInstanceOf(PatrolState.class,
                state.tick(Contexts.context(retry, body, Contexts.route(BEHIND), new ArrayList<>(), WATCHER)));
    }

    @Test
    @DisplayName("Coming back, he stops looking once he has found a hidden point")
    void stopsAtTheFirstHiddenPoint() {
        RecordingBody body = new RecordingBody(new Pos(50, 40, 50));
        AtomicInteger checked = new AtomicInteger();
        SpotFinder counting = new SpotFinder(Contexts.SETTINGS.sightRange(), candidate -> {
            checked.incrementAndGet();
            return Optional.of(candidate);
        });
        Pos[] behind = new Pos[20];
        for (int i = 0; i < behind.length; i++) behind[i] = new Pos(i, 40, -40 - i);
        CreekContext ctx = new CreekContext(1000L, List.of(WATCHER), body, Contexts.route(behind), counting,
                Contexts.NO_ACTIONS, Contexts.CONFIG, Contexts.SETTINGS, new Random(7), HuntCooldowns.none(), new CreekTuning(Contexts.CONFIG, Calm.NONE, CreekMood.NORMAL));

        assertInstanceOf(PatrolState.class, new VanishState(1000L).tick(ctx));
        assertEquals(1, checked.get(), "every point behind the survivor is hidden, so the first one will do");
    }

    @Test
    @DisplayName("Forever means forever")
    void foreverNeverEnds() {
        VanishState state = VanishState.forever();
        RecordingBody body = new RecordingBody(new Pos(50, 40, 50));

        assertTrue(state.isForever());
        assertSame(state, state.tick(Contexts.context(Long.MAX_VALUE - 1, body, Contexts.route(BEHIND), new ArrayList<>(), WATCHER)));
    }

    @Test
    @DisplayName("On a route it comes back far away, not next to where it vanished")
    void comesBackAnywhereOnTheRoute() {
        // the route runs right past the survivor at the origin and ends far behind them
        RouteProvider route = new PathRoute(CreekPaths.of(List.of(CreekRoute.ofPositions("Weg", List.of(
                new Vec(0, 40, 10), new Vec(0, 40, 5), new Vec(0, 40, -5), new Vec(0, 40, -40)))), 3.0D));
        route.next(new Pos(0, 40, 5), _ -> true, new java.util.Random(1));
        RecordingBody body = new RecordingBody(new Pos(0, 40, 5));

        CreekState next = new VanishState(0L).tick(Contexts.context(0L, body, route, new ArrayList<>(), WATCHER));

        assertInstanceOf(PatrolState.class, next);
        assertEquals(List.of(new Pos(0, 40, -40)), body.teleports);
    }
}
