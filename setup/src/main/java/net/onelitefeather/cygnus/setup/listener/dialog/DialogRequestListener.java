package net.onelitefeather.cygnus.setup.listener.dialog;

import net.minestom.server.entity.Player;
import net.onelitefeather.cygnus.setup.dialog.AtmosphereDialogs;
import net.onelitefeather.cygnus.setup.dialog.AuthorDialogs;
import net.onelitefeather.cygnus.setup.dialog.CreekRouteDialogs;
import net.onelitefeather.cygnus.setup.dialog.PagePoolDialogs;
import net.onelitefeather.cygnus.setup.dialog.MapDialogs;
import net.onelitefeather.cygnus.setup.event.dialog.DialogContext;
import net.onelitefeather.cygnus.setup.event.dialog.DialogContext.AtmosphereContext;
import net.onelitefeather.cygnus.setup.event.dialog.DialogContext.AuthorAmount;
import net.onelitefeather.cygnus.setup.event.dialog.DialogContext.CreekPauseContext;
import net.onelitefeather.cygnus.setup.event.dialog.DialogContext.NameContext;
import net.onelitefeather.cygnus.setup.event.dialog.DialogContext.SettingsValues;
import net.onelitefeather.cygnus.setup.event.dialog.DialogRequestEvent;
import net.onelitefeather.cygnus.setup.event.dialog.DialogTarget;
import net.onelitefeather.cygnus.setup.dialog.settings.SettingsDialog;
import net.onelitefeather.cygnus.setup.dialog.settings.SettingsForms;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

public class DialogRequestListener implements Consumer<DialogRequestEvent> {

    @Override
    public void accept(DialogRequestEvent event) {
        DialogTarget target = event.getTarget();
        Player player = event.getPlayer();
        DialogContext context = event.getContext();

        switch (context) {
            case CreekPauseContext pause when target == DialogTarget.CREEK_ROUTE_PAUSE ->
                    CreekRouteDialogs.openPauseDialog(player, pause);
            case NameContext(var name) when target == DialogTarget.UPDATE_NAME ->
                    MapDialogs.openNameUpdateDialog(player, name);
            case AtmosphereContext(var atmosphere) when target == DialogTarget.ATMOSPHERE_VALUES ->
                    AtmosphereDialogs.openValueDialog(player, atmosphere);
            case SettingsValues(var values) when target == DialogTarget.PAGE_SETTINGS ->
                    SettingsDialog.open(player, SettingsForms.PAGES, values);
            case SettingsValues(var values) when target == DialogTarget.CREEK_SETTINGS ->
                    SettingsDialog.open(player, SettingsForms.CREEK, values);
            case AuthorAmount(var amount) when target == DialogTarget.AUTHOR_INPUT ->
                    AuthorDialogs.openAuthorInput(player, amount);
            case null, default -> openWithoutContext(player, target, context);
        }
    }

    /**
     * Opens the dialogs which do not require a context. Targets which need one are ignored here,
     * because their context is missing or has the wrong type.
     *
     * @param player  the player who requested the dialog
     * @param target  the target of the dialog
     * @param context the context of the request, if there is one
     */
    private void openWithoutContext(Player player, DialogTarget target, @Nullable DialogContext context) {
        switch (target) {
            case CREATE_NAME -> MapDialogs.openNameCreateDialog(player);
            case CREEK_ROUTE_NAME -> CreekRouteDialogs.openNameDialog(player);
            case PAGE_POOL_NAME -> PagePoolDialogs.openNameDialog(player);
            case CREATE_AUTHORS -> AuthorDialogs.openAuthorRequestDialog(player);
            case ATMOSPHERE_PRESET -> AtmosphereDialogs.openPresetDialog(
                    player,
                    context instanceof AtmosphereContext
            );
            default -> {
                // Nothing to do here
            }
        }
    }
}
