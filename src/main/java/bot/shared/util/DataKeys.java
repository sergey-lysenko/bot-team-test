package bot.shared.util;

/**
 * Shared {@code Root.data} keys used for cross-view state sharing and "Trust &amp; Verify" checks.
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record DataKeys() {

    public static final String ACTIVE_WORKSPACE_ID = "workspace.active.id";
    public static final String ACTIVE_WORKSPACE_JIRA = "workspace.active.jira";
    public static final String API_AGENT_COUNT = "api.agent.count";
    public static final String API_JIRA_CONFIGURED = "api.jira.configured";
    public static final String API_WORKSPACE_COUNT = "api.workspace.count";
    public static final String CURRENT_VIEW = "current.view";
    public static final String VIEWPORT_HEIGHT = "viewport.height";
    public static final String VIEWPORT_MODE = "viewport.mode";
    public static final String VIEWPORT_NARROW = "viewport.narrow";
    public static final String VIEWPORT_WIDTH = "viewport.width";

    public static String workspaceAgentCountKey(final String workspaceId) {

        return "workspace.agents." + workspaceId;
    }

    public static String workspaceJiraKey(final String workspaceId) {

        return "workspace.jira." + workspaceId;
    }

    public static String workspaceLabelKey(final String workspaceId) {

        return "workspace.label." + workspaceId;
    }
}
