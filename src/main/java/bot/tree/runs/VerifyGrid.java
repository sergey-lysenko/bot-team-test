package bot.tree.runs;

import bot.shared.util.GridHelper;
import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import bot.shared.util.ViewportHelper;
import com.fasterxml.jackson.databind.JsonNode;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static bot.shared.Locators.NAVBAR_QUOTA_PILL;
import static bot.shared.Locators.RUNS_AGENT_ROLLUP;
import static bot.shared.Locators.RUNS_ALL_GRIDS;
import static bot.shared.Locators.RUNS_FIRST_TURN_AUTOSLEEP_SUMMARY;
import static bot.shared.Locators.RUNS_GRID;
import static bot.shared.Locators.RUNS_METRIC_CARD;
import static bot.shared.Locators.RUNS_QUOTA_BAR_5H;
import static bot.shared.Locators.RUNS_QUOTA_BAR_WEEKLY;
import static bot.shared.Locators.RUNS_QUOTA_CHART;
import static bot.shared.Locators.RUNS_QUOTA_PANEL;
import static bot.shared.Locators.RUNS_QUOTA_RAW_BUTTON;
import static bot.shared.Locators.RUNS_REFRESH_BUTTON;
import static bot.shared.Locators.RUNS_USAGE_BUTTON;
import static bot.shared.Locators.RUNS_USAGE_CLOSE_BUTTON;
import static bot.shared.Locators.RUNS_USAGE_OUTPUT;
import static bot.shared.Locators.RUNS_USAGE_SECTION;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies the Runs &amp; Usage {@code PageHeader} toolbar controls, {@code MetricCardComponent}
 * KPI cards, refresh cycle, single-{@code vaadin-grid} invariant and columns (including {@code BT-74}
 * {@code End Quota}), comma-space formatting, {@code BT-71} non-squishing raw {@code agy /usage} drawer,
 * {@code BT-74} live quota panel &amp; navbar pill parity, and {@code /api/print/runs} contract.
 */
@SuppressWarnings("unused")
public class VerifyGrid extends Leaf {

    private static final List<String> EXPECTED_HEADERS = List.of(
            "Started", "Agent", "Status", "Model", "Duration", "In / Out Tokens", "Exit", "Error");
    private static final List<String> EXPECTED_METRIC_IDS = List.of(
            "total", "running", "success", "tokens");

    private TeamApiClient.HealthSnapshot health;
    private boolean buttonsPresent = false;
    private boolean kpiCardsPresent = false;
    private int statsGridCols = -1;
    private boolean mobileTwoColApplies = false;
    private int totalGridCount = -1;
    private GridHelper.GridSnapshot snapshot;
    private List<String> listFormattingViolations = List.of();

    private boolean quotaFeaturePresent = false;
    private boolean endQuotaColumnPresent = false;
    private boolean printRunsContractVerified = false;
    private boolean quotaVisibilityParityVerified = false;
    private String quotaVisibilityDiagnostic = "";

    private boolean bt71DrawerExercised = false;
    private boolean bt71DrawerVerified = false;
    private String bt71Diagnostic = "";

    private boolean quotaPushToggleExercised = false;
    private boolean quotaPushToggleVerified = false;
    private boolean mutatedQuotaEnabled = false;
    private boolean initialQuotaEnabled = false;

    private boolean memoryByteHealthFeaturePresent = false;
    private boolean memoryByteHealthApiVerified = false;
    private boolean memoryByteHealthUiVerified = false;
    private boolean memoryByteHealthPrintVerified = false;
    private String memoryByteHealthDiagnostic = "";

    private boolean firstTurnAutoSleepFeaturePresent = false;
    private boolean firstTurnAutoSleepApiVerified = false;
    private boolean firstTurnAutoSleepUiVerified = false;
    private boolean firstTurnAutoSleepPrintVerified = false;
    private String firstTurnAutoSleepDiagnostic = "";

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        buttonsPresent = false;
        kpiCardsPresent = false;
        statsGridCols = -1;
        mobileTwoColApplies = false;
        totalGridCount = -1;
        snapshot = null;
        listFormattingViolations = List.of();
        quotaFeaturePresent = false;
        endQuotaColumnPresent = false;
        printRunsContractVerified = false;
        quotaVisibilityParityVerified = false;
        quotaVisibilityDiagnostic = "";
        bt71DrawerExercised = false;
        bt71DrawerVerified = false;
        bt71Diagnostic = "";
        quotaPushToggleExercised = false;
        quotaPushToggleVerified = false;
        mutatedQuotaEnabled = false;
        initialQuotaEnabled = false;
        memoryByteHealthFeaturePresent = false;
        memoryByteHealthApiVerified = false;
        memoryByteHealthUiVerified = false;
        memoryByteHealthPrintVerified = false;
        memoryByteHealthDiagnostic = "";
        firstTurnAutoSleepFeaturePresent = false;
        firstTurnAutoSleepApiVerified = false;
        firstTurnAutoSleepUiVerified = false;
        firstTurnAutoSleepPrintVerified = false;
        firstTurnAutoSleepDiagnostic = "";

