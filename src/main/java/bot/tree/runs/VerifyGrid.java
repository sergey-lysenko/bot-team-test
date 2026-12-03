package bot.tree.runs;

import bot.shared.util.GridHelper;
import bot.shared.util.ListFormattingValidator;
import bot.shared.util.UiHelper;
import bot.shared.util.ViewportHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static bot.shared.Locators.RUNS_GRID;
import static bot.shared.Locators.RUNS_METRIC_CARD;
import static bot.shared.Locators.RUNS_REFRESH_BUTTON;
import static bot.shared.Locators.RUNS_USAGE_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies the Runs &amp; Usage {@code PageHeader} toolbar controls, {@code MetricCardComponent}
 * KPI cards, refresh cycle, Vaadin grid columns, and comma-space formatting across non-error metadata columns.
 */
@SuppressWarnings("unused")
public class VerifyGrid extends Leaf {

    private static final List<String> EXPECTED_HEADERS = List.of(
            "Started", "Agent", "Status", "Model", "Duration", "In / Out Tokens", "Exit", "Error");
    private static final List<String> EXPECTED_METRIC_IDS = List.of(
            "total", "running", "success", "tokens");

    private boolean buttonsPresent = false;
    private boolean kpiCardsPresent = false;
    private int statsGridCols = -1;
    private boolean mobileTwoColApplies = false;
    private GridHelper.GridSnapshot snapshot;
    private List<String> listFormattingViolations = List.of();

    @Override
    public final void action() throws SafeguardException {

        buttonsPresent = UiHelper.isPresentFast(RUNS_REFRESH_BUTTON)
                && UiHelper.isPresentFast(RUNS_USAGE_BUTTON);
        kpiCardsPresent = EXPECTED_METRIC_IDS.stream()
                .allMatch(id -> UiHelper.isPresentFast(descriptor(RUNS_METRIC_CARD, id)));
        final int vw = ViewportHelper.currentInnerWidth();
        mobileTwoColApplies = vw > 0 && vw <= 768;
        statsGridCols = UiHelper.readStatsGridColumnCount();

        UiHelper.clickVisible(this, RUNS_REFRESH_BUTTON);
        UiHelper.waitForIdle(this);
        snapshot = GridHelper.readGrid(this, RUNS_GRID);

        final List<String> violations = new ArrayList<>();
        for (final Map<String, String> row : snapshot.rows()) {
            for (final Map.Entry<String, String> cell : row.entrySet()) {
                if ("Error".equalsIgnoreCase(cell.getKey())) {
                    continue;
                }
                ListFormattingValidator.collectViolations(
                        "Runs grid [" + cell.getKey() + "]", cell.getValue(), violations);
            }
        }
        listFormattingViolations = List.copyOf(violations);
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(RUNS_GRID);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(buttonsPresent, "Runs view missing Refresh or Check agy /usage button");
        assertTrue(kpiCardsPresent, "Runs view missing one or more MetricCardComponent KPI cards (runs-metric-*)");
        if (mobileTwoColApplies) {
            assertTrue(statsGridCols == 2,
                    "BT-12 mobile KPI grid on /runs expected 2 columns at <=768px, got " + statsGridCols);
        }
        for (final String header : EXPECTED_HEADERS) {
            assertTrue(snapshot.headers().contains(header),
                    "Runs grid missing expected column header: " + header + " (actual: " + snapshot.headers() + ")");
        }
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("Runs grid metadata", listFormattingViolations));
        return true;
    }
}
