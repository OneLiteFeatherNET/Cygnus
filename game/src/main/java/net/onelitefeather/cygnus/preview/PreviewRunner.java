package net.onelitefeather.cygnus.preview;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.minestom.server.entity.Player;
import net.minestom.server.timer.Scheduler;
import net.minestom.server.timer.TaskSchedule;
import net.onelitefeather.cygnus.utils.PlayerState;

import java.util.List;
import java.util.function.Consumer;

/**
 * Plays the steps of a preview for each player on their own.
 *
 * <p>The name of the step stands in a boss bar: the lobby keeps writing into the action bar, and a
 * title would cover the effect.</p>
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.24.0
 */
final class PreviewRunner {

    private final Scheduler scheduler;
    private final Consumer<Player> reset;
    private final PlayerState<Run> runs;

    /**
     * Creates a runner.
     *
     * @param scheduler runs the steps
     * @param reset     takes everything a step can show off a player again
     */
    PreviewRunner(Scheduler scheduler, Consumer<Player> reset) {
        this.scheduler = scheduler;
        this.reset = reset;
        this.runs = new PlayerState<>();
    }

    /**
     * Plays the steps from the start, in place of a preview the player may be watching.
     *
     * @param player the player to show them to
     * @param steps  the steps in the order they play
     */
    void play(Player player, List<PreviewStep> steps) {
        this.stop(player);
        // The resource pack draws white boss bars invisible
        BossBar bar = BossBar.bossBar(Component.empty(), 1F, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        Run run = new Run(player, List.copyOf(steps), bar);
        this.runs.put(player, run);
        player.showBossBar(bar);
        this.playStep(run, 0);
    }

    /**
     * Ends the preview of a player and cleans up their screen.
     *
     * @param player the player to stop for
     * @return whether a preview was running
     */
    boolean stop(Player player) {
        Run run = this.runs.remove(player);
        if (run == null) return false;
        player.hideBossBar(run.bar());
        this.reset.accept(player);
        return true;
    }

    /**
     * Ends every running preview.
     */
    void stopAll() {
        List.copyOf(this.runs.values()).forEach(run -> this.stop(run.player()));
    }

    /**
     * Drops the preview of a player who left, without touching them.
     *
     * @param player the player who left
     */
    void forget(Player player) {
        this.runs.remove(player);
    }

    private void playStep(Run run, int index) {
        // Identity, not equality: the same steps started twice are two runs
        if (this.runs.get(run.player()) != run) return;
        if (index >= run.steps().size()) {
            this.stop(run.player());
            return;
        }
        PreviewStep step = run.steps().get(index);
        run.bar().name(Component.text(step.name()));
        run.bar().progress((index + 1F) / run.steps().size());
        step.action().accept(run.player());
        this.scheduler.buildTask(() -> this.playStep(run, index + 1))
                .delay(TaskSchedule.tick(step.ticks()))
                .schedule();
    }

    private record Run(Player player, List<PreviewStep> steps, BossBar bar) {
    }
}
