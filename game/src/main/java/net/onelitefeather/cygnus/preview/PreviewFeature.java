package net.onelitefeather.cygnus.preview;

import net.minestom.server.MinecraftServer;
import net.minestom.server.command.CommandManager;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerDisconnectEvent;
import net.minestom.server.timer.Scheduler;
import net.onelitefeather.cygnus.GameFeature;
import net.onelitefeather.cygnus.camera.WakeUpTransition;
import net.onelitefeather.cygnus.common.event.GamePreLaunchEvent;
import net.onelitefeather.cygnus.posteffect.PostEffectService;

/**
 * Lets a developer look at the effects of the resource pack alone in the lobby.
 *
 * <p>Off unless the server is started with {@code -Dcygnus.preview=true}; without it the command
 * does not exist. The start of the round ends every preview, and none can be started after it.</p>
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.24.0
 */
public final class PreviewFeature implements GameFeature {

    static final String ENABLED_PROPERTY = "cygnus.preview";

    private final EventNode<Event> node = EventNode.all("effect-preview");
    private final PreviewScenes scenes;
    private final PreviewRunner runner;
    private volatile boolean roundStarted;

    /**
     * Creates the feature on the server's scheduler.
     *
     * @param postEffects the only sender of post effects
     * @param wakeUp      the transition the round uses as well
     */
    public PreviewFeature(PostEffectService postEffects, WakeUpTransition wakeUp) {
        this(postEffects, wakeUp, MinecraftServer.getSchedulerManager());
    }

    PreviewFeature(PostEffectService postEffects, WakeUpTransition wakeUp, Scheduler scheduler) {
        this.scenes = new PreviewScenes(postEffects, wakeUp);
        this.runner = new PreviewRunner(scheduler, this.scenes::reset);
        this.node.addListener(GamePreLaunchEvent.class, _ -> {
            this.roundStarted = true;
            this.runner.stopAll();
        });
        this.node.addListener(PlayerDisconnectEvent.class, event -> {
            this.runner.forget(event.getPlayer());
            this.scenes.forget(event.getPlayer());
        });
    }

    @Override
    public EventNode<Event> node() {
        return this.node;
    }

    @Override
    public boolean enabled() {
        return "true".equalsIgnoreCase(System.getProperty(ENABLED_PROPERTY, "false").trim());
    }

    @Override
    public void registerCommands(CommandManager manager) {
        // Commands of a disabled feature are registered as well, so this one has to look itself
        if (!this.enabled()) return;
        manager.register(new PreviewCommand(this.scenes, this.runner, () -> !this.roundStarted));
    }
}
