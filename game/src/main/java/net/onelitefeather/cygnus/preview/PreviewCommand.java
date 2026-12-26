package net.onelitefeather.cygnus.preview;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.arguments.Argument;
import net.minestom.server.command.builder.arguments.ArgumentType;
import net.minestom.server.entity.Player;
import net.onelitefeather.cygnus.common.Messages;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The {@code /preview} command, which shows the effects of the resource pack without a round.
 *
 * <p>It only exists on a server started for it, see {@link PreviewFeature}, so it asks for no
 * permission.</p>
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.24.0
 */
final class PreviewCommand extends Command {

    static final Component USAGE = Messages.withPrefix(Component.text(
            "/preview <glitch [1-4] [slender] | eyes | tunnel | blood | hearts | all | stop>", NamedTextColor.GRAY));
    static final Component ONLY_PLAYERS = Messages.withPrefix(
            Component.text("Only a player can watch a preview!", NamedTextColor.RED));
    static final Component ONLY_LOBBY = Messages.withPrefix(
            Component.text("Previews only work before the round!", NamedTextColor.RED));
    static final Component NOTHING_RUNNING = Messages.withPrefix(
            Component.text("There is no preview running!", NamedTextColor.RED));

    private final PreviewRunner runner;
    private final BooleanSupplier available;

    /**
     * Creates the command and its syntaxes.
     *
     * @param scenes    the scenes to show
     * @param runner    plays them
     * @param available whether a preview may start right now
     */
    PreviewCommand(PreviewScenes scenes, PreviewRunner runner, BooleanSupplier available) {
        super("preview");
        this.runner = runner;
        this.available = available;

        setDefaultExecutor((sender, _) -> sender.sendMessage(USAGE));

        Argument<String> glitch = ArgumentType.Literal("glitch");
        Argument<String> slender = ArgumentType.Literal("slender");
        Argument<Integer> level = ArgumentType.Integer("level").between(1, PreviewScenes.GLITCH_LEVELS);
        addSyntax((sender, _) -> this.play(sender, scenes.glitch(false)), glitch);
        addSyntax((sender, _) -> this.play(sender, scenes.glitch(true)), glitch, slender);
        addSyntax((sender, context) -> this.play(sender, scenes.glitch(context.get(level), false)), glitch, level);
        addSyntax((sender, context) -> this.play(sender, scenes.glitch(context.get(level), true)), glitch, level, slender);
        addSyntax((sender, _) -> this.play(sender, scenes.eyes()), ArgumentType.Literal("eyes"));
        addSyntax((sender, _) -> this.play(sender, scenes.tunnel()), ArgumentType.Literal("tunnel"));
        addSyntax((sender, _) -> this.play(sender, scenes.blood()), ArgumentType.Literal("blood"));
        addSyntax((sender, _) -> this.play(sender, scenes.hearts()), ArgumentType.Literal("hearts"));
        addSyntax((sender, _) -> this.play(sender, scenes.all()), ArgumentType.Literal("all"));
        addSyntax((sender, _) -> this.stop(sender), ArgumentType.Literal("stop"));
    }

    private void play(CommandSender sender, List<PreviewStep> steps) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ONLY_PLAYERS);
            return;
        }
        if (!this.available.getAsBoolean()) {
            player.sendMessage(ONLY_LOBBY);
            return;
        }
        this.runner.play(player, steps);
    }

    private void stop(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ONLY_PLAYERS);
            return;
        }
        if (!this.runner.stop(player)) {
            player.sendMessage(NOTHING_RUNNING);
        }
    }
}
