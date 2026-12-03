package bot.tree.workspace;

import bot.shared.util.TeamDataValidator;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;

import static bot.shared.Locators.JIRA_COLUMN;
import static bot.shared.Locators.JIRA_COLUMN_TITLE;
import static bot.shared.Locators.NOT_FOUND_BUTTON;
import static bot.shared.Locators.NOT_FOUND_CARD;
import static bot.shared.Locators.NOT_FOUND_TITLE;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of {@code UiErrorCardFactory} not-found rendering when navigating to an
 * unknown workspace slug ({@code /workspace/nonexistent-qa-check}), restoring the prior workspace in {@code finals()}.
 */
@SuppressWarnings("unused")
public class UnknownWorkspace extends Leaf {

    private static final String UNKNOWN_SLUG = "nonexistent-qa-check";

    private String originalWorkspaceId = "";
    private boolean cardVisible = false;
    private String titleText = "";
    private boolean jiraColumnHidden = false;
    private boolean recoveryActionsPresent = false;

    @Override
    public final void action() throws SafeguardException {

        originalWorkspaceId = TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
        cardVisible = false;
        titleText = "";
        jiraColumnHidden = false;
        recoveryActionsPresent = false;

        open(UiHelper.baseUrl() + "/workspace/" + UNKNOWN_SLUG);
        UiHelper.waitUntil(this, Duration.ofSeconds(15), "Workspace Not Found card to render",
                () -> UiHelper.isDisplayedFast(NOT_FOUND_CARD) && UiHelper.isDisplayedFast(NOT_FOUND_TITLE));
        UiHelper.waitForIdle(this);

        cardVisible = UiHelper.isDisplayedFast(NOT_FOUND_CARD);
        titleText = find(NOT_FOUND_TITLE).getText().trim();
        jiraColumnHidden = !UiHelper.isDisplayedFast(JIRA_COLUMN);
        recoveryActionsPresent = UiHelper.isPresentFast(descriptor(NOT_FOUND_BUTTON, "Open Meeting Room"))
                && UiHelper.isPresentFast(descriptor(NOT_FOUND_BUTTON, "Team & Workspaces"));
    }

    @Override
    public final void finals() {

        if (!originalWorkspaceId.isBlank()) {
            UiHelper.navigateToWorkspace(this, originalWorkspaceId);
        } else {
            open(UiHelper.baseUrl());
            UiHelper.waitUntil(this, Duration.ofSeconds(15), "Default workspace to reload",
                    () -> UiHelper.isDisplayedFast(JIRA_COLUMN_TITLE));
            UiHelper.waitForIdle(this);
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(JIRA_COLUMN_TITLE);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(cardVisible, "Expected UiErrorCardFactory not-found card for unknown workspace slug");
        assertEquals("Workspace Not Found", titleText, "Unexpected not-found card heading");
        assertTrue(jiraColumnHidden, "Jira column should be hidden when workspace is not found");
        assertTrue(recoveryActionsPresent, "Not-found card missing recovery action buttons");
        return true;
    }
}
