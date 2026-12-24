package net.onelitefeather.cygnus.stats;

import jakarta.persistence.EntityExistsException;
import jakarta.persistence.OptimisticLockException;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.StaleStateException;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.JdbcSettings;
import org.hibernate.cfg.MappingSettings;
import org.hibernate.cfg.SchemaToolingSettings;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.jetbrains.annotations.Nullable;

import javax.sql.DataSource;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * Stores finished rounds through Hibernate, against a schema Flyway owns and Hibernate only validates.
 * <p>
 * Saving a round takes one transaction with these steps.
 * </p>
 * <ul>
 *     <li>one row per participant is inserted</li>
 *     <li>the year row of every participant is created or merged</li>
 *     <li>the last known name of every participant is stored</li>
 * </ul>
 * <p>
 * Several Cygnus servers share one database, so two rounds can change the same year row at once. The
 * loser gets an {@link OptimisticLockException}, or a unique-key violation if the row was just created.
 * Its transaction is rolled back and tried again, up to {@value #MAX_ATTEMPTS} attempts in total.
 * </p>
 * <p>
 * Rounds and reads run on the injected executor and report errors through their future. Only a round
 * that could not be saved is also logged and counted. {@link #deleteByPlayer(UUID)} blocks the calling thread instead.
 * </p>
 *
 * @author TheMeinerLP
 * @version 1.0.0
 * @since 2.18.0
 */
public final class HibernateStatsRepository implements StatsRepository {

    /** How often saving a round is tried before it counts as failed. */
    public static final int MAX_ATTEMPTS = 3;

    private static final Logger LOGGER = LoggerFactory.getLogger(HibernateStatsRepository.class);
    private static final long DRAIN_TIMEOUT_SECONDS = 15L;

    private final SessionFactory sessionFactory;
    private final Executor executor;
    private final StatsMetrics metrics;
    private final Runnable afterClose;
    private final Runnable afterYearRowsLoaded;

    /**
     * Creates the repository.
     *
     * @param sessionFactory the Hibernate session factory, closed with the repository
     * @param executor       saves the rounds and runs the reads; an {@link ExecutorService} is drained on {@link #close()}
     * @param metrics        counts the rounds that could not be saved
     * @param afterClose     runs after the session factory closed, to release the connection pool
     */
    public HibernateStatsRepository(SessionFactory sessionFactory, Executor executor, StatsMetrics metrics,
                                    Runnable afterClose) {
        this(sessionFactory, executor, metrics, afterClose, () -> {
        });
    }

    /**
     * Creates the repository with a hook the tests use to play the other server.
     *
     * @param sessionFactory      the Hibernate session factory, closed with the repository
     * @param executor            saves the rounds and runs the reads
     * @param metrics             counts the rounds that could not be saved
     * @param afterClose          runs after the session factory closed, to release the connection pool
     * @param afterYearRowsLoaded runs in every attempt after the year rows were read and before the commit
     */
    HibernateStatsRepository(SessionFactory sessionFactory, Executor executor, StatsMetrics metrics,
                             Runnable afterClose, Runnable afterYearRowsLoaded) {
        this.sessionFactory = sessionFactory;
        this.executor = executor;
        this.metrics = metrics;
        this.afterClose = afterClose;
        this.afterYearRowsLoaded = afterYearRowsLoaded;
    }

    /**
     * Builds the session factory on a data source. The schema is only validated and never changed,
     * so a missing migration already fails here at startup and not when the first round is saved.
     *
     * @param dataSource the pool, already migrated by Flyway
     * @return the session factory
     */
    public static SessionFactory buildSessionFactory(DataSource dataSource) {
        return buildSessionFactory(dataSource, null);
    }

    /**
     * Builds the session factory on a data source, validating the tables in the given schema.
     *
     * @param dataSource the pool, already migrated by Flyway
     * @param schema     the schema that holds the tables, {@code null} for the connection's default
     * @return the session factory
     */
    public static SessionFactory buildSessionFactory(DataSource dataSource, @Nullable String schema) {
        StandardServiceRegistryBuilder builder = new StandardServiceRegistryBuilder();
        if (schema != null) {
            builder.applySetting(MappingSettings.DEFAULT_SCHEMA, schema);
        }
        StandardServiceRegistry registry = builder
                .applySetting(JdbcSettings.JAKARTA_NON_JTA_DATASOURCE, dataSource)
                .applySetting(SchemaToolingSettings.HBM2DDL_AUTO, "validate")
                .build();
        try {
            return new MetadataSources(registry)
                    .addAnnotatedClass(PlayerRoundStats.class)
                    .addAnnotatedClass(PlayerYearStats.class)
                    .addAnnotatedClass(PlayerName.class)
                    .addAnnotatedClass(SlenderPassBalance.class)
                    .addAnnotatedClass(SlenderPassEntry.class)
                    .buildMetadata()
                    .buildSessionFactory();
        } catch (RuntimeException exception) {
            StandardServiceRegistryBuilder.destroy(registry);
            throw exception;
        }
    }

    /**
     * Queues the round on the executor and returns at once.
     *
     * @param round the finished round
     * @return completes after the commit with the merged year row of every participant. If the round could
     * not be saved after all attempts, or the executor refused it, the failure is logged and counted and
     * the future completes exceptionally
     */
    @Override
    public CompletableFuture<Map<UUID, YearStatsView>> saveRound(FinishedRound round) {
        return AsyncCalls.submit(this.executor, () -> write(round), exception -> fail(round, exception));
    }

    /**
     * Saves the round and tries again after a conflict with another transaction.
     *
     * @param round the finished round
     * @return the merged year row of every participant
     */
    private Map<UUID, YearStatsView> write(FinishedRound round) {
        for (int attempt = 1; ; attempt++) {
            try {
                return this.sessionFactory.fromTransaction(session -> mergeRound(session, round));
            } catch (RuntimeException exception) {
                if (attempt < MAX_ATTEMPTS && conflict(exception)) {
                    LOGGER.debug("Statistics of round {} collided with another write, attempt {}", round.roundId(), attempt);
                    continue;
                }
                throw exception;
            }
        }
    }

    /**
     * Inserts the round rows and merges the year rows and names, all in the transaction of the session.
     *
     * @param session the session with the open transaction
     * @param round   the finished round
     * @return the merged year row of every participant
     */
    private Map<UUID, YearStatsView> mergeRound(Session session, FinishedRound round) {
        round.players().forEach(stats -> session.persist(new PlayerRoundStats(round, stats)));
        List<PlayerYearStats> years = new ArrayList<>();
        for (RoundStats stats : round.players()) {
            PlayerYearStats.Key key = new PlayerYearStats.Key(stats.playerUuid(), round.year());
            PlayerYearStats year = session.find(PlayerYearStats.class, key);
            if (year == null) {
                year = new PlayerYearStats(key);
                session.persist(year);
            }
            year.merge(stats);
            years.add(year);
        }
        round.names().forEach((uuid, name) -> {
            PlayerName stored = session.find(PlayerName.class, uuid);
            if (stored == null) {
                session.persist(new PlayerName(uuid, name, round.finishedAt()));
            } else {
                stored.rename(name, round.finishedAt());
            }
        });
        this.afterYearRowsLoaded.run();
        Map<UUID, YearStatsView> merged = new HashMap<>();
        years.forEach(year -> {
            YearStatsView view = year.toView();
            merged.put(view.playerUuid(), view);
        });
        return merged;
    }

    /**
     * Reads one year of a player on the executor.
     *
     * @param playerUuid the player
     * @param year       the calendar year
     * @return the year, empty without rounds in it; exceptionally when the read failed
     */
    @Override
    public CompletableFuture<Optional<YearStatsView>> findYear(UUID playerUuid, int year) {
        return read(session -> Optional.ofNullable(session.find(PlayerYearStats.class,
                new PlayerYearStats.Key(playerUuid, year))).map(PlayerYearStats::toView));
    }

    /**
     * Finds the player who was last seen with the name on the executor, ignoring case.
     *
     * @param name the name to look for
     * @return the player, empty for an unknown name; exceptionally when the read failed
     */
    @Override
    public CompletableFuture<Optional<KnownPlayer>> findPlayerByName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return read(session -> session
                .createSelectionQuery("from PlayerName n where n.nameLower = :name order by n.updatedAt desc, n.playerUuid",
                        PlayerName.class)
                .setParameter("name", lower)
                .setMaxResults(1)
                .getResultList().stream().findFirst().map(PlayerName::toKnownPlayer));
    }

    /**
     * Lists the years of a player on the executor.
     *
     * @param playerUuid the player
     * @return the years, newest first; exceptionally when the read failed
     */
    @Override
    public CompletableFuture<List<Integer>> availableYears(UUID playerUuid) {
        return read(session -> session
                .createSelectionQuery("select y.id.year from PlayerYearStats y where y.id.playerUuid = :player order by y.id.year desc",
                        Integer.class)
                .setParameter("player", playerUuid)
                .getResultList());
    }

    /**
     * Runs a query in its own session on the executor.
     *
     * @param query the query to run
     * @param <T>   the type of the result
     * @return the result; exceptionally when the query failed
     */
    private <T> CompletableFuture<T> read(Function<Session, T> query) {
        return AsyncCalls.submit(this.executor, () -> this.sessionFactory.fromSession(query));
    }

    /**
     * Logs and counts a round that could not be written.
     *
     * @param round     the round that is lost
     * @param exception the reason
     */
    private void fail(FinishedRound round, RuntimeException exception) {
        LOGGER.error("Writing the statistics of round {} failed", round.roundId(), exception);
        this.metrics.writeFailed();
    }

    /**
     * Tells whether a transaction failed because of a conflict with another one. That is the case for an
     * optimistic lock failure or a constraint violation anywhere in the cause chain.
     *
     * @param exception the exception the transaction failed with
     * @return {@code true} if another attempt is worth it
     */
    static boolean conflict(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof OptimisticLockException || cause instanceof StaleStateException
                    || cause instanceof EntityExistsException || cause instanceof ConstraintViolationException) {
                return true;
            }
        }
        return false;
    }

    /**
     * Deletes the player's round rows, year rows, stored name and slender pass rows in one transaction.
     * Runs on the calling thread and blocks until done, so call it off the tick thread.
     *
     * @param playerUuid the player
     * @return how many rows were removed in total
     */
    @Override
    public int deleteByPlayer(UUID playerUuid) {
        return this.sessionFactory.fromTransaction(session -> {
            int rounds = session.createMutationQuery("delete from PlayerRoundStats r where r.id.playerUuid = :player")
                    .setParameter("player", playerUuid)
                    .executeUpdate();
            int years = session.createMutationQuery("delete from PlayerYearStats y where y.id.playerUuid = :player")
                    .setParameter("player", playerUuid)
                    .executeUpdate();
            int names = session.createMutationQuery("delete from PlayerName n where n.playerUuid = :player")
                    .setParameter("player", playerUuid)
                    .executeUpdate();
            int passes = session.createMutationQuery("delete from SlenderPassEntry e where e.playerUuid = :player")
                    .setParameter("player", playerUuid)
                    .executeUpdate();
            int balances = session.createMutationQuery("delete from SlenderPassBalance b where b.playerUuid = :player")
                    .setParameter("player", playerUuid)
                    .executeUpdate();
            return rounds + years + names + passes + balances;
        });
    }

    /**
     * Returns the slender pass repository on the same session factory and executor, so a deletion by player
     * covers the passes in the same transaction.
     *
     * @param clock the time of every ledger row
     * @return the Hibernate-backed pass repository
     */
    @Override
    public SlenderPassRepository slenderPasses(Clock clock) {
        return new HibernateSlenderPassRepository(this.sessionFactory, this.executor, clock);
    }

    /**
     * Waits up to {@value #DRAIN_TIMEOUT_SECONDS} seconds for queued work, then closes the session factory
     * and releases the pool. Rounds still waiting after that are lost.
     */
    @Override
    public void close() {
        if (this.executor instanceof ExecutorService service) {
            service.shutdown();
            try {
                if (!service.awaitTermination(DRAIN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    LOGGER.warn("Statistics writes still running after {} seconds, closing anyway", DRAIN_TIMEOUT_SECONDS);
                    service.shutdownNow();
                }
            } catch (InterruptedException _) {
                service.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        this.sessionFactory.close();
        this.afterClose.run();
    }
}
