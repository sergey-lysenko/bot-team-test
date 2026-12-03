package bot.tree.workspace;

import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.TeamDataValidator;
import bot.shared.util.UiHelper;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static bot.shared.Locators.AGENT_PANEL;
import static bot.shared.Locators.AGENT_REPO_LABEL;
import static bot.shared.Locators.DRAWER_WORKSPACE_LINK;
import static bot.shared.Locators.JIRA_COLUMN_SUBTITLE;
import static bot.shared.Locators.JIRA_COLUMN_TITLE;
import static bot.shared.Locators.JIRA_NEW_ISSUE_BUTTON;
import static bot.shared.Locators.JIRA_SEARCH_FIELD;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Navigates across multiple workspaces from the drawer and verifies Jira prefix,
 * {@code + Issue} visibility for single vs. cross-project workspaces, dynamic AgentPanel counts,
 * and comma-space list formatting across Jira queue subtitles, search placeholders, and repo labels.
 */
@SuppressWarnings("unused")
public class SwitchWorkspace extends Leaf {

    private String originalWorkspaceId = "";
    private int verifiedCount = 0;
    private List<String> listFormattingViolations = List.of();

    @Override
    public final void action() throws SafeguardException {

        originalWorkspaceId = TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
        verifiedCount = 0;
        final List<String> violations = new ArrayList<>();

        final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
        final List<TeamApiClient.WorkspaceSummary> drawerWorkspaces = workspaces.stream()
                .filter(w -> !("activities".equalsIgnoreCase(w.id()) && w.agents().isEmpty()))
                .toList();
        UiHelper.ensureDrawerOpen(this);
        final int drawerLinks = findAll(DRAWER_WORKSPACE_LINK, Duration.ZERO).size();
        TeamDataValidator.validateNonNegativeCounts(drawerWorkspaces.size(), drawerLinks);

        final List<TeamApiClient.WorkspaceSummary> sample = selectRepresentativeSample(drawerWorkspaces);
        for (final TeamApiClient.WorkspaceSummary ws : sample) {
            UiHelper.navigateToWorkspace(this, ws.id());
            final int agentPanels = findAll(AGENT_PANEL, Duration.ZERO).size();
            assertEquals(ws.agents().size(), agentPanels,
                    "AgentPanel column count mismatch for workspace '" + ws.id() + "'");
            if (!ws.isNoJira()) {
                final String jiraTitle = find(JIRA_COLUMN_TITLE).getText().trim();
                assertEquals("Jira (" + ws.jiraProject() + ")", jiraTitle,
                        "Jira header mismatch after switching to workspace '" + ws.id() + "'");
                final boolean newIssueVisible = UiHelper.isDisplayedFast(JIRA_NEW_ISSUE_BUTTON);
                assertEquals(!ws.isCrossProjectJira(), newIssueVisible,
                        "+ Issue button visibility mismatch for workspace '" + ws.id() + "' (" + ws.jiraProject() + ")");
            }

            if (UiHelper.isPresentFast(JIRA_COLUMN_SUBTITLE)) {
                ListFormattingValidator.collectViolations(
                        "Workspace '" + ws.id() + "' Jira subtitle",
                        find(JIRA_COLUMN_SUBTITLE).getText().trim(), violations);
            }
            if (UiHelper.isPresentFast(JIRA_SEARCH_FIELD)) {
                final String placeholder = find(JIRA_SEARCH_FIELD).getAttribute("placeholder");
                ListFormattingValidator.collectViolations(
                        "Workspace '" + ws.id() + "' Jira search placeholder",
                        placeholder, violations);
            }
            for (final WebElement repoLbl : findAll(AGENT_REPO_LABEL, Duration.ZERO)) {
                ListFormattingValidator.collectViolations(
                        "Workspace '" + ws.id() + "' Agent repo label",
                        repoLbl.getText().trim(), violations);
            }
            verifiedCount++;
        }
        listFormattingViolations = List.copyOf(violations);
    }

    @Override
    public final void finals() {

        if (!originalWorkspaceId.isBlank()) {
            UiHelper.navigateToWorkspace(this, originalWorkspaceId);
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(JIRA_COLUMN_TITLE);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(verifiedCount > 0, "No workspaces were verified during SwitchWorkspace");
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("Workspace view labels", listFormattingViolations));
        return true;
    }

    private static List<TeamApiClient.WorkspaceSummary> selectRepresentativeSample(
            final List<TeamApiClient.WorkspaceSummary> all) {

        final List<TeamApiClient.WorkspaceSummary> chosen = new ArrayList<>();
        all.stream().filter(w -> "bot-team".equals(w.id())).findFirst().ifPresent(chosen::add);
        all.stream().filter(TeamApiClient.WorkspaceSummary::isCrossProjectJira)
                .filter(w -> !chosen.contains(w)).findFirst().ifPresent(chosen::add);
        all.stream().filter(w -> !w.isCrossProjectJira() && !chosen.contains(w))
                .findFirst().ifPresent(chosen::add);
        all.stream()
                .filter(w -> !chosen.contains(w) && w.agents().stream()
                        .anyMatch(a -> null != a.role() && a.role().trim().contains(" ")))
                .findFirst()
                .ifPresent(chosen::add);
        if (chosen.isEmpty() && !all.isEmpty()) {
            chosen.add(all.get(0));
        }
        return chosen;
    }
}
