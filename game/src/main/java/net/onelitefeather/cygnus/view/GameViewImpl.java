package net.onelitefeather.cygnus.view;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.minestom.server.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.function.Consumer;

public final class GameViewImpl implements GameView {

    /**
     * An empty bossbar shown before the view, so the view's title sits one bossbar row lower.
     * The client stacks bossbars in the order it receives them, and the resource pack draws white
     * bossbars fully transparent, so the spacer itself takes up room without being seen.
     */
    private final BossBar spacer;
    private final BossBar bossBar;

    public GameViewImpl() {
        this.spacer = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
        this.bossBar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
    }

    @Override
    public void updateView(Component component) {
        this.bossBar.name(component);
    }

    @Override
    public void addPlayer(Player player, @Nullable Consumer<Player> consumer) {
        this.show(player);
        if (consumer == null) return;
        consumer.accept(player);
    }

    @Override
    public void addPlayers(Collection<Player> set, @Nullable Consumer<Player> consumer) {
        set.forEach(player -> {
            this.show(player);
            if (consumer == null) return;
            consumer.accept(player);
        });
    }

    @Override
    public void removePlayer(Player player, @Nullable Consumer<Player> consumer) {
        this.hide(player);
        if (consumer == null) return;
        consumer.accept(player);
    }

    @Override
    public void removePlayers(Collection<Player> set, @Nullable Consumer<Player> consumer) {
        set.forEach(player -> {
            this.hide(player);
            if (consumer == null) return;
            consumer.accept(player);
        });
    }

    private void show(Player player) {
        player.showBossBar(this.spacer);
        player.showBossBar(this.bossBar);
    }

    private void hide(Player player) {
        player.hideBossBar(this.bossBar);
        player.hideBossBar(this.spacer);
    }
}
