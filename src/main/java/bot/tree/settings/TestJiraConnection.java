package bot.tree.settings;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;

import static bot.shared.Locators.SETTINGS_JIRA_RESULT;
import static bot.shared.Locators.SETTINGS_TEST_JIRA_BUTTON;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Triggers read-only {@code Test Jira Connection} probe when Jira credentials are configured.
 */
@SuppressWarnings("unused")
public class TestJiraConnection extends Leaf {

    private String probeResult = "";

    @Override
    public final void action() throws SafeguardException {

        probeResult = "";
        UiHelper.clickVisible(this, SETTINGS_TEST_JIRA_BUTTON);
        UiHelper.waitUntil(this, Duration.ofSeconds(15), "Jira connection test result",
                () -> UiHelper.isPresentFast(SETTINGS_JIRA_RESULT));
        UiHelper.waitForIdle(this);
        probeResult = find(SETTINGS_JIRA_RESULT).getText().trim();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(SETTINGS_TEST_JIRA_BUTTON)
                && TeamApiClient.fetchHealth().jiraConfigured();
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(probeResult.contains("Connected to Jira"),
                "Expected successful Jira connection probe, got: " + probeResult);
        return true;
    }
}
