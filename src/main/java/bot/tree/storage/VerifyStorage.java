package bot.tree.storage;

import bot.shared.util.GridHelper;
import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import bot.shared.util.ViewportHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static bot.shared.Locators.STORAGE_BUCKETS_GRID;
import static bot.shared.Locators.STORAGE_DIR_PILL;
import static bot.shared.Locators.STORAGE_LARGEST_GRID;
import static bot.shared.Locators.STORAGE_METRIC_CARD;
import static bot.shared.Locators.STORAGE_REFRESH_BUTTON;
import static bot.shared.Locators.STORAGE_TABLES_GRID;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of the {@code /storage} Data Storage Breakdown view:
 * reconciles the data-dir pill, all 4 KPI cards, refresh control, and all 3 Vaadin grids
 * (storage buckets, H2 table counts, largest app-data files) against {@code GET /api/v1/storage}.
 */
@SuppressWarnings("unused")
public class VerifyStorage extends Leaf {

    private static final List<String> EXPECTED_METRICS = List.of("appdata", "total", "db", "disk");
    private static final List<String> EXPECTED_BUCKET_HEADERS = List.of(
            "Storage Type", "Category", "Size", "Share (App Data)", "Files", "Last Updated", "Contents");
    private static final List<String> EXPECTED_TABLE_HEADERS = List.of("Entity", "Table", "Rows");
    private static final List<String> EXPECTED_LARGEST_HEADERS = List.of("Type", "Size", "Path (relative to data dir)");

    private TeamApiClient.StorageOverviewSnapshot api;
    private String dirPillText = "";
    private int statsGridCols = -1;
    private boolean mobileTwoColApplies = false;
    private final List<String> missingMetrics = new ArrayList<>();
    private final List<String> metricTexts = new ArrayList<>();
    private GridHelper.GridSnapshot bucketsGrid;
    private GridHelper.GridSnapshot tablesGrid;
    private GridHelper.GridSnapshot largestGrid;
    private List<String> listFormattingViolations = List.of();

