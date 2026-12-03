package bot.tree.teamAdmin;

import bot.shared.util.ListFormattingValidator;
import bot.shared.util.UiHelper;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static bot.shared.Locators.ADD_WORKSPACE_BUTTON;
import static bot.shared.Locators.DIALOG_BUTTON;
import static bot.shared.Locators.DIALOG_BY_HEADER;
import static bot.shared.Locators.DIALOG_LABELS_AND_HELPERS;
import static bot.shared.Locators.DIALOG_TEXT_FIELD_BY_LABEL;
import static bot.shared.Locators.WORKSPACES_GRID_FIRST_EDIT;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of {@code New Workspace} and {@code Edit Workspace} modals
 * (opens, verifies controls and comma-space list formatting on labels, cancels cleanly).
 */
@SuppressWarnings("unused")
public class WorkspaceDialog extends Leaf {

    private boolean newDialogVerified = false;
    private boolean editDialogVerified = false;
    private List<String> listFormattingViolations = List.of();

    @Override
    public final void action() throws SafeguardException {

        newDialogVerified = false;
        editDialogVerified = false;
        final List<String> violations = new ArrayList<>();

        UiHelper.dismissOverlays(this);
        UiHelper.clickVisible(this, ADD_WORKSPACE_BUTTON);
        final boolean newOpened = UiHelper.waitForPresence(this, descriptor(DIALOG_BY_HEADER, "New Workspace"));
        UiHelper.waitForIdle(this);
        final boolean newFields = UiHelper.isPresentFast(descriptor(DIALOG_TEXT_FIELD_BY_LABEL, "ID (slug)"))
                && UiHelper.isPresentFast(descriptor(DIALOG_TEXT_FIELD_BY_LABEL, "Label"))
                && UiHelper.isPresentFast(descriptor(DIALOG_TEXT_FIELD_BY_LABEL, "Jira Project"))
                && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Save"))
                && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Cancel"));
        for (final WebElement labelEl : findAll(DIALOG_LABELS_AND_HELPERS, Duration.ZERO)) {
            ListFormattingValidator.collectViolations("New Workspace dialog label", labelEl.getText().trim(), violations);
        }
        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Cancel"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "New Workspace dialog to close",
                () -> !UiHelper.hasOpenedDialog());
        UiHelper.waitForIdle(this);
        newDialogVerified = newOpened && newFields && !UiHelper.hasOpenedDialog();

        if (UiHelper.isPresentFast(WORKSPACES_GRID_FIRST_EDIT)) {
            UiHelper.clickVisible(this, WORKSPACES_GRID_FIRST_EDIT);
            final boolean editOpened = UiHelper.waitForPresence(this, descriptor(DIALOG_BY_HEADER, "Edit Workspace:"));
            UiHelper.waitForIdle(this);
            final boolean editFields = UiHelper.isPresentFast(descriptor(DIALOG_TEXT_FIELD_BY_LABEL, "ID (slug)"))
                    && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Cancel"));
            for (final WebElement labelEl : findAll(DIALOG_LABELS_AND_HELPERS, Duration.ZERO)) {
                ListFormattingValidator.collectViolations("Edit Workspace dialog label", labelEl.getText().trim(), violations);
            }
            UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Cancel"));
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Edit Workspace dialog to close",
                    () -> !UiHelper.hasOpenedDialog());
            UiHelper.waitForIdle(this);
            editDialogVerified = editOpened && editFields && !UiHelper.hasOpenedDialog();
        } else {
            editDialogVerified = true;
        }
        listFormattingViolations = List.copyOf(violations);
    }

    @Override
    public final void finals() {

        UiHelper.dismissOverlays(this);
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(ADD_WORKSPACE_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(newDialogVerified, "New Workspace dialog verification failed");
        assertTrue(editDialogVerified, "Edit Workspace dialog verification failed");
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("Team Admin Workspace dialog", listFormattingViolations));
        return true;
    }
}
