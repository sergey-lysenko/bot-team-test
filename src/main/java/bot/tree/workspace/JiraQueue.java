package bot.tree.workspace;

import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;

import static bot.shared.Locators.JIRA_COLUMN;
import static bot.shared.Locators.JIRA_COMMENT_BUTTON;
import static bot.shared.Locators.JIRA_HANDOFF_CHECKBOX;
import static bot.shared.Locators.JIRA_ISSUE_CARD;
import static bot.shared.Locators.JIRA_LOADING_MARKER;
import static bot.shared.Locators.JIRA_REFRESH_BUTTON;
import static bot.shared.Locators.JIRA_SEARCH_FIELD;
import static bot.shared.Locators.JIRA_SEARCH_GO_BUTTON;
import static bot.shared.Locators.JIRA_SEARCH_INPUT;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies the Workspace Jira queue controls and read-only issue detail expansion when cards exist.
 */
@SuppressWarnings("unused")
public class JiraQueue extends Leaf {

    private boolean controlsVisible = false;
    private boolean detailVerified = true;

    @Override
    public final void action() throws SafeguardException {

        controlsVisible = UiHelper.isPresentFast(JIRA_COLUMN)
                && UiHelper.isPresentFast(JIRA_SEARCH_FIELD)
                && UiHelper.isPresentFast(JIRA_SEARCH_INPUT)
                && UiHelper.isPresentFast(JIRA_SEARCH_GO_BUTTON)
                && UiHelper.isPresentFast(JIRA_REFRESH_BUTTON);

        UiHelper.clickVisible(this, JIRA_REFRESH_BUTTON);
        UiHelper.waitUntil(this, Duration.ofSeconds(20), "Jira queue refresh to finish loading",
                () -> !UiHelper.isPresentFast(JIRA_LOADING_MARKER));
        UiHelper.waitForIdle(this);

        if (!findAll(JIRA_ISSUE_CARD, Duration.ZERO).isEmpty()) {
            UiHelper.clickVisible(this, JIRA_ISSUE_CARD);
            UiHelper.waitUntil(this, Duration.ofSeconds(15), "Jira detail box to render",
                    () -> UiHelper.isPresentFast(JIRA_HANDOFF_CHECKBOX) && UiHelper.isPresentFast(JIRA_COMMENT_BUTTON));
            UiHelper.waitForIdle(this);
            detailVerified = UiHelper.isPresentFast(JIRA_HANDOFF_CHECKBOX)
                    && UiHelper.isPresentFast(JIRA_COMMENT_BUTTON);
        } else {
            detailVerified = true;
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(JIRA_COLUMN);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(controlsVisible, "Workspace Jira queue search/refresh controls missing");
        assertTrue(detailVerified, "Selected Jira issue detail box did not display handoff and comment controls");
        return true;
    }
}
