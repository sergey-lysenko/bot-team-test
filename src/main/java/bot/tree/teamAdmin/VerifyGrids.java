package bot.tree.teamAdmin;

import bot.shared.util.GridHelper;
import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static bot.shared.Locators.AGENTS_GRID;
import static bot.shared.Locators.WORKSPACES_GRID;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies Team Admin Workspaces and Agent Personas Vaadin grids against {@code /api/v1/workspaces}
 * and checks all visible grid cells for proper comma-space list formatting.
 */
@SuppressWarnings("unused")
public class VerifyGrids extends Leaf {

    private static final List<String> EXPECTED_WS_HEADERS = List.of("ID", "Label", "Jira Project", "Order", "Actions");
    private static final List<String> EXPECTED_AGENT_HEADERS = List.of(
            "Agent ID", "Workspace", "Role", "Lifecycle", "Mode", "Channel", "Display Name", "Working Dir", "Actions");

    private GridHelper.GridSnapshot wsGrid;
    private GridHelper.GridSnapshot agentGrid;
    private int apiWorkspaceCount = 0;
    private int apiEnabledAgentCount = 0;
    private List<String> listFormattingViolations = List.of();

    @Override
    public final void action() throws SafeguardException {

        final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
        apiWorkspaceCount = workspaces.size();
        apiEnabledAgentCount = workspaces.stream().mapToInt(w -> w.agents().size()).sum();

        wsGrid = GridHelper.readGrid(this, WORKSPACES_GRID);
        agentGrid = GridHelper.readGrid(this, AGENTS_GRID);

        final List<String> violations = new ArrayList<>();
        collectGridViolations("Workspaces grid", wsGrid, violations);
        collectGridViolations("Agent Personas grid", agentGrid, violations);
        listFormattingViolations = List.copyOf(violations);
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(WORKSPACES_GRID) && UiHelper.isPresentFast(AGENTS_GRID);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        for (final String header : EXPECTED_WS_HEADERS) {
            assertTrue(wsGrid.headers().contains(header),
                    "Workspaces grid missing expected column header: " + header + " (actual: " + wsGrid.headers() + ")");
        }
        for (final String header : EXPECTED_AGENT_HEADERS) {
            assertTrue(agentGrid.headers().contains(header),
                    "Agent Personas grid missing expected column header: " + header + " (actual: " + agentGrid.headers() + ")");
        }
        assertEquals(apiWorkspaceCount, wsGrid.rows().size(),
                "Workspaces grid row count disagrees with /api/v1/workspaces");
        assertTrue(agentGrid.rows().size() >= apiEnabledAgentCount,
                "Agent Personas grid rows (" + agentGrid.rows().size()
                        + ") fewer than enabled agents from API (" + apiEnabledAgentCount + ")");
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("Team Admin grids", listFormattingViolations));
        return true;
    }

    private static void collectGridViolations(
            final String gridName, final GridHelper.GridSnapshot grid, final List<String> violations) {

        for (final Map<String, String> row : grid.rows()) {
            for (final Map.Entry<String, String> cell : row.entrySet()) {
                ListFormattingValidator.collectViolations(
                        gridName + " [" + cell.getKey() + "]", cell.getValue(), violations);
            }
        }
    }
}
