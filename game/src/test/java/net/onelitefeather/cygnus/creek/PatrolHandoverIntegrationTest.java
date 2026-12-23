package net.onelitefeather.cygnus.creek;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.testing.Env;
import net.onelitefeather.cygnus.CygnusPlayerTestBase;
import net.onelitefeather.cygnus.common.config.CreekConfig;
import net.onelitefeather.cygnus.common.creek.CreekRoute;
import net.onelitefeather.cygnus.common.map.settings.CreekSettings;
import net.onelitefeather.cygnus.creek.body.CreakingBody;
import net.onelitefeather.cygnus.creek.consequence.CreekMarks;
import net.onelitefeather.cygnus.creek.consequence.catching.CatchConsequence;
import net.onelitefeather.cygnus.creek.dread.CreekWitness;
import net.onelitefeather.cygnus.creek.state.CreekState;
import net.onelitefeather.cygnus.creek.state.PatrolState;
import net.onelitefeather.cygnus.telemetry.TickSections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plays the switch between the patrolling creek and a variant with a single survivor, who stands at
 * the origin of the scene and looks towards positive Z.
 */
class PatrolHandoverIntegrationTest extends CygnusPlayerTestBase {

    private static final CatchConsequence NO_CATCH = new CatchConsequence() {
        @Override
        public void apply(Player survivor) {
        }

        @Override
        public void cleanUp() {
        }
    };
    private static final CreekRoute ROUTE = CreekRoute.ofPositions("Test", List.of(new Vec(10, 40, 10), new Vec(20, 40, 10)));
    private static final Pos SURVIVOR = new Pos(0, 40, -60, 0, 0);
    private static final Pos IN_FRONT = new Pos(0, 40, -40);
    private static final Pos RIGHT_BEHIND = new Pos(0, 40, -63);
    private static final Pos FAR_BEHIND = new Pos(0, 40, -80);

    private CreekService service;
    private Player survivor;
    private long now;
    private double dread;

    @BeforeEach
    void setUp(Env env) {
        Instance instance = env.createFlatInstance();
        this.survivor = env.createConnection().connect(instance, SURVIVOR);
        this.service = new CreekService(CreekConfig.DEFAULT, CreekSettings.DEFAULT, () -> Set.of(this.survivor), () -> instance,
                () -> List.of(ROUTE), CreakingBody::spawn, (_, _) -> this.dread, CreekWitness.NONE, new CreekRespite(), NO_CATCH,
                CreekMarks.NONE, new MoodClock(900_000L, new Random(5)), _ -> false, () -> this.now, new Random(3), TickSections.NONE);
        this.service.start();
        this.step(CreekConfig.DEFAULT.vanish().maxSeconds() * 1000L + 1L);
        assertInstanceOf(PatrolState.class, this.patrol().state());
    }

    @AfterEach
    void tearDown() {
        this.service.stop();
    }

    @Test
    @DisplayName("A survivor who looks at the patrol only gets a variant once they look away")
    void variantWaitsForTheLookAway() {
        this.patrol().body().teleport(IN_FRONT);
        this.dread = 0.5D;

        this.steps(10);
        assertFalse(this.haunted());
        assertTrue(this.seesPatrol());

        this.lookAway();
        this.steps(2);
        assertTrue(this.haunted());
        assertFalse(this.seesPatrol());
    }

    @Test
    @DisplayName("Looking at the patrol does not keep a variant away forever")
    void variantStartsDespiteTheLook() {
        this.patrol().body().teleport(IN_FRONT);
        this.dread = 0.5D;
        this.steps(1);

        this.step(CreekState.MAX_WATCHED_MILLIS);

        assertTrue(this.haunted());
    }

    @Test
    @DisplayName("The patrol finishes its stare before a variant takes over")
    void variantWaitsForTheStare() {
        this.patrol().body().teleport(RIGHT_BEHIND);
        this.dread = 0.5D;

        this.step(100L);
        this.step(PatrolState.STARE_MILLIS - 100L);
        assertFalse(this.haunted());
        assertTrue(this.seesPatrol());

        this.steps(2);
        assertTrue(this.haunted());
    }

    @Test
    @DisplayName("After a variant the patrol only comes back once the survivor looks away")
    void patrolWaitsForTheLookAway() {
        this.playVariant(IN_FRONT);

        this.steps(10);
        assertFalse(this.seesPatrol());

        this.lookAway();
        this.steps(1);
        assertTrue(this.seesPatrol());
    }

    @Test
    @DisplayName("Looking to where the patrol is does not keep it hidden forever")
    void patrolComesBackDespiteTheLook() {
        this.playVariant(IN_FRONT);
        this.steps(1);

        this.step(CreekState.MAX_WATCHED_MILLIS);

        assertTrue(this.seesPatrol());
    }

    @Test
    @DisplayName("The patrol does not come back right next to the survivor, even behind them")
    void patrolKeepsItsDistance() {
        this.playVariant(RIGHT_BEHIND);

        this.steps(1);
        this.step(CreekState.MAX_WATCHED_MILLIS * 2L);
        assertFalse(this.seesPatrol());

        this.patrol().body().teleport(FAR_BEHIND);
        this.steps(1);
        assertTrue(this.seesPatrol());
    }

    /** Lets a variant start and end, with the patrol at the given spot by the end. */
    private void playVariant(Pos patrolAt) {
        this.dread = 0.5D;
        this.steps(2);
        assertTrue(this.haunted());
        assertFalse(this.seesPatrol());
        this.patrol().body().teleport(patrolAt);
        this.dread = 0.0D;
        // Longer than any stalk lasts.
        this.step(100_000L);
        assertFalse(this.haunted());
    }

    private void steps(int count) {
        for (int i = 0; i < count; i++) {
            this.step(CreekService.TICK_MILLIS);
        }
    }

    private void step(long millis) {
        this.now += millis;
        this.service.tick();
    }

    private void lookAway() {
        this.survivor.teleport(SURVIVOR.withYaw(180.0F)).join();
    }

    private boolean haunted() {
        return this.service.variants().running().containsKey(this.survivor.getUuid());
    }

    private boolean seesPatrol() {
        return this.patrol().body().isVisibleTo(this.survivor.getUuid());
    }

    private Creek patrol() {
        return this.service.creek();
    }
}
