package net.onelitefeather.cygnus.listener;

import net.onelitefeather.cygnus.telemetry.TickSections;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerDeathEvent;
import net.minestom.server.instance.Instance;
import net.minestom.testing.Env;
import net.onelitefeather.cygnus.CygnusPlayerTestBase;
import net.onelitefeather.cygnus.common.Messages;
import net.onelitefeather.cygnus.common.Tags;
import net.onelitefeather.cygnus.common.config.GameConfig;
import net.onelitefeather.cygnus.event.GameFinishEvent;
import net.onelitefeather.cygnus.jumpscare.JumpScareManager;
import net.onelitefeather.cygnus.phase.GamePhase;
import net.onelitefeather.cygnus.player.CygnusPlayer;
import net.onelitefeather.cygnus.player.event.SpectatorAddEvent;
import net.onelitefeather.cygnus.stamina.StaminaService;
import net.onelitefeather.cygnus.view.GameViewImpl;
import net.theevilreaper.aves.util.functional.VoidConsumer;
import net.theevilreaper.xerus.api.phase.Phase;
import net.theevilreaper.xerus.api.team.Team;
import net.theevilreaper.xerus.api.team.TeamService;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerDeathListenerTest extends CygnusPlayerTestBase {

    private Instance instance;
    /** Holds every listener of a test, so none of them hears the events of the next one. */
    private EventNode<Event> events;

    @BeforeEach
    void setUp(Env env) {
        this.instance = env.createFlatInstance();
        this.events = EventNode.all("player-death-listener-test");
        env.process().eventHandler().addChild(this.events);
    }

    @AfterEach
    void tearDown(Env env) {
        env.process().eventHandler().removeChild(this.events);
        env.destroyInstance(this.instance, true);
    }

    @Test
    void testDyingSurvivorFiresSpectatorAddEventForThemselves(@NotNull Env env) {
        Player player = env.createPlayer(instance);

        TeamService teamService = TeamService.of();
        Team slenderTeam = Team.of(GameConfig.SLENDER_KEY, 1);
        Team survivorTeam = Team.of(GameConfig.SURVIVOR_KEY, 5);
        teamService.add(slenderTeam);
        teamService.add(survivorTeam);

        survivorTeam.addPlayer(player);
        player.setTag(Tags.TEAM_KEY, GameConfig.SURVIVOR_KEY);

        PlayerDeathListener listener = new PlayerDeathListener(() -> null, teamService, new JumpScareManager(TickSections.NONE), new StaminaService(), () -> {});

        List<Player> spectators = new ArrayList<>();
        this.events.addListener(SpectatorAddEvent.class, event -> spectators.add(event.getPlayer()));

        listener.accept(new PlayerDeathEvent(player, null, null));

        assertEquals(List.of(player), spectators);
    }

    @Test
    void testDyingSurvivorIsMarkedAsDied(@NotNull Env env) {
        CygnusPlayer player = (CygnusPlayer) env.createPlayer(instance);

        TeamService teamService = TeamService.of();
        Team slenderTeam = Team.of(GameConfig.SLENDER_KEY, 1);
        Team survivorTeam = Team.of(GameConfig.SURVIVOR_KEY, 5);
        teamService.add(slenderTeam);
        teamService.add(survivorTeam);

        survivorTeam.addPlayer(player);
        player.setTag(Tags.TEAM_KEY, GameConfig.SURVIVOR_KEY);

        PlayerDeathListener listener = new PlayerDeathListener(() -> null, teamService, new JumpScareManager(TickSections.NONE), new StaminaService(), () -> {});

        listener.accept(new PlayerDeathEvent(player, null, null));

        assertTrue(player.hasDied());
    }

    @Test
    void testDyingSurvivorIncrementsSlenderKills(@NotNull Env env) {
        CygnusPlayer survivor = (CygnusPlayer) env.createPlayer(instance);
        CygnusPlayer slender = (CygnusPlayer) env.createPlayer(instance);

        TeamService teamService = TeamService.of();
        Team slenderTeam = Team.of(GameConfig.SLENDER_KEY, 1);
        Team survivorTeam = Team.of(GameConfig.SURVIVOR_KEY, 5);
        teamService.add(slenderTeam);
        teamService.add(survivorTeam);

        survivorTeam.addPlayer(survivor);
        survivor.setTag(Tags.TEAM_KEY, GameConfig.SURVIVOR_KEY);
        slenderTeam.addPlayer(slender);
        slender.setTag(Tags.TEAM_KEY, GameConfig.SLENDER_KEY);

        PlayerDeathListener listener = new PlayerDeathListener(() -> null, teamService, new JumpScareManager(TickSections.NONE), new StaminaService(), () -> {});

        listener.accept(new PlayerDeathEvent(survivor, null, null));

        assertEquals(1, slender.getKills());
    }

    @Test
    void testDyingPlayerRespawnsWhereTheyFell(@NotNull Env env) {
        Pos deathPos = new Pos(17.5, 64.0, -23.5, 90f, 10f);
        Player player = env.createPlayer(instance, deathPos);

        TeamService teamService = TeamService.of();
        Team slenderTeam = Team.of(GameConfig.SLENDER_KEY, 1);
        Team survivorTeam = Team.of(GameConfig.SURVIVOR_KEY, 5);
        teamService.add(slenderTeam);
        teamService.add(survivorTeam);
        survivorTeam.addPlayer(player);
        player.setTag(Tags.TEAM_KEY, GameConfig.SURVIVOR_KEY);

        // Stand in for the map spawn: whatever the round set as the respawn point before they
        // died. Without the listener overwriting it, the spectator would be sent back here and
        // lose the spot they died in.
        Pos mapSpawn = new Pos(0, 100, 0);
        player.setRespawnPoint(mapSpawn);

        PlayerDeathListener listener = new PlayerDeathListener(() -> null, teamService, new JumpScareManager(TickSections.NONE), new StaminaService(), () -> {});
        listener.accept(new PlayerDeathEvent(player, null, null));

        assertNotEquals(mapSpawn.blockY(), player.getRespawnPoint().blockY(),
                "the map spawn must not survive the death");
        assertEquals(deathPos.blockX(), player.getRespawnPoint().blockX());
        assertEquals(deathPos.blockY(), player.getRespawnPoint().blockY());
        assertEquals(deathPos.blockZ(), player.getRespawnPoint().blockZ());
    }

    @Test
    void testDyingSurvivorLosesTheirStaminaBar(@NotNull Env env) {
        CygnusPlayer player = (CygnusPlayer) env.createPlayer(instance);

        TeamService teamService = TeamService.of();
        Team slenderTeam = Team.of(GameConfig.SLENDER_KEY, 1);
        Team survivorTeam = Team.of(GameConfig.SURVIVOR_KEY, 5);
        teamService.add(slenderTeam);
        teamService.add(survivorTeam);

        survivorTeam.addPlayer(player);
        player.setTag(Tags.TEAM_KEY, GameConfig.SURVIVOR_KEY);

        StaminaService staminaService = new StaminaService();
        staminaService.createStaminaBars(Set.of(player));
        staminaService.start();

        PlayerDeathListener listener = new PlayerDeathListener(() -> null, teamService, new JumpScareManager(TickSections.NONE), staminaService, () -> {});
        listener.accept(new PlayerDeathEvent(player, null, null));

        assertNull(staminaService.getFoodBar(player), "a player who left the round must not keep a ticking stamina bar");
    }

    @Test
    @DisplayName("The last survivor dying while nobody is the slender leaves the end to the takeover")
    void lastDeathWithoutSlender(@NotNull Env env) {
        Player player = env.createPlayer(instance);

        TeamService teamService = TeamService.of();
        Team slenderTeam = Team.of(GameConfig.SLENDER_KEY, 1);
        Team survivorTeam = Team.of(GameConfig.SURVIVOR_KEY, 5);
        teamService.add(slenderTeam);
        teamService.add(survivorTeam);
        survivorTeam.addPlayer(player);
        player.setTag(Tags.TEAM_KEY, GameConfig.SURVIVOR_KEY);

        // During a takeover countdown the slender team is empty
        GamePhase gamePhase = new GamePhase(new GameViewImpl(), 600, new JumpScareManager(TickSections.NONE), (_, _) -> 0.0D);
        PlayerDeathListener listener = new PlayerDeathListener(() -> gamePhase, teamService, new JumpScareManager(TickSections.NONE), new StaminaService(), () -> {});

        assertDoesNotThrow(() -> listener.accept(new PlayerDeathEvent(player, null, null)));
        assertFalse(gamePhase.isFinished(), "without a slender there is no winner to name");
    }

    @Test
    @DisplayName("A dying survivor is struck by lightning")
    void dyingSurvivorIsStruck(@NotNull Env env) {
        Player player = env.createPlayer(instance);
        TeamService teamService = TeamService.of();
        Team survivorTeam = Team.of(GameConfig.SURVIVOR_KEY, 5);
        teamService.add(Team.of(GameConfig.SLENDER_KEY, 1));
        teamService.add(survivorTeam);
        survivorTeam.addPlayer(player);
        player.setTag(Tags.TEAM_KEY, GameConfig.SURVIVOR_KEY);
        PlayerDeathListener listener = new PlayerDeathListener(() -> null, teamService, new JumpScareManager(TickSections.NONE), new StaminaService(), () -> {});

        listener.accept(new PlayerDeathEvent(player, null, null));

        assertEquals(1, DeathStrikeTest.bolts(instance).size());
    }

    @Test
    @DisplayName("Anyone else dying is not struck by lightning")
    void othersAreNotStruck(@NotNull Env env) {
        Player player = env.createPlayer(instance);
        TeamService teamService = TeamService.of();
        teamService.add(Team.of(GameConfig.SLENDER_KEY, 1));
        teamService.add(Team.of(GameConfig.SURVIVOR_KEY, 5));
        player.setTag(Tags.TEAM_KEY, GameConfig.SPECTATOR_KEY);
        PlayerDeathListener listener = new PlayerDeathListener(() -> null, teamService, new JumpScareManager(TickSections.NONE), new StaminaService(), () -> {});

        listener.accept(new PlayerDeathEvent(player, null, null));

        assertTrue(DeathStrikeTest.bolts(instance).isEmpty());
    }

    @Test
    @DisplayName("The last survivor dying ends the round for the slender, without a death message")
    void lastDeathEndsTheRound(@NotNull Env env) {
        Player slender = env.createPlayer(instance);
        Player survivor = env.createPlayer(instance);
        GamePhase gamePhase = gamePhase();
        List<GameFinishEvent> finishes = trackFinishes();
        PlayerDeathEvent event = new PlayerDeathEvent(survivor, null, null);

        listener(gamePhase, teams(slender, survivor), () -> {}).accept(event);

        assertTrue(gamePhase.isFinished());
        assertEquals(List.of(new GameFinishEvent(GameFinishEvent.Reason.ALL_SURVIVOR_DEAD, slender)), finishes);
        assertNull(event.getChatMessage(), "the end of the round is announced instead of the death");
    }

    @Test
    @DisplayName("The round goes on while another survivor is alive, and the death is announced")
    void roundGoesOnWithASurvivorLeft(@NotNull Env env) {
        Player slender = env.createPlayer(instance);
        Player dying = env.createPlayer(instance);
        Player alive = env.createPlayer(instance);
        TeamService teamService = teams(slender, dying, alive);
        GamePhase gamePhase = gamePhase();
        List<GameFinishEvent> finishes = trackFinishes();
        PlayerDeathEvent event = new PlayerDeathEvent(dying, null, null);

        listener(gamePhase, teamService, () -> {}).accept(event);

        assertFalse(gamePhase.isFinished());
        assertTrue(finishes.isEmpty());
        assertEquals(Messages.getDeathComponent(dying), event.getChatMessage());
        assertEquals(Set.of(alive), Set.copyOf(teamService.getTeam(GameConfig.SURVIVOR_KEY).orElseThrow().getPlayers()));
    }

    @Test
    @DisplayName("Outside the game phase the last death ends nothing")
    void lastDeathOutsideTheGamePhase(@NotNull Env env) {
        Player slender = env.createPlayer(instance);
        Player survivor = env.createPlayer(instance);
        List<GameFinishEvent> finishes = trackFinishes();
        PlayerDeathEvent event = new PlayerDeathEvent(survivor, null, null);

        listener(null, teams(slender, survivor), () -> {}).accept(event);

        assertTrue(finishes.isEmpty());
        assertEquals(Messages.getDeathComponent(survivor), event.getChatMessage());
    }

    @Test
    @DisplayName("A dead survivor carries no team tag anymore and the spectator inventories are updated once")
    void deadSurvivorBecomesASpectator(@NotNull Env env) {
        Player slender = env.createPlayer(instance);
        Player survivor = env.createPlayer(instance);
        AtomicInteger updates = new AtomicInteger();

        listener(null, teams(slender, survivor), updates::incrementAndGet).accept(new PlayerDeathEvent(survivor, null, null));

        assertFalse(survivor.hasTag(Tags.TEAM_KEY));
        assertEquals(1, updates.get());
    }

    @Test
    @DisplayName("The last survivor dying without an instance still leaves the team and ends the round")
    void deathWithoutAnInstanceEndsTheRound(@NotNull Env env) {
        Player slender = env.createPlayer(instance);
        Player survivor = env.createPlayer(instance);
        TeamService teamService = teams(slender, survivor);
        GamePhase gamePhase = gamePhase();
        List<GameFinishEvent> finishes = trackFinishes();
        survivor.remove();
        assertNull(survivor.getInstance(), "the test needs a survivor without an instance");

        listener(gamePhase, teamService, () -> {}).accept(new PlayerDeathEvent(survivor, null, null));

        assertTrue(teamService.getTeam(GameConfig.SURVIVOR_KEY).orElseThrow().isEmpty());
        assertTrue(gamePhase.isFinished());
        assertEquals(List.of(new GameFinishEvent(GameFinishEvent.Reason.ALL_SURVIVOR_DEAD, slender)), finishes);
        assertTrue(DeathStrikeTest.bolts(instance).isEmpty(), "there is no place to strike");
    }

    private static TeamService teams(Player slender, Player... survivors) {
        TeamService teamService = TeamService.of();
        Team slenderTeam = Team.of(GameConfig.SLENDER_KEY, 1);
        Team survivorTeam = Team.of(GameConfig.SURVIVOR_KEY, 5);
        teamService.add(slenderTeam);
        teamService.add(survivorTeam);
        slenderTeam.addPlayer(slender);
        slender.setTag(Tags.TEAM_KEY, GameConfig.SLENDER_KEY);
        for (Player survivor : survivors) {
            survivorTeam.addPlayer(survivor);
            survivor.setTag(Tags.TEAM_KEY, GameConfig.SURVIVOR_KEY);
        }
        return teamService;
    }

    private static GamePhase gamePhase() {
        return new GamePhase(new GameViewImpl(), 600, new JumpScareManager(TickSections.NONE), (_, _) -> 0.0D);
    }

    private static PlayerDeathListener listener(@Nullable Phase phase, TeamService teamService, VoidConsumer inventoryUpdater) {
        return new PlayerDeathListener(() -> phase, teamService, new JumpScareManager(TickSections.NONE), new StaminaService(), inventoryUpdater);
    }

    private List<GameFinishEvent> trackFinishes() {
        List<GameFinishEvent> finishes = new ArrayList<>();
        this.events.addListener(GameFinishEvent.class, finishes::add);
        return finishes;
    }
}
