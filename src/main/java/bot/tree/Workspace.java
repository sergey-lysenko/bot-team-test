package bot.tree;

import bot.shared.View;
import bot.shared.util.TeamApiClient;
import bot.shared.util.TeamDataValidator;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Node;
import works.lysenko.util.apis.action.data.Puts;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;

import static bot.shared.Locators.AGENT_PANEL;
import static bot.shared.Locators.JIRA_COLUMN_TITLE;
import static bot.shared.util.DataKeys.ACTIVE_WORKSPACE_ID;
import static bot.shared.util.DataKeys.ACTIVE_WORKSPACE_JIRA;
import static bot.shared.util.DataKeys.CURRENT_VIEW;
import static bot.shared.util.DataKeys.workspaceJiraKey;

@SuppressWarnings("unused")
public class Workspace extends Node implements Puts {

    @Override
    public final void action() throws SafeguardException {

        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
        TeamDataValidator.recordApiBaseline(this, health, workspaces);

        UiHelper.navigate(this, View.WORKSPACE);
        put();
    }

    @Override
    public final boolean fits() {

        return true;
    }

    @Override
    public final void put() {

        data.put(CURRENT_VIEW, View.WORKSPACE.displayName());
        final String wsId = TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
        if (!wsId.isBlank()) {
            data.put(ACTIVE_WORKSPACE_ID, wsId);
            final String jira = data.getString(workspaceJiraKey(wsId), "");
            if (!jira.isBlank()) {
                data.put(ACTIVE_WORKSPACE_JIRA, jira);
            }
        }
    }

    @Override
    public final boolean verify() throws SafeguardException {

        UiHelper.verify(this, View.WORKSPACE);
        final String wsId = TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
        if (!wsId.isBlank()) {
            final String jiraTitle = find(JIRA_COLUMN_TITLE).getText().trim();
            final int agentCount = findAll(AGENT_PANEL, Duration.ZERO).size();
            TeamDataValidator.validateWorkspaceHeaderAndAgents(this, wsId, jiraTitle, agentCount, View.WORKSPACE.displayName());
        }
        return true;
    }
}
