package bot.tree.workspace;

import bot.shared.util.TeamApiClient;
import bot.shared.util.TeamDataValidator;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;

import static bot.shared.Locators.DIALOG_BUTTON;
import static bot.shared.Locators.DIALOG_BY_HEADER;
import static bot.shared.Locators.DIALOG_TEXT_AREA;
import static bot.shared.Locators.DIALOG_TEXT_FIELD_BY_LABEL;
import static bot.shared.Locators.JIRA_NEW_ISSUE_BUTTON;
import static bot.shared.Locators.OPENED_DIALOG;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of the {@code + Issue} modal dialog (opens, verifies form fields, cancels cleanly).
 */
@SuppressWarnings("unused")
public class NewIssueDialog extends Leaf {

    private String originalWorkspaceId = "";
    private boolean switchedWorkspace = false;
    private boolean dialogOpened = false;
    private boolean fieldsPresent = false;
    private boolean dialogClosed = false;

    @Override
    public final void action() throws SafeguardException {

        originalWorkspaceId = TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
        switchedWorkspace = false;
        dialogOpened = false;
        fieldsPresent = false;
        dialogClosed = false;

        if (!UiHelper.isDisplayedFast(JIRA_NEW_ISSUE_BUTTON)) {
            final TeamApiClient.WorkspaceSummary singleProj = TeamApiClient.fetchWorkspaces().stream()
                    .filter(w -> !w.isCrossProjectJira())
                    .findFirst()
                    .orElse(null);
            if (null != singleProj) {
                UiHelper.navigateToWorkspace(this, singleProj.id());
                switchedWorkspace = true;
            }
        }

        UiHelper.dismissOverlays(this);
        UiHelper.clickVisible(this, JIRA_NEW_ISSUE_BUTTON);
        final String dialogLoc = descriptor(DIALOG_BY_HEADER, "Create Jira Issue in");
        dialogOpened = UiHelper.waitForPresence(this, dialogLoc);
        UiHelper.waitForIdle(this);

        fieldsPresent = UiHelper.isPresentFast(descriptor(DIALOG_TEXT_FIELD_BY_LABEL, "Summary"))
                && UiHelper.isPresentFast(DIALOG_TEXT_AREA)
                && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Create"))
                && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Cancel"));

        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Cancel"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Create Jira Issue dialog to close",
                () -> !UiHelper.hasOpenedDialog());
        UiHelper.waitForIdle(this);
        dialogClosed = !UiHelper.isPresentFast(OPENED_DIALOG);
    }

    @Override
    public final void finals() {

        UiHelper.dismissOverlays(this);
        if (switchedWorkspace && !originalWorkspaceId.isBlank()) {
            UiHelper.navigateToWorkspace(this, originalWorkspaceId);
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isDisplayedFast(JIRA_NEW_ISSUE_BUTTON)
                || TeamApiClient.fetchWorkspaces().stream().anyMatch(w -> !w.isCrossProjectJira());
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(dialogOpened, "Create Jira Issue dialog did not open");
        assertTrue(fieldsPresent, "Create Jira Issue dialog missing Summary/Description/Create/Cancel controls");
        assertTrue(dialogClosed, "Create Jira Issue dialog did not close on Cancel");
        return true;
    }
}