        buttonsPresent = UiHelper.isPresentFast(RUNS_REFRESH_BUTTON)
                && UiHelper.isPresentFast(RUNS_USAGE_BUTTON);
        kpiCardsPresent = EXPECTED_METRIC_IDS.stream()
                .allMatch(id -> UiHelper.isPresentFast(descriptor(RUNS_METRIC_CARD, id)));
        final int vw = ViewportHelper.currentInnerWidth();
        mobileTwoColApplies = vw > 0 && vw <= 768;
        statsGridCols = UiHelper.readStatsGridColumnCount();

        UiHelper.clickVisible(this, RUNS_REFRESH_BUTTON);
        UiHelper.waitForIdle(this);
        totalGridCount = findAll(RUNS_ALL_GRIDS, Duration.ZERO).size();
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

        // BT-74 quota & BT-76 memory byte-size health contract checks
        final TeamApiClient.ApiResult printRes = TeamApiClient.fetchPrintRunsRaw();
        final TeamApiClient.ApiResult rollupRes = TeamApiClient.fetchRunRollupRaw("all");
        if (rollupRes.statusCode() == 200 && rollupRes.json().path("agents").isArray()) {
            final JsonNode agents = rollupRes.json().path("agents");
            boolean anyMemBytesField = false;
            boolean allAgentsValid = true;
            boolean anyNonMissing = false;
            final Set<String> validStatuses = Set.of("OK", "WARN", "OVER", "MISSING");
            for (final JsonNode a : agents) {
                if (a.has("memorySizeBytes")) {
                    anyMemBytesField = true;
                    final String mh = a.path("memoryHealth").asText("");
                    final long sz = a.path("memorySizeBytes").asLong(-1L);
                    final int lines = a.path("memoryLineCount").asInt(-1);
                    if (!validStatuses.contains(mh) || sz < 0L || lines < 0) {
                        allAgentsValid = false;
                    }
                    if ("MISSING".equals(mh) && (sz != 0L || lines != 0)) {
                        allAgentsValid = false;
                    }
                    if (!"MISSING".equals(mh)) {
                        anyNonMissing = true;
                    }
                }
            }
            if (anyMemBytesField) {
                memoryByteHealthFeaturePresent = true;
                memoryByteHealthApiVerified = allAgentsValid && !rollupRes.body().contains("/Users/");
                if (UiHelper.isPresentFast(RUNS_AGENT_ROLLUP)) {
                    UiHelper.scrollIntoView(find(RUNS_AGENT_ROLLUP));
                }
                final String uiCheck = inspectMemoryHealthBadges();
                memoryByteHealthUiVerified = uiCheck.startsWith("OK:");
                memoryByteHealthPrintVerified = printRes.statusCode() == 200
                        && printRes.body().contains("data-testid=\"print-memory-health\"")
                        && (!anyNonMissing || printRes.body().contains(" KB"));
                memoryByteHealthDiagnostic = "api=" + memoryByteHealthApiVerified
                        + ", ui=" + uiCheck
                        + ", print=" + memoryByteHealthPrintVerified;
            }

            // BT-81 First-Turn Auto-Sleep rollup, KPI attribute, summary badge, and print contracts
            final JsonNode summaryNode = rollupRes.json().path("summary");
            if (summaryNode.has("firstTurnAutoSleepCount")) {
                firstTurnAutoSleepFeaturePresent = true;
                final int summaryFt = summaryNode.path("firstTurnAutoSleepCount").asInt(-1);
                final int retiredWithRuns = rollupRes.json().path("retiredAgentsWithRuns").asInt(0);
                int agentFtSum = 0;
                boolean allAgentsHaveFtField = true;
                for (final JsonNode a : agents) {
                    if (!a.has("firstTurnAutoSleepCount") || a.path("firstTurnAutoSleepCount").asInt(-1) < 0) {
                        allAgentsHaveFtField = false;
                    } else {
                        agentFtSum += a.path("firstTurnAutoSleepCount").asInt(0);
                    }
                }
                final boolean sumMatches = retiredWithRuns == 0
                        ? (agentFtSum == summaryFt)
                        : (agentFtSum <= summaryFt);
                firstTurnAutoSleepApiVerified = summaryFt >= 0 && allAgentsHaveFtField && sumMatches;

                final String uiFtAttr = readStatsGridFirstTurnCountAttr();
                final boolean summaryBadgeVisible = UiHelper.isDisplayedFast(RUNS_FIRST_TURN_AUTOSLEEP_SUMMARY);
                final boolean badgeMatches = summaryFt > 0 ? summaryBadgeVisible : !summaryBadgeVisible;
                firstTurnAutoSleepUiVerified = String.valueOf(summaryFt).equals(uiFtAttr) && badgeMatches;

                final boolean printRunsOk = printRes.statusCode() == 200
                        && (summaryFt > 0
                                ? printRes.body().contains("1st-turn auto-sleep")
                                : !printRes.body().contains("print-first-turn-autosleep-badge"));
                boolean printSessionOk = true;
                final TeamApiClient.SleepinessOverview sleepOv = TeamApiClient.fetchSleepinessOverview();
                for (final TeamApiClient.AgentSleepinessSnapshot ag : sleepOv.agents()) {
                    if (null != ag.sessionId() && !ag.sessionId().isBlank()) {
                        final TeamApiClient.ApiResult sessPrint = TeamApiClient.fetchPrintSessionRaw(ag.sessionId());
                        printSessionOk = sessPrint.statusCode() == 200
                                && sessPrint.body().contains("Session Status")
                                && sessPrint.body().contains("Messages");
                        break;
                    }
                }
                firstTurnAutoSleepPrintVerified = printRunsOk && printSessionOk;
                firstTurnAutoSleepDiagnostic = "summaryFt=" + summaryFt + ", agentFtSum=" + agentFtSum
                        + ", retired=" + retiredWithRuns + ", uiAttr=" + uiFtAttr
                        + ", badgeVisible=" + summaryBadgeVisible + ", printRuns=" + printRunsOk
                        + ", printSession=" + printSessionOk;
            }
        }

