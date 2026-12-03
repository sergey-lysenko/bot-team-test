package bot.shared.util;

import works.lysenko.tree.Core;

import java.util.List;

import static bot.shared.util.DataKeys.API_AGENT_COUNT;
import static bot.shared.util.DataKeys.API_JIRA_CONFIGURED;
import static bot.shared.util.DataKeys.API_WORKSPACE_COUNT;
import static bot.shared.util.DataKeys.workspaceAgentCountKey;
import static bot.shared.util.DataKeys.workspaceJiraKey;
import static bot.shared.util.DataKeys.workspaceLabelKey;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Cross-view "Trust &amp; Verify" consistency engine reconciling Bot Team REST API state
 * against Vaadin DOM views (Drawer, WorkspaceView, MeetingRoomView, TeamAdminView).
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record TeamDataValidator() {

    public static void recordApiBaseline(
            final Core scenario,
            final TeamApiClient.HealthSnapshot health,
            final List<TeamApiClient.WorkspaceSummary> workspaces) {

        assertEquals("ok", health.status(), "Health endpoint status must be 'ok'");
        assertEquals(workspaces.size(), health.workspaces(),
                "Discrepancy between /api/v1/health workspaces count and /api/v1/workspaces size");

        final int enabledAgents = workspaces.stream().mapToInt(w -> w.agents().size()).sum();
        assertEquals(enabledAgents, health.agents(),
                "Discrepancy between /api/v1/health agents count and sum of workspace agents");

        scenario.data.put(API_WORKSPACE_COUNT, health.workspaces());
        scenario.data.put(API_AGENT_COUNT, health.agents());
        scenario.data.put(API_JIRA_CONFIGURED, health.jiraConfigured());

        for (final TeamApiClient.WorkspaceSummary ws : workspaces) {
            scenario.data.put(workspaceLabelKey(ws.id()), ws.label());
            scenario.data.put(workspaceJiraKey(ws.id()), ws.jiraProject());
            scenario.data.put(workspaceAgentCountKey(ws.id()), ws.agents().size());
        }
    }

    public static void validateWorkspaceHeaderAndAgents(
            final Core scenario,
            final String workspaceId,
            final String renderedJiraTitle,
            final int renderedAgentPanelCount,
            final String viewName) {

        final String expectedJira = scenario.data.getString(workspaceJiraKey(workspaceId), "");
        if (!expectedJira.isBlank()) {
            assertEquals("Jira (" + expectedJira + ")", renderedJiraTitle.trim(),
                    "Jira column title mismatch for workspace '" + workspaceId + "' in " + viewName);
        }

        final String expectedAgentsStr = scenario.data.getString(workspaceAgentCountKey(workspaceId), "");
        if (!expectedAgentsStr.isBlank()) {
            final int expectedAgents = Integer.parseInt(expectedAgentsStr);
            assertEquals(expectedAgents, renderedAgentPanelCount,
                    "Rendered AgentPanel count mismatch for workspace '" + workspaceId + "' in " + viewName);
        }
    }

    public static int parseMessageCountPill(final String pillText) {

        if (null == pillText || pillText.isBlank()) {
            return -1;
        }
        final String digits = pillText.trim().split("\\s+")[0];
        try {
            return Integer.parseInt(digits);
        } catch (final NumberFormatException ex) {
            return -1;
        }
    }

    public static String extractWorkspaceIdFromUrl(final String url) {

        if (null == url || url.isBlank()) return "";
        final int idx = url.indexOf("/workspace/");
        if (idx < 0) return "";
        final String tail = url.substring(idx + "/workspace/".length());
        final int slash = tail.indexOf('/');
        final int query = tail.indexOf('?');
        int end = tail.length();
        if (slash >= 0) end = Math.min(end, slash);
        if (query >= 0) end = Math.min(end, query);
        return tail.substring(0, end).trim();
    }

    public static void validateNonNegativeCounts(final int expectedWorkspaces, final int observedWorkspaces) {

        assertTrue(expectedWorkspaces > 0, "Expected at least 1 workspace from /api/v1/workspaces");
        assertEquals(expectedWorkspaces, observedWorkspaces, "Workspace count mismatch between API and UI");
    }
}
