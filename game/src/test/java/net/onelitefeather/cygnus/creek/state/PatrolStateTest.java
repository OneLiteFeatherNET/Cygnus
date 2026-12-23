package net.onelitefeather.cygnus.creek.state;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.onelitefeather.cygnus.common.config.CreekConfig;
import net.onelitefeather.cygnus.common.creek.CreekRoute;
import net.onelitefeather.cygnus.creek.world.CreekPaths;
import net.onelitefeather.cygnus.creek.world.PathRoute;
import net.onelitefeather.cygnus.creek.world.RouteProvider;
import net.onelitefeather.cygnus.creek.world.RouteStep;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PatrolStateTest {

    private static final UUID FIRST = UUID.randomUUID();
    private static final UUID SECOND = UUID.randomUUID();
    private static final Pos A = new Pos(30, 40, 0);
    private static final Pos B = new Pos(-30, 40, 0);

    private static SurvivorView far(UUID id, double dread, boolean sees) {
        return new SurvivorView(id, new Pos(0, 40, -60, 0, 0), dread, sees);
    }

    private static SurvivorView at(UUID id, double z) {
        return new SurvivorView(id, new Pos(0, 40, z), 0.0D, false);
    }

    /** Like {@link #at}, but with a wall between them and him. */
    private static SurvivorView hidden(UUID id, double z) {
        return new SurvivorView(id, new Pos(0, 40, z), 0.0D, false, false);
    }

    // ---- walking, carried over from the wander behaviour ----

    @Test
    @DisplayName("Entering shows him to every survivor")
    void enterShowsHimToEveryone() {
        RecordingBody body = new RecordingBody(Pos.ZERO);
        new PatrolState().enter(Contexts.context(0L, body, Contexts.route(A), new ArrayList<>(),
                far(FIRST, 0.0D, false), new SurvivorView(SECOND, new Pos(40, 40, 40), 0.0D, false)));

        assertEquals(Set.of(FIRST, SECOND), body.viewers);
    }

    @Test
    @DisplayName("He walks to the next point")
    void walksToTheNextPoint() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        CreekContext ctx = Contexts.context(0L, body, Contexts.route(A), new ArrayList<>(), far(FIRST, 0.0D, false));
        state.enter(ctx);

        assertSame(state, state.tick(ctx));
        assertEquals(A, body.goal);
        assertEquals(Contexts.CONFIG.wander().speed(), body.speed);
    }

    @Test
    @DisplayName("Spotted from afar, he stops and looks back for a moment")
    void pausesWhenSpotted() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        SurvivorView watcher = far(FIRST, 0.0D, true);
        state.enter(Contexts.context(0L, body, Contexts.route(A), new ArrayList<>(), watcher));

        state.tick(Contexts.context(0L, body, Contexts.route(A), new ArrayList<>(), watcher));
        assertNull(body.goal);
        assertEquals(watcher.eyes(), body.lookedAt);

        state.tick(Contexts.context(1499L, body, Contexts.route(A), new ArrayList<>(), watcher));
        assertNull(body.goal);

        state.tick(Contexts.context(1500L, body, Contexts.route(A), new ArrayList<>(), watcher));
        assertEquals(A, body.goal);
    }

    @Test
    @DisplayName("Making no progress, he picks another point")
    void picksAnotherPointWhenStuck() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        AtomicInteger calls = new AtomicInteger();
        RouteProvider cycling = (_, _, _) -> Optional.of(new RouteStep(calls.getAndIncrement() % 2 == 0 ? A : B, 0));
        PatrolState state = new PatrolState();
        state.enter(Contexts.context(0L, body, cycling, new ArrayList<>(), far(FIRST, 0.0D, false)));

        state.tick(Contexts.context(0L, body, cycling, new ArrayList<>(), far(FIRST, 0.0D, false)));
        assertEquals(A, body.goal);

        state.tick(Contexts.context(2999L, body, cycling, new ArrayList<>(), far(FIRST, 0.0D, false)));
        assertEquals(A, body.goal);

        state.tick(Contexts.context(3000L, body, cycling, new ArrayList<>(), far(FIRST, 0.0D, false)));
        assertEquals(B, body.goal);
    }

    @Test
    @DisplayName("Sent to the same point again after getting stuck, he looks for a new way there")
    void looksForANewWayWhenStuck() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        state.enter(stuckAt(0L, body, false));
        state.tick(stuckAt(0L, body, false));
        int stops = body.stops;

        state.tick(stuckAt(3000L, body, false));

        assertEquals(stops + 1, body.stops, "stopping makes the body forget the way that did not work");
        assertEquals(A, body.goal);
    }

    @Test
    @DisplayName("Stuck in the same place again and again, he disappears and turns up elsewhere")
    void vanishesWhenStuckForGood() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        state.enter(stuckAt(0L, body, false));
        state.tick(stuckAt(0L, body, false));

        assertSame(state, state.tick(stuckAt(3000L, body, false)));
        assertSame(state, state.tick(stuckAt(6000L, body, false)));
        assertInstanceOf(VanishState.class, state.tick(stuckAt(9000L, body, false)));
    }

    @Test
    @DisplayName("Stuck for good, he does not disappear while someone looks at him")
    void staysWhileWatchedWhenStuck() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        state.enter(stuckAt(0L, body, false));
        for (long now = 0L; now <= 8900L; now += 100L) {
            state.tick(stuckAt(now, body, false));
        }

        for (long now = 9000L; now <= 20_000L; now += 100L) {
            assertSame(state, state.tick(stuckAt(now, body, true)));
        }
    }

    @Test
    @DisplayName("Getting stuck in different places does not make him disappear")
    void keepsWalkingWhenStuckElsewhere() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        state.enter(stuckAt(0L, body, false));

        for (int place = 0; place < 5; place++) {
            body.position = new Pos(0, 40, -10.0D * place);
            long start = place * 4000L;
            assertSame(state, state.tick(stuckAt(start, body, false)));
            assertSame(state, state.tick(stuckAt(start + 3000L, body, false)));
        }
    }

    /** A step with a route that only ever offers the same point. */
    private static CreekContext stuckAt(long now, RecordingBody body, boolean watched) {
        RouteProvider same = (_, _, _) -> Optional.of(new RouteStep(A, 0));
        return Contexts.context(now, body, same, new ArrayList<>(), far(FIRST, 0.0D, watched));
    }

    @Test
    @DisplayName("With nowhere to go he stands still")
    void standsStillWithoutAPoint() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        CreekContext ctx = Contexts.context(0L, body, Contexts.route(), new ArrayList<>(), far(FIRST, 0.0D, false));
        state.enter(ctx);

        assertSame(state, state.tick(ctx));
        assertNull(body.goal);
        assertTrue(body.stops > 0);
    }

    @Test
    @DisplayName("Someone who leaves the survivors stops seeing him")
    void dropsViewersWhoLeaveTheSurvivors() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        SurvivorView second = new SurvivorView(SECOND, new Pos(40, 40, 40), 0.0D, false);
        state.enter(Contexts.context(0L, body, Contexts.route(A), new ArrayList<>(), far(FIRST, 0.0D, false), second));

        state.tick(Contexts.context(100L, body, Contexts.route(A), new ArrayList<>(), far(FIRST, 0.0D, false)));

        assertEquals(Set.of(FIRST), body.viewers);
    }

    @Test
    @DisplayName("While the survivors stay the same he is not shown again, but a new one sees him at once")
    void showsOnlyWhenTheSurvivorsChange() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        SurvivorView second = new SurvivorView(SECOND, new Pos(40, 40, 40), 0.0D, false);
        state.enter(Contexts.context(0L, body, Contexts.route(A), new ArrayList<>(), far(FIRST, 0.0D, false)));

        state.tick(Contexts.context(100L, body, Contexts.route(A), new ArrayList<>(), far(FIRST, 0.0D, false)));
        state.tick(Contexts.context(200L, body, Contexts.route(A), new ArrayList<>(), far(FIRST, 0.0D, false)));
        assertEquals(1, body.shows);

        state.tick(Contexts.context(300L, body, Contexts.route(A), new ArrayList<>(), far(FIRST, 0.0D, false), second));
        assertEquals(2, body.shows);
        assertEquals(Set.of(FIRST, SECOND), body.viewers);
    }

    /** Hands out A, then B, then A again, each with the given pause. */
    private static RouteProvider alternating(int pauseMillis) {
        AtomicInteger calls = new AtomicInteger();
        return (_, _, _) -> Optional.of(new RouteStep(calls.getAndIncrement() % 2 == 0 ? A : B, pauseMillis));
    }

    private static CreekContext at(long now, RecordingBody body, RouteProvider route, CreekConfig config) {
        return Contexts.context(now, body, route, config, far(FIRST, 0.0D, false));
    }

    @Test
    @DisplayName("Arriving at a point with a pause, it rests there")
    void restsAtAPointWithAPause() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        RouteProvider route = alternating(2000);
        PatrolState state = new PatrolState();
        state.enter(at(0L, body, route, Contexts.CONFIG));
        state.tick(at(0L, body, route, Contexts.CONFIG));
        assertEquals(A, body.goal);

        body.position = A;
        state.tick(at(100L, body, route, Contexts.CONFIG));
        assertNull(body.goal);
        state.tick(at(2099L, body, route, Contexts.CONFIG));
        assertNull(body.goal);

        state.tick(at(2100L, body, route, Contexts.CONFIG));
        assertEquals(B, body.goal);
    }

    @Test
    @DisplayName("Getting stuck is no reason to rest")
    void noRestWhenStuck() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        RouteProvider route = alternating(5000);
        PatrolState state = new PatrolState();
        state.enter(at(0L, body, route, Contexts.CONFIG));
        state.tick(at(0L, body, route, Contexts.CONFIG));

        state.tick(at(3000L, body, route, Contexts.CONFIG));

        assertEquals(B, body.goal);
    }

    @Test
    @DisplayName("A random stop holds it at a point without a pause")
    void randomStop() {
        CreekConfig config = Contexts.randomStops(1.0D, 1000, 1000);
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        RouteProvider route = alternating(0);
        PatrolState state = new PatrolState();
        state.enter(at(0L, body, route, config));
        state.tick(at(0L, body, route, config));

        body.position = A;
        state.tick(at(100L, body, route, config));
        state.tick(at(1099L, body, route, config));
        assertNull(body.goal);

        state.tick(at(1100L, body, route, config));
        assertEquals(B, body.goal);
    }

    @Test
    @DisplayName("Pause and random stop do not add up, the longer one wins")
    void longerHaltWins() {
        CreekConfig config = Contexts.randomStops(1.0D, 1000, 1000);
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        RouteProvider route = alternating(3000);
        PatrolState state = new PatrolState();
        state.enter(at(0L, body, route, config));
        state.tick(at(0L, body, route, config));

        body.position = A;
        state.tick(at(100L, body, route, config));
        state.tick(at(3099L, body, route, config));
        assertNull(body.goal);

        state.tick(at(3100L, body, route, config));
        assertEquals(B, body.goal);
    }

    @Test
    @DisplayName("Without a chance and without a pause it walks on right away")
    void noHaltWithoutChanceOrPause() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        RouteProvider route = alternating(0);
        PatrolState state = new PatrolState();
        state.enter(at(0L, body, route, Contexts.CONFIG));
        state.tick(at(0L, body, route, Contexts.CONFIG));

        body.position = A;
        state.tick(at(100L, body, route, Contexts.CONFIG));

        assertEquals(B, body.goal);
    }

    // ---- selecting ----

    @Test
    @DisplayName("Within the radius he selects the nearest survivor and stares at them")
    void selectsTheNearestWithinTheRadius() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        List<UUID> selected = new ArrayList<>();
        SurvivorView first = at(FIRST, 3);
        SurvivorView second = at(SECOND, 2);
        state.enter(Contexts.selecting(0L, body, Contexts.route(A), selected, first, second));

        state.tick(Contexts.selecting(0L, body, Contexts.route(A), selected, first, second));

        assertEquals(Optional.of(SECOND), state.staring());
        assertEquals(second.eyes(), body.lookedAt);
        assertNull(body.goal);
        assertTrue(selected.isEmpty(), "the consequence waits for the end of the stare");
    }

    @Test
    @DisplayName("Nobody within the radius, nobody is selected")
    void selectsNobodyOutsideTheRadius() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        List<UUID> selected = new ArrayList<>();
        state.enter(Contexts.selecting(0L, body, Contexts.route(A), selected, at(FIRST, 5)));

        state.tick(Contexts.selecting(0L, body, Contexts.route(A), selected, at(FIRST, 5)));

        assertEquals(Optional.empty(), state.staring());
        assertEquals(A, body.goal);
    }

    @Test
    @DisplayName("After staring for a second and a half he applies the consequence and walks on")
    void staresThenAppliesAndWalksOn() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        List<UUID> selected = new ArrayList<>();
        state.enter(Contexts.selecting(0L, body, Contexts.route(A), selected, at(SECOND, 2)));
        state.tick(Contexts.selecting(0L, body, Contexts.route(A), selected, at(SECOND, 2)));

        state.tick(Contexts.selecting(1499L, body, Contexts.route(A), selected, at(SECOND, 2)));
        assertTrue(selected.isEmpty());
        assertNull(body.goal);

        state.tick(Contexts.selecting(1500L, body, Contexts.route(A), selected, at(SECOND, 2)));
        assertEquals(List.of(SECOND), selected);
        assertEquals(A, body.goal);
        assertEquals(Optional.empty(), state.staring());
        assertEquals(11_500L, state.selectAllowedAt());
    }

    @Test
    @DisplayName("During the cooldown he selects nobody")
    void selectsNobodyDuringTheCooldown() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        List<UUID> selected = new ArrayList<>();
        state.enter(Contexts.selecting(0L, body, Contexts.route(A), selected, at(SECOND, 2)));
        state.tick(Contexts.selecting(0L, body, Contexts.route(A), selected, at(SECOND, 2)));
        state.tick(Contexts.selecting(1500L, body, Contexts.route(A), selected, at(SECOND, 2)));

        state.tick(Contexts.selecting(11_499L, body, Contexts.route(A), selected, at(SECOND, 2)));
        assertEquals(Optional.empty(), state.staring());
        assertEquals(A, body.goal);

        state.tick(Contexts.selecting(11_500L, body, Contexts.route(A), selected, at(SECOND, 2)));
        assertEquals(Optional.of(SECOND), state.staring());
    }

    @Test
    @DisplayName("If the selected survivor leaves during the stare, nothing happens and no cooldown starts")
    void dropsTheSelectionWhenTheSurvivorLeaves() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        List<UUID> selected = new ArrayList<>();
        state.enter(Contexts.selecting(0L, body, Contexts.route(A), selected, at(SECOND, 2), far(FIRST, 0.0D, false)));
        state.tick(Contexts.selecting(0L, body, Contexts.route(A), selected, at(SECOND, 2), far(FIRST, 0.0D, false)));

        state.tick(Contexts.selecting(500L, body, Contexts.route(A), selected, far(FIRST, 0.0D, false)));
        assertTrue(selected.isEmpty());
        assertEquals(Optional.empty(), state.staring());

        state.tick(Contexts.selecting(600L, body, Contexts.route(A), selected, at(SECOND, 2), far(FIRST, 0.0D, false)));
        assertEquals(Optional.of(SECOND), state.staring());
    }

    @Test
    @DisplayName("Behind a wall, nobody is selected")
    void selectsNobodyBehindAWall() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        List<UUID> selected = new ArrayList<>();
        state.enter(Contexts.selecting(0L, body, Contexts.route(A), selected, hidden(FIRST, 2)));

        state.tick(Contexts.selecting(0L, body, Contexts.route(A), selected, hidden(FIRST, 2)));

        assertEquals(Optional.empty(), state.staring());
        assertEquals(A, body.goal);
    }

    @Test
    @DisplayName("He selects the nearest survivor he can see, not one closer behind a wall")
    void selectsTheNearestInSight() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        List<UUID> selected = new ArrayList<>();
        state.enter(Contexts.selecting(0L, body, Contexts.route(A), selected, hidden(FIRST, 2), at(SECOND, 3)));

        state.tick(Contexts.selecting(0L, body, Contexts.route(A), selected, hidden(FIRST, 2), at(SECOND, 3)));

        assertEquals(Optional.of(SECOND), state.staring());
    }

    @Test
    @DisplayName("If the selected survivor ducks behind a wall during the stare, nothing happens and no cooldown starts")
    void dropsTheSelectionWhenSightIsLost() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        List<UUID> selected = new ArrayList<>();
        state.enter(Contexts.selecting(0L, body, Contexts.route(A), selected, at(SECOND, 2)));
        state.tick(Contexts.selecting(0L, body, Contexts.route(A), selected, at(SECOND, 2)));

        state.tick(Contexts.selecting(500L, body, Contexts.route(A), selected, hidden(SECOND, 2)));
        assertEquals(Optional.empty(), state.staring());

        state.tick(Contexts.selecting(1500L, body, Contexts.route(A), selected, hidden(SECOND, 2)));
        assertTrue(selected.isEmpty());

        state.tick(Contexts.selecting(1100L, body, Contexts.route(A), selected, at(SECOND, 2)));
        assertEquals(Optional.of(SECOND), state.staring());
    }

    // ---- the stare ----

    /** Writes down every selection, heartbeat and broken stare. */
    private static final class StareLog {
        private final List<UUID> selected = new ArrayList<>();
        private final List<Integer> beats = new ArrayList<>();
        private final List<UUID> broken = new ArrayList<>();

        private CreekContext at(long now, RecordingBody body, SurvivorView... survivors) {
            CreekActions actions = Contexts.actions(_ -> {}, this.selected::add, _ -> {},
                    (_, beat) -> this.beats.add(beat), this.broken::add);
            return Contexts.context(now, body, Contexts.route(A), actions, new Random(7), survivors);
        }
    }

    @Test
    @DisplayName("While he stares his eyes light up, and they go out once he is done")
    void eyesLightUpDuringTheStare() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        StareLog log = new StareLog();
        state.enter(log.at(0L, body, at(SECOND, 2)));

        state.tick(log.at(0L, body, at(SECOND, 2)));
        assertTrue(body.aggressive);

        state.tick(log.at(1500L, body, at(SECOND, 2)));
        assertFalse(body.aggressive);
        assertEquals(List.of(SECOND), log.selected);
    }

    @Test
    @DisplayName("His heart beats three times during the stare")
    void heartBeatsDuringTheStare() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        StareLog log = new StareLog();
        state.enter(log.at(0L, body, at(SECOND, 2)));

        for (long now = 0L; now < 1500L; now += 100L) {
            state.tick(log.at(now, body, at(SECOND, 2)));
        }

        assertEquals(List.of(0, 1, 2), log.beats);
    }

    @Test
    @DisplayName("Ducking behind a wall breaks the stare and puts his eyes out")
    void duckingBreaksTheStare() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        StareLog log = new StareLog();
        state.enter(log.at(0L, body, at(SECOND, 2)));
        state.tick(log.at(0L, body, at(SECOND, 2)));

        state.tick(log.at(500L, body, hidden(SECOND, 2)));

        assertEquals(List.of(SECOND), log.broken);
        assertFalse(body.aggressive);
        assertTrue(log.selected.isEmpty());
    }

    @Test
    @DisplayName("Leaving the survivors during the stare puts his eyes out without a broken stare")
    void leavingPutsTheEyesOut() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        StareLog log = new StareLog();
        state.enter(log.at(0L, body, at(SECOND, 2), far(FIRST, 0.0D, false)));
        state.tick(log.at(0L, body, at(SECOND, 2), far(FIRST, 0.0D, false)));

        state.tick(log.at(500L, body, far(FIRST, 0.0D, false)));

        assertTrue(log.broken.isEmpty());
        assertFalse(body.aggressive);
    }

    @Test
    @DisplayName("After looking back he walks on to the point he was heading for")
    void keepsHisPointAfterAPause() {
        PathRoute route = new PathRoute(CreekPaths.of(List.of(CreekRoute.ofPositions("R",
                List.of(new Vec(0, 40, 0), new Vec(20, 40, 0), new Vec(40, 40, 0)))), 3.0D));
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        SurvivorView calm = far(FIRST, 0.0D, false);
        state.enter(Contexts.context(0L, body, route, new ArrayList<>(), calm));
        state.tick(Contexts.context(0L, body, route, new ArrayList<>(), calm));
        state.tick(Contexts.context(100L, body, route, new ArrayList<>(), calm));
        assertEquals(new Pos(20, 40, 0), body.goal);

        body.position = new Pos(10, 40, 0);
        SurvivorView watcher = far(FIRST, 0.0D, true);
        state.tick(Contexts.context(200L, body, route, new ArrayList<>(), watcher));
        assertNull(body.goal, "he stops to look back");

        state.tick(Contexts.context(1700L, body, route, new ArrayList<>(), watcher));
        assertEquals(new Pos(20, 40, 0), body.goal, "he goes on to the point he was heading for");
    }

    // ---- vanishing at a dead end ----

    /** A route that always heads for A with the given pause, as a dead end or not. */
    private static RouteProvider towardsA(int pauseMillis, boolean deadEnd) {
        return (_, _, _) -> Optional.of(new RouteStep(A, pauseMillis, deadEnd));
    }

    private static CreekContext deadEndContext(long now, RecordingBody body, RouteProvider route, List<Pos> vanished,
                                               double roll) {
        return Contexts.context(now, body, route, Contexts.actions(_ -> {}, _ -> {}, vanished::add), Contexts.rolling(roll), far(FIRST, 0.0D, false));
    }

    @Test
    @DisplayName("At a dead end he may vanish, gone for as long as he would have rested there")
    void vanishesAtADeadEnd() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        RouteProvider route = towardsA(3000, true);
        List<Pos> vanished = new ArrayList<>();
        PatrolState state = new PatrolState();
        state.enter(deadEndContext(0L, body, route, vanished, 0.0D));
        state.tick(deadEndContext(0L, body, route, vanished, 0.0D));
        assertEquals(A, body.goal);

        body.position = A;
        CreekState next = state.tick(deadEndContext(100L, body, route, vanished, 0.0D));

        VanishState vanish = assertInstanceOf(VanishState.class, next);
        assertEquals(3100L, vanish.until());
        assertEquals(List.of(A), vanished);
    }

    @Test
    @DisplayName("Missing the roll at a dead end, he rests and walks on as anywhere else")
    void restsWhenTheRollMisses() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        RouteProvider route = towardsA(3000, true);
        List<Pos> vanished = new ArrayList<>();
        PatrolState state = new PatrolState();
        state.enter(deadEndContext(0L, body, route, vanished, 0.99D));
        state.tick(deadEndContext(0L, body, route, vanished, 0.99D));

        body.position = A;
        assertSame(state, state.tick(deadEndContext(100L, body, route, vanished, 0.99D)));
        assertNull(body.goal, "he rests at the end");
        assertTrue(vanished.isEmpty());
    }

    @Test
    @DisplayName("The trickster vanishes at a dead end on a roll the normal creek rests on")
    void tricksterVanishesMoreAtDeadEnds() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        RouteProvider route = towardsA(3000, true);
        List<Pos> vanished = new ArrayList<>();
        PatrolState trickster = new PatrolState();
        trickster.enter(Contexts.mood(deadEndContext(0L, body, route, vanished, 0.7D), CreekMood.TRICKSTER));
        trickster.tick(Contexts.mood(deadEndContext(0L, body, route, vanished, 0.7D), CreekMood.TRICKSTER));
        body.position = A;

        assertInstanceOf(VanishState.class,
                trickster.tick(Contexts.mood(deadEndContext(100L, body, route, vanished, 0.7D), CreekMood.TRICKSTER)));

        body.position = new Pos(0, 40, 0);
        PatrolState normal = new PatrolState();
        normal.enter(deadEndContext(0L, body, route, vanished, 0.7D));
        normal.tick(deadEndContext(0L, body, route, vanished, 0.7D));
        body.position = A;
        assertSame(normal, normal.tick(deadEndContext(100L, body, route, vanished, 0.7D)));
    }

    @Test
    @DisplayName("A point that is no dead end never makes him vanish")
    void noVanishWithoutADeadEnd() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        RouteProvider route = towardsA(3000, false);
        List<Pos> vanished = new ArrayList<>();
        PatrolState state = new PatrolState();
        state.enter(deadEndContext(0L, body, route, vanished, 0.0D));
        state.tick(deadEndContext(0L, body, route, vanished, 0.0D));

        body.position = A;
        assertSame(state, state.tick(deadEndContext(100L, body, route, vanished, 0.0D)));
        assertTrue(vanished.isEmpty());
    }

    @Test
    @DisplayName("A spared survivor is not picked out, but still sees him")
    void sparedSurvivorIsNotPickedOut() {
        RecordingBody body = new RecordingBody(new Pos(0, 40, 0));
        PatrolState state = new PatrolState();
        List<UUID> selected = new ArrayList<>();
        SurvivorView spared = new SurvivorView(FIRST, new Pos(0, 40, 2), 0.0D, false, true, true);
        CreekContext ctx = Contexts.selecting(0L, body, Contexts.route(A), selected, spared);
        state.enter(ctx);

        state.tick(ctx);

        assertEquals(Optional.empty(), state.staring());
        assertEquals(Set.of(FIRST), ctx.survivorIds());
        assertEquals(Set.of(FIRST), body.viewers);
    }
}
