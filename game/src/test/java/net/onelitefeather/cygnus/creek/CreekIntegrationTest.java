package net.onelitefeather.cygnus.creek;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.network.player.GameProfile;
import net.minestom.server.network.player.PlayerConnection;
import net.minestom.server.potion.PotionEffect;
import net.minestom.testing.Env;
import net.onelitefeather.cygnus.creek.consequence.CreekMarks;
import net.onelitefeather.cygnus.CygnusPlayerTestBase;
import net.onelitefeather.cygnus.common.config.CreekConfig;
import net.onelitefeather.cygnus.common.map.settings.CreekSettings;
import net.onelitefeather.cygnus.creek.body.CreakingBody;
import net.onelitefeather.cygnus.creek.body.CreekBody;
import net.onelitefeather.cygnus.creek.consequence.PatrolHelper;
import net.onelitefeather.cygnus.creek.consequence.StalkSounds;
import net.onelitefeather.cygnus.creek.dread.CreekWitness;
import net.onelitefeather.cygnus.creek.dread.HuntEnd;
import net.onelitefeather.cygnus.creek.state.Calm;
import net.onelitefeather.cygnus.creek.state.CreekTuning;
import net.onelitefeather.cygnus.creek.state.Contexts;
import net.onelitefeather.cygnus.creek.state.DoneState;
import net.onelitefeather.cygnus.creek.state.CreekContext;
import net.onelitefeather.cygnus.creek.state.CreekState;
import net.onelitefeather.cygnus.creek.state.HuntState;
import net.onelitefeather.cygnus.creek.state.HuntCooldowns;
import net.onelitefeather.cygnus.creek.state.StalkState;
import net.onelitefeather.cygnus.creek.state.SurvivorView;
import net.onelitefeather.cygnus.creek.state.VanishState;
import net.onelitefeather.cygnus.creek.state.PatrolState;
import net.onelitefeather.cygnus.creek.tab.HuntedTabWitness;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.onelitefeather.cygnus.player.CygnusPlayer;
import net.onelitefeather.cygnus.creek.world.CreekSight;
import net.onelitefeather.cygnus.creek.world.RouteProvider;
import net.onelitefeather.cygnus.creek.world.SpotFinder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import net.onelitefeather.cygnus.creek.state.CreekMood;
import net.onelitefeather.cygnus.creek.consequence.catching.CatchTrick;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreekIntegrationTest extends CygnusPlayerTestBase {

    private static final Decoys DECOYS = new Decoys(CreakingBody::spawn,
            new CreekSight(CreekSettings.DEFAULT.sightRange(), CreekConfig.DEFAULT.sight().viewAngle()),
            () -> CreekConfig.DEFAULT.stalk().revealMillis());

    private static Creek creek(CreekBody body, CreekConfig config, CreekState initial) {
        return creek(body, config, initial, CreekWitness.NONE);
    }

    private static Creek creek(CreekBody body, CreekConfig config, CreekState initial, CreekWitness witness) {
        return creek(body, config, initial, witness, CreekMarks.NONE);
    }

    private static Creek creek(CreekBody body, CreekConfig config, CreekState initial, CreekWitness witness,
                               CreekMarks marks) {
        return creek(body, config, initial, witness, marks, _ -> false, CreekMood.NORMAL);
    }

    private static Creek creek(CreekBody body, RouteProvider route, CreekConfig config, CreekState initial) {
        return creek(body, route, config, initial, CreekWitness.NONE, CreekMarks.NONE, _ -> false, CreekMood.NORMAL);
    }

    private static Creek creek(CreekBody body, CreekConfig config, CreekState initial, CreekWitness witness,
                               CreekMarks marks, CatchTrick stareTrick, CreekMood mood) {
        return creek(body, Contexts.route(), config, initial, witness, marks, stareTrick, mood);
    }

    private static Creek creek(CreekBody body, RouteProvider route, CreekConfig config, CreekState initial,
                               CreekWitness witness, CreekMarks marks, CatchTrick stareTrick, CreekMood mood) {
        CreekSight sight = new CreekSight(CreekSettings.DEFAULT.sightRange(), config.sight().viewAngle());
        // nextBoolean() is true for -1, so a selection always ends in the stun.
        PatrolHelper patrol = new PatrolHelper(() -> -1L);
        CreekRound round = new CreekRound(sight, new SpotFinder(CreekSettings.DEFAULT.sightRange(), Optional::of), _ -> {}, marks,
                stareTrick, DECOYS, witness, patrol, new StalkSounds(new Random(3)), config, CreekSettings.DEFAULT, new Random(3),
                HuntCooldowns.none(), () -> new CreekTuning(config, Calm.NONE, mood));
        return new Creek(body, route, round, initial);
    }

    /** Writes down what the creek reports. */
    private static final class RecordingWitness implements CreekWitness {
        private final List<UUID> sightings = new ArrayList<>();
        private final List<UUID> catches = new ArrayList<>();
        private final List<UUID> stalks = new ArrayList<>();
        private final List<UUID> selections = new ArrayList<>();
        private final List<UUID> hunts = new ArrayList<>();
        private final List<UUID> huntEnds = new ArrayList<>();
        private final List<HuntEnd> huntReasons = new ArrayList<>();

        @Override
        public void huntEnded(UUID survivor, HuntEnd how) {
            this.huntReasons.add(how);
            this.huntEnded(survivor);
        }

        @Override
        public void hunted(UUID survivor) {
            this.hunts.add(survivor);
        }

        @Override
        public void huntEnded(UUID survivor) {
            this.huntEnds.add(survivor);
        }

        @Override
        public void sighted(UUID survivor) {
            this.sightings.add(survivor);
        }

        @Override
        public void caught(UUID survivor) {
            this.catches.add(survivor);
        }

        @Override
        public void stalked(UUID survivor) {
            this.stalks.add(survivor);
        }

        @Override
        public void selected(UUID survivor) {
            this.selections.add(survivor);
        }
    }

    /** Counts how often its line of sight is checked. */
    private static final class RayCountingPlayer extends Player {
        private int rays;

        private RayCountingPlayer(PlayerConnection connection, GameProfile profile) {
            super(connection, profile);
        }

        @Override
        public boolean hasLineOfSight(Entity entity) {
            this.rays++;
            return super.hasLineOfSight(entity);
        }
    }

    /** A snapshot of the players, none of them scared. */
    private static SurvivorSnapshot survivors(Player... players) {
        return SurvivorSnapshot.take(List.of(players), (_, _) -> 0.0D, new CreekRespite(), 0L);
    }

    private Instance instance;

    @BeforeEach
    void setUp(Env env) {
        this.instance = env.createFlatInstance();
    }

    @AfterEach
    void tearDown(Env env) {
        env.destroyInstance(this.instance, true);
    }

    @Test
    @DisplayName("Wandering, he is seen by the survivors but never by the slender")
    void wanderingIsPublicButNotForTheSlender(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        Player slender = env.createConnection().connect(instance, new Pos(3, 40, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));

        creek(body, CreekConfig.DEFAULT, new PatrolState()).tick(survivors(survivor), 0L);

        assertTrue(body.entity().getViewers().contains(survivor));
        assertFalse(body.entity().getViewers().contains(slender));
    }

    @Test
    @DisplayName("A survivor looking at him counts as seeing him")
    void lookingCountsAsSeeing(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        Creek creek = creek(body, CreekConfig.DEFAULT, new PatrolState());
        creek.tick(survivors(survivor), 0L);

        assertTrue(creek.views(survivors(survivor)).getFirst().seesCreek());
    }

    @Test
    @DisplayName("Close by and looking away, a survivor still has him in sight")
    void closeByIsInSight(Env env) {
        // Looking towards negative Z, away from him.
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 3));
        Creek creek = creek(body, CreekConfig.DEFAULT, new PatrolState());
        creek.tick(survivors(survivor), 0L);

        SurvivorView view = creek.views(survivors(survivor)).getFirst();
        assertFalse(view.seesCreek());
        assertTrue(view.inSight());
    }

    @Test
    @DisplayName("Far away and looking away, the line of sight is not checked")
    void farAwaySkipsTheRay(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, Creek.SIGHT_CHECK_DISTANCE + 2));
        Creek creek = creek(body, CreekConfig.DEFAULT, new PatrolState());
        creek.tick(survivors(survivor), 0L);

        assertFalse(creek.views(survivors(survivor)).getFirst().inSight());
    }

    @Test
    @DisplayName("Close by, someone he is hidden from does not have him in sight")
    void hiddenCloseByIsNotInSight(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 3));
        Creek creek = creek(body, CreekConfig.DEFAULT, new PatrolState());
        creek.tick(survivors(survivor), 0L);

        body.showTo(Set.of());

        assertFalse(creek.views(survivors(survivor)).getFirst().inSight());
    }

    @Test
    @DisplayName("Close by behind a wall, the line of sight is checked only once")
    void wallCloseByIsCheckedOnce(Env env) {
        env.process().connection().setPlayerProvider(RayCountingPlayer::new);
        RayCountingPlayer survivor;
        try {
            survivor = (RayCountingPlayer) env.createConnection().connect(instance, new Pos(0.5, 40, 0.5, 0, 0));
        } finally {
            env.process().connection().setPlayerProvider(
                    (connection, gameProfile) -> new CygnusPlayer(connection, gameProfile, null));
        }
        for (int y = 40; y < 45; y++) {
            instance.setBlock(0, y, 3, Block.STONE);
        }
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0.5, 40, 6.5));
        Creek creek = creek(body, CreekConfig.DEFAULT, new PatrolState());
        creek.tick(survivors(survivor), 0L);
        survivor.rays = 0;

        SurvivorView view = creek.views(survivors(survivor)).getFirst();

        assertFalse(view.seesCreek());
        assertFalse(view.inSight());
        assertEquals(1, survivor.rays);
    }

    @Test
    @DisplayName("Someone he is hidden from does not see him, however they look")
    void hiddenFromNonTargets(Env env) {
        Player target = env.createConnection().connect(instance, new Pos(10, 40, 0, 0, 0));
        Player other = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        Creek creek = creek(body, CreekConfig.DEFAULT, new StalkState(target.getUuid(), Long.MAX_VALUE));
        creek.tick(survivors(target, other), 0L);

        SurvivorView otherView = creek.views(survivors(target, other)).stream()
                .filter(view -> view.id().equals(other.getUuid()))
                .findFirst().orElseThrow();
        assertFalse(otherView.seesCreek());
    }

    @Test
    @DisplayName("When the target leaves mid-hunt he is done")
    void targetLeavesMidHunt(Env env) {
        Player target = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        Player other = env.createConnection().connect(instance, new Pos(40, 40, 40));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 10));
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(target.getUuid(), Long.MAX_VALUE));
        creek.tick(survivors(target, other), 0L);

        creek.tick(survivors(other), 100L);

        assertInstanceOf(DoneState.class, creek.state());
        assertTrue(body.entity().getViewers().isEmpty());
    }

    @Test
    @DisplayName("Vanishing for good hides him from everyone for the rest of the round")
    void vanishForGood(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 30));
        Creek creek = creek(body, CreekConfig.DEFAULT, new PatrolState());
        creek.tick(survivors(survivor), 0L);

        creek.vanishForGood(survivors(survivor), 100L);
        CreekState vanished = creek.state();
        creek.vanishForGood(survivors(survivor), 200L);

        assertTrue(((VanishState) vanished).isForever());
        assertSame(vanished, creek.state(), "calling it again changes nothing");
        assertFalse(body.isVisibleTo(survivor.getUuid()));
    }

    @Test
    @DisplayName("A state selecting a survivor hands them to the patrol helper")
    void selectionReachesTheConsequence(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        CreekState selecting = new CreekState() {
            @Override
            public void enter(CreekContext ctx) {
            }

            @Override
            public CreekState tick(CreekContext ctx) {
                ctx.actions().selected(survivor.getUuid());
                return this;
            }
        };

        RecordingWitness witness = new RecordingWitness();
        creek(body, CreekConfig.DEFAULT, selecting, witness).tick(survivors(survivor), 0L);

        assertTrue(survivor.hasEffect(PotionEffect.SLOWNESS));
        assertEquals(List.of(survivor.getUuid()), witness.selections);
    }

    @Test
    @DisplayName("The trickster teleports whoever it stared at instead of stunning them, the normal creek stuns")
    void tricksterStareTeleports(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0));
        CreekState selecting = new CreekState() {
            @Override
            public void enter(CreekContext ctx) {
            }

            @Override
            public CreekState tick(CreekContext ctx) {
                ctx.actions().selected(survivor.getUuid());
                return this;
            }
        };
        List<Player> teleported = new ArrayList<>();
        CatchTrick stareTrick = player -> teleported.add(player);

        creek(CreakingBody.spawn(instance, new Pos(0, 40, 20)), CreekConfig.DEFAULT, selecting, CreekWitness.NONE,
                CreekMarks.NONE, stareTrick, CreekMood.TRICKSTER).tick(survivors(survivor), 0L);
        assertEquals(List.of(survivor), teleported);
        assertFalse(survivor.hasEffect(PotionEffect.SLOWNESS), "no stun on top of the teleport");

        creek(CreakingBody.spawn(instance, new Pos(0, 40, 20)), CreekConfig.DEFAULT, selecting, CreekWitness.NONE,
                CreekMarks.NONE, stareTrick, CreekMood.NORMAL).tick(survivors(survivor), 0L);
        assertEquals(List.of(survivor), teleported, "the normal creek does not teleport");
        assertTrue(survivor.hasEffect(PotionEffect.SLOWNESS));
    }

    @Test
    @DisplayName("The end of a stare and a stalked survivor's look reach the marks")
    void staresAndLooksReachTheMarks(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        CreekState acting = new CreekState() {
            @Override
            public void enter(CreekContext ctx) {
            }

            @Override
            public CreekState tick(CreekContext ctx) {
                ctx.actions().selected(survivor.getUuid());
                ctx.actions().spotted(survivor.getUuid());
                return this;
            }
        };
        List<String> marked = new ArrayList<>();
        CreekMarks marks = new CreekMarks() {
            @Override
            public void stared(Player player, long now) {
                marked.add("stared " + player.getUsername() + " at " + now);
            }

            @Override
            public void spotted(Player player, long now) {
                marked.add("spotted " + player.getUsername() + " at " + now);
            }
        };

        creek(body, CreekConfig.DEFAULT, acting, CreekWitness.NONE, marks).tick(survivors(survivor), 5_000L);

        assertEquals(List.of("stared " + survivor.getUsername() + " at 5000", "spotted " + survivor.getUsername() + " at 5000"), marked);
    }

    @Test
    @DisplayName("Vanishing blinds the survivors nearby, but not the ones the creek leaves alone")
    void vanishSparesTheIgnored(Env env) {
        Player haunted = env.createConnection().connect(instance, new Pos(0, 40, 0));
        Player other = env.createConnection().connect(instance, new Pos(3, 40, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 2));
        CreekState vanishing = new CreekState() {
            @Override
            public void enter(CreekContext ctx) {
            }

            @Override
            public CreekState tick(CreekContext ctx) {
                ctx.actions().vanished(ctx.body().position());
                return this;
            }
        };

        creek(body, CreekConfig.DEFAULT, vanishing).tick(survivors(haunted, other), Set.of(haunted.getUuid()), 0L);

        assertTrue(other.hasEffect(PotionEffect.BLINDNESS));
        assertFalse(haunted.hasEffect(PotionEffect.BLINDNESS));
    }

    @Test
    @DisplayName("A haunted survivor does not see the patrolling creek, everyone else does")
    void patrolIsHiddenFromTheHaunted(Env env) {
        Player haunted = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        Player other = env.createConnection().connect(instance, new Pos(5, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));

        creek(body, CreekConfig.DEFAULT, new PatrolState())
                .tick(survivors(haunted, other), Set.of(haunted.getUuid()), 0L);

        assertFalse(body.isVisibleTo(haunted.getUuid()));
        assertTrue(body.isVisibleTo(other.getUuid()));
    }

    @Test
    @DisplayName("Once the way to the only point is free again, the patrolling creek walks on")
    void patrolWalksOnOnceTheWayIsFree(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, -40, 180, 0));
        this.wallsAround(Block.STONE);
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0.5, 40, 0.5));
        Pos goal = new Pos(12.5, 40, 0.5);
        Creek creek = creek(body, Contexts.route(goal), CreekConfig.DEFAULT, new PatrolState());

        this.walk(env, creek, survivor, 0L, 2000L);
        this.wallsAround(Block.AIR);
        this.walk(env, creek, survivor, 2000L, 15_000L);

        assertTrue(body.position().distance(goal) < 2.0D, "he stands at " + body.position());
    }

    /** Runs the creek every second tick, like the round does. */
    private void walk(Env env, Creek creek, Player survivor, long from, long to) {
        for (long now = from; now < to; now += 100L) {
            creek.tick(survivors(survivor), now);
            env.tick();
            env.tick();
        }
    }

    private void wallsAround(Block block) {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (Math.abs(x) != 2 && Math.abs(z) != 2) continue;
                for (int y = 40; y < 45; y++) {
                    instance.setBlock(x, y, z, block);
                }
            }
        }
    }

    @Test
    @DisplayName("The patrolling creek never picks out a haunted survivor")
    void patrolLeavesTheHauntedAlone(Env env) {
        Player haunted = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        Player other = env.createConnection().connect(instance, new Pos(0, 40, 60, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 2));
        Creek creek = creek(body, CreekConfig.DEFAULT, new PatrolState());

        creek.tick(survivors(haunted, other), Set.of(haunted.getUuid()), 0L);
        creek.tick(survivors(haunted, other), Set.of(haunted.getUuid()), 1000L);

        assertFalse(haunted.hasEffect(PotionEffect.SLOWNESS));
    }

    @Test
    @DisplayName("Spotting him is reported once, not for every step he stays in view")
    void sightingIsReportedOnce(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 10));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(survivor.getUuid(), Long.MAX_VALUE), witness);

        // The first step only enters the hunt, which shows him to the target; he is seen from the next one on.
        creek.tick(survivors(survivor), 0L);
        creek.tick(survivors(survivor), 100L);
        creek.tick(survivors(survivor), 200L);

        assertEquals(List.of(survivor.getUuid()), witness.sightings);
    }

    @Test
    @DisplayName("Looking away and back again is a new sighting")
    void lookingBackIsANewSighting(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 10));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(survivor.getUuid(), Long.MAX_VALUE), witness);
        creek.tick(survivors(survivor), 0L);
        creek.tick(survivors(survivor), 100L);

        survivor.teleport(new Pos(0, 40, 0, 180, 0)).join();
        creek.tick(survivors(survivor), 200L);
        survivor.teleport(new Pos(0, 40, 0, 0, 0)).join();
        creek.tick(survivors(survivor), 300L);

        assertEquals(List.of(survivor.getUuid(), survivor.getUuid()), witness.sightings);
    }

    @Test
    @DisplayName("Survivors he leaves alone are not reported as seeing him")
    void ignoredSurvivorsAreNotReported(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new PatrolState(), witness);

        creek.tick(survivors(survivor), Set.of(survivor.getUuid()), 0L);
        creek.tick(survivors(survivor), Set.of(survivor.getUuid()), 100L);

        assertTrue(witness.sightings.isEmpty());
    }

    @Test
    @DisplayName("A hunt is reported once when it starts, not for every step")
    void huntIsReportedOnce(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(survivor.getUuid(), Long.MAX_VALUE), witness);

        creek.tick(survivors(survivor), 0L);
        creek.tick(survivors(survivor), 100L);

        assertEquals(List.of(survivor.getUuid()), witness.hunts);
        assertTrue(witness.huntEnds.isEmpty());
    }

    @Test
    @DisplayName("A stalk is not a hunt")
    void stalkIsNotAHunt(Env env) {
        Player target = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 25));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new StalkState(target.getUuid(), Long.MAX_VALUE), witness);

        creek.tick(survivors(target), 0L);

        assertTrue(witness.hunts.isEmpty());
    }

    @Test
    @DisplayName("A catch ends the hunt")
    void catchEndsTheHunt(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 1));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(survivor.getUuid(), Long.MAX_VALUE), witness);

        creek.tick(survivors(survivor), 0L);

        assertEquals(List.of(survivor.getUuid()), witness.hunts);
        assertEquals(List.of(survivor.getUuid()), witness.huntEnds);
        assertEquals(List.of(HuntEnd.CAUGHT), witness.huntReasons);
    }

    @Test
    @DisplayName("A hunt that runs out of time ends once nobody looks at him")
    void timeoutEndsTheHunt(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(survivor.getUuid(), 500L), witness);
        creek.tick(survivors(survivor), 0L);

        creek.tick(survivors(survivor), 600L);

        assertEquals(List.of(survivor.getUuid()), witness.huntEnds);
        assertEquals(List.of(HuntEnd.TIMEOUT), witness.huntReasons);
    }

    @Test
    @DisplayName("A survivor who disappears from the round ends the hunt")
    void goneSurvivorEndsTheHunt(Env env) {
        Player target = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        Player other = env.createConnection().connect(instance, new Pos(5, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 10));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(target.getUuid(), Long.MAX_VALUE), witness);
        creek.tick(survivors(target, other), 0L);

        creek.tick(survivors(other), 100L);

        assertEquals(List.of(target.getUuid()), witness.huntEnds);
        assertEquals(List.of(HuntEnd.GONE), witness.huntReasons);
    }

    @Test
    @DisplayName("Removing a creek in the middle of a hunt ends it")
    void removingEndsTheHunt(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(survivor.getUuid(), Long.MAX_VALUE), witness);
        creek.tick(survivors(survivor), 0L);

        creek.remove();
        creek.remove();

        assertEquals(List.of(survivor.getUuid()), witness.huntEnds);
        assertEquals(List.of(HuntEnd.REMOVED), witness.huntReasons);
    }

    @Test
    @DisplayName("Sending a hunting creek away for good ends the hunt")
    void vanishingEndsTheHunt(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 0, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(survivor.getUuid(), Long.MAX_VALUE), witness);
        creek.tick(survivors(survivor), 0L);

        creek.vanishForGood(survivors(survivor), 100L);

        assertEquals(List.of(survivor.getUuid()), witness.huntEnds);
        assertEquals(List.of(HuntEnd.SENT_AWAY), witness.huntReasons);
    }

    @Test
    @DisplayName("Through the creek, the tab name is marked during the hunt and back to normal after the catch")
    void tabNameFollowsTheHunt(Env env) {
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        Component before = Component.text(survivor.getUsername());
        survivor.setDisplayName(before);
        CreakingBody far = CreakingBody.spawn(instance, new Pos(0, 40, 20));
        HuntedTabWitness witness = new HuntedTabWitness(CreekWitness.NONE,
                id -> id.equals(survivor.getUuid()) ? survivor : null);
        Creek hunting = creek(far, CreekConfig.DEFAULT, new HuntState(survivor.getUuid(), Long.MAX_VALUE), witness);

        hunting.tick(survivors(survivor), 0L);
        assertTrue(PlainTextComponentSerializer.plainText().serialize(survivor.getDisplayName())
                .contains(HuntedTabWitness.MARKER));

        hunting.remove();
        assertEquals(before, survivor.getDisplayName());
    }

    @Test
    @DisplayName("A catch is reported")
    void catchIsReported(Env env) {
        // Facing away, so the creek is not frozen by being watched.
        Player survivor = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 1));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new HuntState(survivor.getUuid(), Long.MAX_VALUE), witness);

        creek.tick(survivors(survivor), 0L);

        assertEquals(List.of(survivor.getUuid()), witness.catches);
    }

    @Test
    @DisplayName("Every step of a stalk is reported for its target")
    void stalkIsReported(Env env) {
        Player target = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 25));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new StalkState(target.getUuid(), Long.MAX_VALUE), witness);

        creek.tick(survivors(target), 0L);
        creek.tick(survivors(target), 100L);

        assertEquals(List.of(target.getUuid(), target.getUuid()), witness.stalks);
    }

    @Test
    @DisplayName("A stalk that ends in this step is not reported")
    void endedStalkIsNotReported(Env env) {
        Player target = env.createConnection().connect(instance, new Pos(0, 40, 0, 180, 0));
        CreakingBody body = CreakingBody.spawn(instance, new Pos(0, 40, 25));
        RecordingWitness witness = new RecordingWitness();
        Creek creek = creek(body, CreekConfig.DEFAULT, new StalkState(target.getUuid(), 0L), witness);

        creek.tick(survivors(target), 0L);

        assertTrue(witness.stalks.isEmpty());
    }
}
