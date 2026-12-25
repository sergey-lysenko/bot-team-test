package bot.shared;

import java.net.URI;
import java.util.Locale;

/**
 * Top-level Bot Team views mapped to their drawer {@code RouterLink} href,
 * route prefix, and primary marker text.
 */
@SuppressWarnings("MissingJavadoc")
public enum View {

    WORKSPACE("Workspace", "workspace", "/workspace", "Jira ("),
    MEETING_ROOM("Meeting Room", "meeting", "/meeting", "#general"),
    PEOPLE("People", "people", "/people", "People"),
    TEAM_ADMIN("Team & Workspaces", "team", "/team", "Workspaces"),
    ARCHIVE("Session Archive", "archive", "/archive", "Session Archive"),
    RUNS("Runs & Usage", "runs", "/runs", "Agent Runs & Quota"),
    STORAGE("Data Storage", "storage", "/storage", "Data Storage"),
    SETTINGS("Settings", "settings", "/settings", "LLM & Execution Defaults");

    private final String displayName;
    private final String navHref;
    private final String routePrefix;
    private final String markerText;

    View(final String displayName, final String navHref, final String routePrefix, final String markerText) {

        this.displayName = displayName;
        this.navHref = navHref;
        this.routePrefix = routePrefix;
        this.markerText = markerText;
    }

    public String displayName() {

        return displayName;
    }

    public String navHref() {

        return navHref;
    }

    public String routePrefix() {

        return routePrefix;
    }

    public String markerText() {

        return markerText;
    }

    public boolean matchesUrl(final String currentUrl) {

        if (null == currentUrl || currentUrl.isBlank()) return false;
        final String path = URI.create(currentUrl).getPath().toLowerCase(Locale.ROOT);
        if (this == WORKSPACE) {
            return path.isEmpty() || "/".equals(path) || path.startsWith("/workspace");
        }
        return path.equals(routePrefix) || path.startsWith(routePrefix + "/");
    }

    public static View fromDisplayName(final String name) {

        if (null == name || name.isBlank()) {
            return null;
        }
        for (final View view : values()) {
            if (view.displayName.equalsIgnoreCase(name) || view.navHref.equalsIgnoreCase(name)) {
                return view;
            }
        }
        return null;
    }
}