    @Override
    public final void action() throws SafeguardException {

        missingMetrics.clear();
        metricTexts.clear();

        if (UiHelper.isDisplayedFast(STORAGE_REFRESH_BUTTON)) {
            UiHelper.clickVisible(this, STORAGE_REFRESH_BUTTON);
            UiHelper.waitForIdle(this);
        }

        api = TeamApiClient.fetchStorageOverview();
        dirPillText = find(STORAGE_DIR_PILL).getText().trim();
        final int vw = ViewportHelper.currentInnerWidth();
        mobileTwoColApplies = vw > 0 && vw <= 768;
        statsGridCols = UiHelper.readStatsGridColumnCount();

        for (final String key : EXPECTED_METRICS) {
            final String loc = descriptor(STORAGE_METRIC_CARD, key);
            if (!UiHelper.isPresentFast(loc)) {
                missingMetrics.add(key);
            } else {
                metricTexts.add(find(loc).getText().trim());
            }
        }

        bucketsGrid = GridHelper.readGrid(this, STORAGE_BUCKETS_GRID);
        tablesGrid = GridHelper.readGrid(this, STORAGE_TABLES_GRID);
        largestGrid = GridHelper.readGrid(this, STORAGE_LARGEST_GRID);

        final List<String> violations = new ArrayList<>();
        collectGridViolations("Storage buckets grid", bucketsGrid, violations);
        collectGridViolations("Storage tables grid", tablesGrid, violations);
        collectGridViolations("Storage largest files grid", largestGrid, violations);
        listFormattingViolations = List.copyOf(violations);
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(STORAGE_DIR_PILL) && UiHelper.isPresentFast(STORAGE_BUCKETS_GRID);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(null != api && !api.dataDir().isBlank(), "GET /api/v1/storage returned blank dataDir");
        assertEquals(api.dataDir(), dirPillText, "Storage dataDir pill disagrees with GET /api/v1/storage");
        assertTrue(missingMetrics.isEmpty(), "Missing storage KPI metric card(s): " + missingMetrics);
        if (mobileTwoColApplies) {
            assertTrue(statsGridCols == 2,
                    "BT-12 mobile KPI grid on /storage expected 2 columns at <=768px, got " + statsGridCols);
        }
        assertEquals(EXPECTED_METRICS.size(), metricTexts.size(), "Unexpected storage KPI card count");
        assertTrue(metricTexts.get(0).contains(api.formattedAppData()),
                "Persistent App Data card does not display API formattedAppData '" + api.formattedAppData()
                        + "': " + metricTexts.get(0));
        assertTrue(metricTexts.get(1).contains(api.formattedTotal()),
                "Total Data Dir card does not display API formattedTotal '" + api.formattedTotal()
                        + "': " + metricTexts.get(1));
        assertTrue(metricTexts.get(2).contains(api.tableCount() + " tables"),
                "H2 Database card does not display expected table count (" + api.tableCount() + "): " + metricTexts.get(2));
        assertTrue(isDiskFreeCloseEnough(metricTexts.get(3), api.formattedDiskUsable()),
                "Volume Free Space card does not match API formattedDiskUsable '" + api.formattedDiskUsable()
                        + "' (within live write tolerance): " + metricTexts.get(3));

        for (final String header : EXPECTED_BUCKET_HEADERS) {
            assertTrue(bucketsGrid.headers().contains(header),
                    "Storage buckets grid missing column '" + header + "' (actual: " + bucketsGrid.headers() + ")");
        }
        for (final String header : EXPECTED_TABLE_HEADERS) {
            assertTrue(tablesGrid.headers().contains(header),
                    "H2 tables grid missing column '" + header + "' (actual: " + tablesGrid.headers() + ")");
        }
        for (final String header : EXPECTED_LARGEST_HEADERS) {
            assertTrue(largestGrid.headers().contains(header),
                    "Largest files grid missing column '" + header + "' (actual: " + largestGrid.headers() + ")");
        }

        assertEquals(api.bucketCount(), bucketsGrid.rows().size(),
                "Storage buckets grid row count disagrees with GET /api/v1/storage");
        assertTrue(api.bucketIds().contains("h2-db"), "GET /api/v1/storage missing expected 'h2-db' bucket");
        assertTrue(api.bucketIds().contains("snapshots"), "GET /api/v1/storage missing expected 'snapshots' bucket");
        assertTrue(api.bucketIds().contains("runtime-jars"), "GET /api/v1/storage missing expected 'runtime-jars' bucket");
        for (final Map<String, String> row : largestGrid.rows()) {
            final String path = row.getOrDefault("Path (relative to data dir)", "").toLowerCase();
            assertTrue(!path.contains(".credentials/") && !path.endsWith("/.env") && !path.equals(".env")
                            && !path.contains(".env.") && !path.contains("runtime-bot-team-"),
                    "Sensitive or runtime artifact leaked into Largest Files grid: " + path);
        }
        assertEquals(api.tableCount(), tablesGrid.rows().size(),
                "H2 tables grid row count disagrees with GET /api/v1/storage");
        assertTrue(largestGrid.rows().size() <= api.largestCount()
                        && (api.largestCount() == 0 || !largestGrid.rows().isEmpty()),
                "Largest files grid row count (" + largestGrid.rows().size()
                        + ") inconsistent with API largestFiles (" + api.largestCount() + ")");
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("Data Storage grids", listFormattingViolations));
        return true;
    }

    private static boolean isDiskFreeCloseEnough(final String cardText, final String expectedFormatted) {

        if (null == cardText || null == expectedFormatted || expectedFormatted.isBlank()) {
            return false;
        }
        if (cardText.contains(expectedFormatted)) {
            return true;
        }
        final var matcher = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(TB|GB|MB|KB|B)\\b").matcher(expectedFormatted);
        final var cardMatcher = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(TB|GB|MB|KB|B)\\b").matcher(cardText);
        if (!matcher.find() || !cardMatcher.find()) {
            return false;
        }
        if (!matcher.group(2).equals(cardMatcher.group(2))) {
            return false;
        }
        final double expected = Double.parseDouble(matcher.group(1));
        final double actual = Double.parseDouble(cardMatcher.group(1));
        return Math.abs(actual - expected) <= Math.max(0.5, expected * 0.01);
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