        // BT-74 quota contract checks (gracefully skipped on pre-BT-74 live instances returning 404)
        final TeamApiClient.ApiResult quotaRes = TeamApiClient.fetchQuotaOverviewRaw();
        if (quotaRes.statusCode() == 200) {
            quotaFeaturePresent = true;
            final TeamApiClient.QuotaOverviewSnapshot ov = TeamApiClient.parseQuotaOverview(quotaRes.json());
            initialQuotaEnabled = ov.config().enabled();
            endQuotaColumnPresent = snapshot.headers().contains("End Quota");

            printRunsContractVerified = printRes.statusCode() == 200
                    && printRes.body().contains("End Quota")
                    && (!ov.config().enabled() || !ov.hasLatest() || printRes.body().contains("print-quota-summary"));

            UiHelper.scrollIntoView(find(RUNS_REFRESH_BUTTON));
            final boolean panelVisible = UiHelper.isDisplayedFast(RUNS_QUOTA_PANEL);
            final boolean pillVisible = UiHelper.isDisplayedFast(NAVBAR_QUOTA_PILL);
            if (!ov.config().enabled()) {
                quotaVisibilityParityVerified = !panelVisible && !pillVisible;
                quotaVisibilityDiagnostic = "disabled: panel=" + panelVisible + ", pill=" + pillVisible;
            } else {
                if (UiHelper.isPresentFast(RUNS_QUOTA_PANEL)) {
                    UiHelper.scrollIntoView(find(RUNS_QUOTA_PANEL));
                }
                final boolean barsAndChartOk = !ov.hasLatest()
                        || (UiHelper.isPresentFast(RUNS_QUOTA_BAR_WEEKLY)
                                && UiHelper.isPresentFast(RUNS_QUOTA_BAR_5H)
                                && UiHelper.isPresentFast(RUNS_QUOTA_CHART)
                                && UiHelper.isPresentFast(RUNS_QUOTA_RAW_BUTTON));
                final boolean pillOk = ov.hasLatest() ? pillVisible : !pillVisible;
                final boolean toneParityOk = !ov.hasLatest() || verifyQuotaToneParity(ov, health.isSandbox());
                quotaVisibilityParityVerified = UiHelper.isDisplayedFast(RUNS_QUOTA_PANEL)
                        && barsAndChartOk && pillOk && toneParityOk;
                quotaVisibilityDiagnostic = "enabled(hasLatest=" + ov.hasLatest() + "): panel="
                        + UiHelper.isDisplayedFast(RUNS_QUOTA_PANEL)
                        + ", pill=" + pillVisible + ", barsChart=" + barsAndChartOk
                        + ", toneParity=" + toneParityOk;
            }

            if (health.isSandbox()) {
                try {
                    // 1. BT-71 raw drawer layout verification (must run while quota.enabled=false -> zero DB rows)
                    if (UiHelper.isPresentFast(RUNS_USAGE_BUTTON)) {
                        bt71DrawerExercised = true;
                        final boolean initiallyHidden = !UiHelper.isDisplayedFast(RUNS_USAGE_SECTION);
                        UiHelper.clickVisible(this, RUNS_USAGE_BUTTON);
                        UiHelper.waitUntil(this, Duration.ofSeconds(20),
                                "BT-71 usage drawer to display settled agy /usage output", () -> {
                                    if (!UiHelper.isPresentFast(RUNS_USAGE_SECTION)) {
                                        return false;
                                    }
                                    UiHelper.scrollIntoView(find(RUNS_USAGE_SECTION));
                                    if (!UiHelper.isDisplayedFast(RUNS_USAGE_SECTION)
                                            || !UiHelper.isPresentFast(RUNS_USAGE_OUTPUT)) {
                                        return false;
                                    }
                                    final WebElement pre = find(RUNS_USAGE_OUTPUT);
                                    final String txt = safeText(pre);
                                    return !txt.isBlank() && !txt.contains("Running agy");
                                });
                        final WebElement pre = find(RUNS_USAGE_OUTPUT);
                        UiHelper.scrollIntoView(pre);
                        final String metrics = inspectUsageOutputGeometry();
                        final boolean geometryOk = metrics.startsWith("OK:");

                        UiHelper.clickVisible(this, RUNS_USAGE_CLOSE_BUTTON);
                        UiHelper.waitUntil(this, Duration.ofSeconds(6),
                                "BT-71 usage drawer to hide on close button",
                                () -> !UiHelper.isDisplayedFast(RUNS_USAGE_SECTION));
                        bt71DrawerVerified = initiallyHidden && geometryOk
                                && findAll(RUNS_ALL_GRIDS, Duration.ZERO).size() == 1;
                        bt71Diagnostic = "initiallyHidden=" + initiallyHidden + ", " + metrics;
                    }

                    // 2. BT-74 live @Push enable/disable toggle verification on /runs (zero LLM tokens)
                    if (!initialQuotaEnabled) {
                        quotaPushToggleExercised = true;
                        mutatedQuotaEnabled = true;
                        final TeamApiClient.ApiResult enRes = TeamApiClient.updateQuotaConfigRaw(Map.of("enabled", true));
                        UiHelper.waitUntil(this, Duration.ofSeconds(10),
                                "BT-74 runs-quota-panel to appear via live @Push when enabled", () -> {
                                    if (!UiHelper.isPresentFast(RUNS_QUOTA_PANEL)) {
                                        return false;
                                    }
                                    UiHelper.scrollIntoView(find(RUNS_QUOTA_PANEL));
                                    return UiHelper.isDisplayedFast(RUNS_QUOTA_PANEL);
                                });
                        final boolean rawBtnPresent = UiHelper.isPresentFast(RUNS_QUOTA_RAW_BUTTON);

                        final TeamApiClient.ApiResult disRes = TeamApiClient.updateQuotaConfigRaw(Map.of("enabled", false));
                        UiHelper.waitUntil(this, Duration.ofSeconds(10),
                                "BT-74 runs-quota-panel to hide via live @Push when disabled",
                                () -> !UiHelper.isDisplayedFast(RUNS_QUOTA_PANEL));
                        quotaPushToggleVerified = enRes.statusCode() == 200
                                && disRes.statusCode() == 200
                                && rawBtnPresent
                                && !UiHelper.isDisplayedFast(RUNS_QUOTA_PANEL);
                        if (disRes.statusCode() == 200) {
                            mutatedQuotaEnabled = false;
                        }
                    }
                } finally {
                    cleanupSandboxState();
                }
            }
        }
    }

    @Override
    public final void finals() {

        cleanupSandboxState();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(RUNS_GRID);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(buttonsPresent, "Runs view missing Refresh or Check agy /usage button");
        assertTrue(kpiCardsPresent, "Runs view missing one or more MetricCardComponent KPI cards (runs-metric-*)");
        assertTrue(totalGridCount == 1,
                "Runs view single vaadin-grid invariant violated: expected 1, got " + totalGridCount);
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
        if (quotaFeaturePresent) {
            assertTrue(endQuotaColumnPresent,
                    "BT-74 Runs grid missing 'End Quota' column header (actual: " + snapshot.headers() + ")");
            assertTrue(printRunsContractVerified,
                    "BT-74 /api/print/runs did not return 200 with expected End Quota / quota summary markup");
            assertTrue(quotaVisibilityParityVerified,
                    "BT-74 /runs quota panel & navbar pill visibility disagreed with /api/v1/quota ("
                            + quotaVisibilityDiagnostic + ")");
            if (bt71DrawerExercised) {
                assertTrue(bt71DrawerVerified,
                        "BT-71 /runs raw agy /usage drawer failed non-squishing/close verification: " + bt71Diagnostic);
            }
            if (quotaPushToggleExercised) {
                assertTrue(quotaPushToggleVerified,
                        "BT-74 /runs quota panel did not live-toggle visibility cleanly via @Push");
            }
        }
        if (memoryByteHealthFeaturePresent) {
            assertTrue(memoryByteHealthApiVerified,
                    "BT-76 /api/v1/runs/rollup memorySizeBytes/memoryHealth contract failed: " + memoryByteHealthDiagnostic);
            assertTrue(memoryByteHealthUiVerified,
                    "BT-76 /runs Memory Health badges/tooltips failed KB verification: " + memoryByteHealthDiagnostic);
            assertTrue(memoryByteHealthPrintVerified,
                    "BT-76 /api/print/runs missing print-memory-health table or KB badges: " + memoryByteHealthDiagnostic);
        }
        if (firstTurnAutoSleepFeaturePresent) {
            assertTrue(firstTurnAutoSleepApiVerified,
                    "BT-81 /api/v1/runs/rollup firstTurnAutoSleepCount contract failed: " + firstTurnAutoSleepDiagnostic);
            assertTrue(firstTurnAutoSleepUiVerified,
                    "BT-81 /runs data-first-turn-autosleep-count or summary badge parity failed: " + firstTurnAutoSleepDiagnostic);
            assertTrue(firstTurnAutoSleepPrintVerified,
                    "BT-81 /api/print/runs or /api/print/session contract failed: " + firstTurnAutoSleepDiagnostic);
        }
        return true;
    }

    private void cleanupSandboxState() {

        if (UiHelper.isDisplayedFast(RUNS_USAGE_CLOSE_BUTTON)) {
            try {
                UiHelper.clickVisible(this, RUNS_USAGE_CLOSE_BUTTON);
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
        if (mutatedQuotaEnabled && null != health && health.isSandbox()) {
            try {
                TeamApiClient.updateQuotaConfigRaw(Map.of("enabled", initialQuotaEnabled));
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
            mutatedQuotaEnabled = false;
        }
    }

    private static boolean verifyQuotaToneParity(
            final TeamApiClient.QuotaOverviewSnapshot ov,
            final boolean enforceResetAwareFloor) {

        if (enforceResetAwareFloor) {
            if (null != ov.weeklyPacing() && null != ov.weeklyPacing().actualPct()) {
                final String expected = TeamApiClient.expectedResetAwareQuotaStatus(ov.weeklyPacing());
                if (!expected.equals(ov.weeklyPacing().status())) {
                    return false;
                }
            }
            if (null != ov.fiveHPacing() && null != ov.fiveHPacing().actualPct()) {
                final String expected = TeamApiClient.expectedResetAwareQuotaStatus(ov.fiveHPacing());
                if (!expected.equals(ov.fiveHPacing().status())) {
                    return false;
                }
            }
        }
        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return true;
        }
        final String expectedPillTone = TeamApiClient.expectedQuotaToneClass(ov.worstStatus());
        final String expectedWeeklyTone = null == ov.weeklyPacing()
                ? "" : TeamApiClient.expectedQuotaToneClass(ov.weeklyPacing().status());
        final String expected5hTone = null == ov.fiveHPacing()
                ? "" : TeamApiClient.expectedQuotaToneClass(ov.fiveHPacing().status());
        final Object raw = js.executeScript("""
                const checkClass = (el, cls) => !cls || (el && el.classList && el.classList.contains(cls));
                const pill = document.querySelector('[data-testid="navbar-quota-pill"]');
                const wFill = document.querySelector('[data-testid="runs-quota-bar-weekly"] .bt-quota-fill');
                const hFill = document.querySelector('[data-testid="runs-quota-bar-5h"] .bt-quota-fill');
                const pillStatusOk = !arguments[3] || (pill && pill.getAttribute('data-quota-status') === arguments[3]);
                return pillStatusOk
                    && checkClass(pill, arguments[0])
                    && checkClass(wFill, arguments[1])
                    && checkClass(hFill, arguments[2]);
                """, expectedPillTone, expectedWeeklyTone, expected5hTone, ov.worstStatus());
        return Boolean.TRUE.equals(raw);
    }

    private static String inspectMemoryHealthBadges() {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object raw = js.executeScript(
                    "const sec = document.querySelector('[data-testid=\"runs-agent-rollup\"]');"
                            + "if (!sec) return 'FAIL:missing-rollup';"
                            + "if (sec.textContent.includes('>120L')) return 'FAIL:stale-120L-header';"
                            + "const rows = Array.from(sec.querySelectorAll('tr[data-testid^=\"runs-agent-row-\"]'));"
                            + "if (rows.length === 0) return 'FAIL:no-rows';"
                            + "let checked = 0;"
                            + "for (const tr of rows) {"
                            + "  const badges = Array.from(tr.querySelectorAll('span[title]'));"
                            + "  const mem = badges.find(s => /\\d+L\\s*\\u00B7\\s*\\d+\\.\\d+\\s*KB/.test(s.textContent) || s.textContent.trim() === 'Missing');"
                            + "  if (!mem) return 'FAIL:missing-kb-badge:' + tr.getAttribute('data-testid');"
                            + "  const tip = mem.getAttribute('title') || '';"
                            + "  const txt = mem.textContent.trim();"
                            + "  if (txt === 'Missing') {"
                            + "    if (!tip.includes('not created')) return 'FAIL:missing-tip:' + tip;"
                            + "  } else if (!tip.includes('/ 120 lines') || !tip.includes('/ 24 KB')) {"
                            + "    return 'FAIL:bad-tip:' + txt + ' -> ' + tip;"
                            + "  }"
                            + "  checked++;"
                            + "}"
                            + "return 'OK:rows=' + checked;");
            return raw == null ? "FAIL:null" : String.valueOf(raw);
        }
        return "FAIL:no-js";
    }

    private static String inspectUsageOutputGeometry() {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object raw = js.executeScript(
                    "const pre = document.querySelector('[data-testid=\"runs-usage-output\"]');"
                            + "if (!pre) return 'FAIL:missing';"
                            + "const r = pre.getBoundingClientRect();"
                            + "const cs = getComputedStyle(pre);"
                            + "const overflowX = Math.max(0, document.documentElement.scrollWidth - document.documentElement.clientWidth);"
                            + "const h = Math.round(r.height);"
                            + "const sh = pre.scrollHeight;"
                            + "const ch = pre.clientHeight;"
                            + "const ok = h >= 40 && cs.flexShrink === '0' && overflowX <= 1 && (sh <= ch + 4 || ch >= 280);"
                            + "return (ok ? 'OK:' : 'FAIL:') + 'h=' + h + ',sh=' + sh + ',ch=' + ch + ',flexShrink=' + cs.flexShrink + ',overflowX=' + overflowX;");
            return raw == null ? "FAIL:null" : String.valueOf(raw);
        }
        return "FAIL:no-js";
    }

    private static String readStatsGridFirstTurnCountAttr() {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object raw = js.executeScript(
                    "const grid = document.querySelector('.dashboard-stats-grid');"
                            + "return grid ? grid.getAttribute('data-first-turn-autosleep-count') : null;");
            return raw == null ? "" : String.valueOf(raw);
        }
        return "";
    }

    private static String safeText(final WebElement el) {

        final String v = el.getText();
        if (null != v && !v.isBlank()) {
            return v.trim();
        }
        final String raw = el.getDomProperty("textContent");
        return null == raw ? "" : raw.trim();
    }
}
