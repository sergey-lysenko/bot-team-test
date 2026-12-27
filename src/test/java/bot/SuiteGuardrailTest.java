package bot;

import bot.shared.Locators;
import bot.shared.View;
import bot.shared.VisualGrid;
import bot.shared.util.ChatScrollValidator;
import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.TeamDataValidator;
import bot.shared.util.ViewportHelper;
import bot.shared.util.VisualHelper;
import bot.tree.meetingRoom.AmbientCatchUp;
import bot.tree.teamAdmin.FederationOps;
import bot.tree.workspace.NavbarHealth;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.math3.fraction.Fraction;
import org.junit.jupiter.api.Test;
import works.lysenko.util.apis.grid.q._Quota;
import works.lysenko.util.data.enums.ColoursIgnore;
import works.lysenko.util.grid.Theme;
import works.lysenko.util.grid.expected.ColoursQuotas;
import works.lysenko.util.grid.record.misc.IgnoreHSB;
import works.lysenko.util.grid.record.misc.Limits;

import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Era 3 architectural guardrails for the {@code bot-team-test} suite:
 * <ul>
 *     <li>1:1 locator key integrity between {@link Locators} and {@code src/main/resources/locators} (unique, non-case-colliding, zero {@code #})</li>
 *     <li>1:1 visual grid integrity between {@link VisualGrid} × themes and {@code src/main/resources/grids}</li>
 *     <li>Every resolved colour across all {@code .grid} baselines is registered in {@code src/main/resources/known/colours}</li>
 *     <li>Zero {@code sleep()} calls across the suite</li>
 *     <li>Zero legacy {@code bot.shared.lang.*} lexicon boilerplate or {@code ControlResolver} reflection</li>
 *     <li>Zero raw {@code WebElement.click()} calls bypassing framework {@code clickOn(...)} action screenshots</li>
 * </ul>
 */
class SuiteGuardrailTest {

    private static final Path MAIN_JAVA = Path.of("src/main/java");
    private static final Path LOCATORS_FILE = Path.of("src/main/resources/locators");
    private static final Path GRIDS_DIR = Path.of("src/main/resources/grids");
    private static final Path THEMES_DIR = Path.of("src/main/resources/themes");
    private static final Path KNOWN_COLOURS_FILE = Path.of("src/main/resources/known/colours");
    private static final Pattern SLEEP_CALL = Pattern.compile("\\b(?:Thread\\.)?sleep\\s*\\(");
    private static final Pattern RAW_CLICK = Pattern.compile("\\.click\\s*\\(");

    @Test
    void everyLocatorConstantMatchesLocatorsFileOneToOne() throws Exception {

        final Map<String, String> fileLocators = parseLocatorsFile();
        assertFalse(fileLocators.isEmpty(), "locators file should not be empty");

        final Set<String> constantValues = new HashSet<>();
        for (final Field field : Locators.class.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers())
                    && Modifier.isStatic(field.getModifiers())
                    && Modifier.isFinal(field.getModifiers())
                    && field.getType() == String.class) {
                final String key = (String) field.get(null);
                assertNotNull(key, "Locator constant " + field.getName() + " must not be null");
                assertTrue(fileLocators.containsKey(key),
                        "Locator constant Locators." + field.getName() + " ('" + key + "') not found in " + LOCATORS_FILE);
                final String selector = fileLocators.get(key);
                assertFalse(selector.isBlank(),
                        "Locator '" + key + "' has blank selector in " + LOCATORS_FILE);
                assertFalse(selector.contains("#"),
                        "Locator '" + key + "' must not contain '#' comment character in " + LOCATORS_FILE);
                assertFalse(selector.startsWith("(("),
                        "Locator '" + key + "' must not start with '((' (breaks bot-framework XPath prefix detection)");
                constantValues.add(key);
            }
        }

        final List<String> unreferencedKeys = fileLocators.keySet().stream()
                .filter(k -> !constantValues.contains(k))
                .toList();
        assertEquals(List.of(), unreferencedKeys,
                "Every key in src/main/resources/locators should be declared in bot.shared.Locators");
    }

    @Test
    void noSleepCallsInSuiteSource() throws IOException {

        final List<String> offenders = findMatchingLines(SLEEP_CALL);
        assertEquals(List.of(), offenders, "Suite source must use deterministic waits instead of sleep()");
    }

    @Test
    void noLexiconPackageOrControlResolverRemains() throws IOException {

        assertFalse(Files.exists(MAIN_JAVA.resolve("bot/shared/lang")),
                "bot.shared.lang lexicon directory must not exist");
        assertFalse(Files.exists(MAIN_JAVA.resolve("bot/shared/util/ControlResolver.java")),
                "ControlResolver must not exist");

        final List<String> offenders = new ArrayList<>();
        try (final Stream<Path> files = Files.walk(MAIN_JAVA)) {
            for (final Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                final String content = Files.readString(file, StandardCharsets.UTF_8);
                if (content.contains("bot.shared.lang.") || content.contains("ControlResolver")) {
                    offenders.add(MAIN_JAVA.relativize(file).toString());
                }
            }
        }
        assertEquals(List.of(), offenders, "Suite source must not reference bot.shared.lang or ControlResolver");
    }

    @Test
    void noRawElementClickCallsBypassActionScreenshots() throws IOException {

        final List<String> offenders = findMatchingLines(RAW_CLICK);
        assertEquals(List.of(), offenders,
                "Suite source must use framework clickOn(...) instead of raw WebElement.click() so action screenshots are captured");
    }

    @Test
    void allViewsHaveUniqueNavHrefsAndRouteMatchers() {

        final Set<String> navHrefs = new HashSet<>();
        for (final View view : View.values()) {
            assertTrue(navHrefs.add(view.navHref()), "Duplicate navHref: " + view.navHref());
            assertFalse(view.displayName().isBlank());
            assertFalse(view.markerText().isBlank());
            assertTrue(view.matchesUrl("http://localhost:8091" + view.routePrefix()),
                    "View " + view + " should match its own route prefix");
            assertEquals(view, View.fromDisplayName(view.displayName()));
            assertNotNull(VisualGrid.forView(view), "Every View must map to a VisualGrid: " + view);
        }
        assertTrue(View.WORKSPACE.matchesUrl("http://localhost:8091/"));
        assertTrue(View.WORKSPACE.matchesUrl("http://localhost:8091/workspace/bot-team"));
        assertTrue(View.ARCHIVE.matchesUrl("http://localhost:8090/archive?agent=alpha-lab/dev"));
        assertTrue(View.STORAGE.matchesUrl("http://localhost:8090/storage"));
        assertTrue(View.PEOPLE.matchesUrl("http://localhost:8090/people"));
        assertFalse(View.MEETING_ROOM.matchesUrl("http://localhost:8091/workspace/bot-team"));
    }

    @Test
    void everyVisualGridAndThemePaletteMatchesOneToOne() throws IOException {

        final Set<String> keys = new HashSet<>();
        final Set<Path> expectedGrids = new HashSet<>();
        for (final VisualGrid grid : VisualGrid.values()) {
            assertFalse(grid.key().isBlank(), "VisualGrid key must not be blank: " + grid);
            assertTrue(keys.add(grid.key()), "Duplicate VisualGrid key: " + grid.key());
            final Path gridFile = GRIDS_DIR.resolve(grid.key() + ".grid");
            expectedGrids.add(gridFile.normalize());
            assertTrue(Files.isRegularFile(gridFile), "Missing grid baseline file: " + gridFile);
            assertTrue(VisualHelper.isGridAvailable(grid.key()), "VisualHelper did not detect grid: " + grid.key());

            final Properties props = loadProperties(gridFile);
            assertFalse(props.isEmpty(), "Grid file must not be empty: " + gridFile);
            assertNotNull(props.getProperty("resolution"), "Missing resolution in " + gridFile);
            assertNotNull(props.getProperty("scale"), "Missing scale in " + gridFile);
            assertNotNull(props.getProperty("colours"), "Missing colours in " + gridFile);
            assertNotNull(props.getProperty("colours.border"), "Missing colours.border in " + gridFile);
            if (null != props.getProperty("colours.amount")) {
                final String ignore = props.getProperty("colours.ignore", "");
                assertTrue(ignore.contains("order"),
                        "Grid file with colours.amount must ignore order (Checklist rule): " + gridFile);
            }
        }

        final List<Path> unexpectedGrids = new ArrayList<>();
        try (final Stream<Path> files = Files.walk(GRIDS_DIR)) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                if (!expectedGrids.contains(file.normalize())) {
                    unexpectedGrids.add(GRIDS_DIR.relativize(file));
                }
            }
        }
        assertEquals(List.of(), unexpectedGrids,
                "Every file under src/main/resources/grids must map 1:1 to a VisualGrid enum constant");

        final Set<Path> expectedThemes = new HashSet<>();
        for (final String themeName : VisualHelper.BUILTIN_THEMES) {
            final Path themeFile = THEMES_DIR.resolve(themeName + ".colours");
            expectedThemes.add(themeFile.normalize());
            assertTrue(Files.isRegularFile(themeFile), "Missing theme palette file: " + themeFile);
            assertTrue(Theme.isDefined(themeName), "framework-grid Theme did not detect palette: " + themeName);
            final Theme theme = Theme.of(themeName);
            assertNotNull(theme, "Failed to load theme: " + themeName);
            assertFalse(theme.colours().isEmpty(), "Theme palette must not be empty: " + themeName);
        }

        final List<Path> unexpectedThemes = new ArrayList<>();
        try (final Stream<Path> files = Files.walk(THEMES_DIR)) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                if (!expectedThemes.contains(file.normalize())) {
                    unexpectedThemes.add(THEMES_DIR.relativize(file));
                }
            }
        }
        assertEquals(List.of(), unexpectedThemes,
                "Every file under src/main/resources/themes must map 1:1 to VisualHelper.BUILTIN_THEMES");
    }

    @Test
    void everyThemedGridResolvesCleanlyAndRegistersInKnownColours() throws IOException {

        final Properties known = loadProperties(KNOWN_COLOURS_FILE);
        final Set<String> knownValues = new HashSet<>();
        for (final String name : known.stringPropertyNames()) {
            knownValues.add(known.getProperty(name).trim());
        }
        assertFalse(knownValues.isEmpty(), "known/colours must not be empty");

        final List<String> unknown = new ArrayList<>();
        for (final String themeName : VisualHelper.BUILTIN_THEMES) {
            final Theme theme = Theme.of(themeName);
            assertNotNull(theme, "Theme should load: " + themeName);
            for (final VisualGrid grid : VisualGrid.values()) {
                final Path gridFile = GRIDS_DIR.resolve(grid.key() + ".grid");
                final Properties props = loadProperties(gridFile);
                final String coloursSpec = props.getProperty("colours", "");
                final Fraction border = parseFraction(props.getProperty("colours.border", "1/10"));
                final ColoursQuotas quotas = new ColoursQuotas(
                        grid.key(), coloursSpec,
                        Limits.of(border, null),
                        Set.of(ColoursIgnore.ORDER), IgnoreHSB.of(), null, true, theme);
                assertFalse(quotas.get().isEmpty(),
                        "Failed to resolve themed colours for grid '" + grid.key() + "' under theme '" + themeName + "'");
                for (final _Quota<?> quota : quotas.get()) {
                    assertNotNull(quota.value(), "Null colour value in " + grid.key() + " (" + themeName + ")");
                    assertTrue(quota.min().doubleValue() >= border.doubleValue() - 1e-9,
                            "Grid '" + grid.key() + "' (" + themeName + ") quota " + quota.symbol()
                                    + " min (" + quota.min().doubleValue() + ") is less than colours.border ("
                                    + border.doubleValue() + ")");
                    final String rgb = String.valueOf(quota.value());
                    if (!knownValues.contains(rgb)) {
                        unknown.add(themeName + "/" + grid.key() + " (" + quota.symbol() + ") -> " + rgb);
                    }
                }
                final double maxSum = quotas.get().stream()
                        .mapToDouble(q -> q.max().doubleValue())
                        .sum();
                assertTrue(maxSum <= 1.100001,
                        "Grid '" + grid.key() + "' (" + themeName + ") is overstretched (maxSum=" + maxSum + " > 1.10)");
                final List<_Quota<?>> resolved = quotas.get();
                final List<_Quota<?>> sorted = quotas.getSorted(true);
                for (int i = 0; i < resolved.size(); i++) {
                    assertEquals(resolved.get(i).value(), sorted.get(i).value(),
                            "Grid '" + grid.key() + "' (" + themeName + ") quota order differs from descending median order at index " + i);
                }
            }
        }
        assertEquals(List.of(), unknown,
                "Every resolved theme colour across all .grid files must be registered in src/main/resources/known/colours");
    }

    @Test
    void viewportHelperResolvesDesktopNarrowRandomAndCustomModes() {

        final var desktop = ViewportHelper.resolveSelection(
                "desktop", 0.5, "390x844,430x932", "1920x1080", 0.0, 0);
        assertEquals(1920, desktop.size().getWidth());
        assertEquals(1080, desktop.size().getHeight());
        assertFalse(desktop.narrow());

        final var narrow = ViewportHelper.resolveSelection(
                "narrow", 0.0, "390x844,430x932", "1920x1080", 0.99, 1);
        assertEquals(430, narrow.size().getWidth());
        assertEquals(932, narrow.size().getHeight());
        assertTrue(narrow.narrow());

        final var randomNarrow = ViewportHelper.resolveSelection(
                "random", 0.35, "390x844,768x1024", "1920x1080", 0.10, 0);
        assertEquals(390, randomNarrow.size().getWidth());
        assertEquals(844, randomNarrow.size().getHeight());
        assertTrue(randomNarrow.narrow());
        assertEquals("random-narrow", randomNarrow.label());

        final var custom = ViewportHelper.resolveSelection(
                "500x900", 0.0, "390x844", "1920x1080", 0.99, 0);
        assertEquals(500, custom.size().getWidth());
        assertEquals(900, custom.size().getHeight());
        assertTrue(custom.narrow());
    }

    @Test
    void visualHelperAndDataValidatorHelpersBehaveDeterministically() {

        assertEquals(VisualHelper.DEFAULT_THEME, VisualHelper.normalizeTheme(null));
        assertEquals(VisualHelper.DEFAULT_THEME, VisualHelper.normalizeTheme("   "));
        assertEquals("terminal-dark", VisualHelper.normalizeTheme(" Terminal-Dark "));
        assertTrue(VisualHelper.isBaselineAvailable("terminal-dark", VisualGrid.WORKSPACE));
        assertFalse(VisualHelper.isBaselineAvailable("unknown-theme", VisualGrid.WORKSPACE));

        assertEquals(12, TeamDataValidator.parseMessageCountPill("12 msgs"));
        assertEquals(1, TeamDataValidator.parseMessageCountPill("1 msg"));
        assertEquals(-1, TeamDataValidator.parseMessageCountPill(""));
        assertEquals("bot-team", TeamDataValidator.extractWorkspaceIdFromUrl("http://localhost:8091/workspace/bot-team"));
        assertEquals("rozkladach", TeamDataValidator.extractWorkspaceIdFromUrl("http://localhost:8091/workspace/rozkladach?q=RO-1"));
        assertEquals("", TeamDataValidator.extractWorkspaceIdFromUrl("http://localhost:8091/meeting"));
    }

    @Test
    void chatScrollValidatorChecksBottomToleranceAndStickinessThreshold() {

        assertTrue(ChatScrollValidator.isAtBottom(500.0, 1000.0, 500.0));
        assertTrue(ChatScrollValidator.isAtBottom(498.0, 1000.0, 500.0));
        assertFalse(ChatScrollValidator.isAtBottom(450.0, 1000.0, 500.0));

        assertTrue(ChatScrollValidator.isScrollablePastThreshold(600.0, 500.0));
        assertFalse(ChatScrollValidator.isScrollablePastThreshold(550.0, 500.0));
        assertFalse(ChatScrollValidator.isScrollablePastThreshold(500.0, 500.0));

        final var pinned = new ChatScrollValidator.ScrollMetrics(500.0, 1000.0, 500.0, "true", false);
        assertTrue(pinned.isStickTrue());
        assertFalse(pinned.isStickFalse());
        assertTrue(pinned.isAtBottom());
        assertTrue(pinned.isScrollablePastThreshold());
        assertEquals(0.0, pinned.distanceFromBottom(), 0.001);

        final var scrolledUp = new ChatScrollValidator.ScrollMetrics(0.0, 1000.0, 500.0, "false", false);
        assertTrue(scrolledUp.isStickFalse());
        assertFalse(scrolledUp.isAtBottom());
        assertEquals(500.0, scrolledUp.distanceFromBottom(), 0.001);
    }

    @Test
    void listFormattingValidatorCatchesTightCommasWithoutFalsePositives() {

        assertFalse(ListFormattingValidator.findTightCommas(
                "You · 21:43:53 · → bot-analytics/dev,bot-team/dev").isEmpty());
        assertFalse(ListFormattingValidator.findTightCommas(
                "Wake addressed agent(s): bot-analytics/dev,bot-team/dev").isEmpty());
        assertFalse(ListFormattingValidator.findTightCommas(
                "../bot-projects,../bot-analytics,../bot-framework").isEmpty());
        assertFalse(ListFormattingValidator.findTightCommas("@cyril,@lana").isEmpty());

        assertEquals(List.of(), ListFormattingValidator.findTightCommas(
                "You · 21:43:53 · → bot-analytics/dev, bot-team/dev"));
        assertEquals(List.of(), ListFormattingValidator.findTightCommas(
                "Wake & notify: @bot-analytics/dev, @bot-team/dev"));
        assertEquals(List.of(), ListFormattingValidator.findTightCommas(
                "Cross-project queue (RO, BA, BT, NODEJS)"));
        assertEquals(List.of(), ListFormattingValidator.findTightCommas(
                "Role Slug (e.g. DEV, QA, PM, HR, ARCHITECT)"));
        assertEquals(List.of(), ListFormattingValidator.findTightCommas(
                "Include Dirs (comma-separated)"));
        assertEquals(List.of(), ListFormattingValidator.findTightCommas("1,234 / 5,678"));
        assertEquals(List.of(), ListFormattingValidator.findTightCommas(null));
        assertEquals(List.of(), ListFormattingValidator.findTightCommas(""));
    }

    @Test
    void navbarBrandMojibakeGuardCatchesIso88591GarbledUtf8() {

        assertTrue(NavbarHealth.hasEncodingMojibake("\u00E2\u009A\u00A1 Bot Team (Dev)"));
        assertTrue(NavbarHealth.hasEncodingMojibake("\u00E2 \u00A1 Bot Team (Dev)"));
        assertTrue(NavbarHealth.hasEncodingMojibake("\uFFFD Bot Team"));
        assertFalse(NavbarHealth.hasEncodingMojibake("\u26A1 Bot Team (Dev)"));
        assertFalse(NavbarHealth.hasEncodingMojibake("Bot Team"));
        assertFalse(NavbarHealth.hasEncodingMojibake(""));
    }

    @Test
    void ambientHelpersAndSandboxSafetyGuardsBehaveDeterministically() {

        final var sandboxHealth = new TeamApiClient.HealthSnapshot(
                "ok", "DEV", "dev", 8090, 3, 6, 0, true, "agy", "gemini-4-neon", false, false,
                false, "", true, 0, 0);
        final var prodHealth = new TeamApiClient.HealthSnapshot(
                "ok", "", "default", 8091, 7, 12, 0, true, "agy", "gemini-4-neon", true, true,
                false, "", true, 0, 0);
        assertTrue(sandboxHealth.isSandbox());
        assertFalse(prodHealth.isSandbox());

        final var salesWs = new TeamApiClient.WorkspaceSummary("sales", "Sales & Proposals", "", List.of());
        final var noneWs = new TeamApiClient.WorkspaceSummary("sales2", "Sales 2", "NONE", List.of());
        final var crossWs = new TeamApiClient.WorkspaceSummary("bot-projects", "Bot Projects", "ALL", List.of());
        final var singleWs = new TeamApiClient.WorkspaceSummary("alpha-lab", "Alpha Lab", "ALPHA", List.of());
        assertTrue(salesWs.isNoJira());
        assertFalse(salesWs.isCrossProjectJira());
        assertTrue(noneWs.isNoJira());
        assertTrue(crossWs.isCrossProjectJira());
        assertFalse(crossWs.isNoJira());
        assertFalse(singleWs.isNoJira());
        assertFalse(singleWs.isCrossProjectJira());

        final var paused = new TeamApiClient.CheckinOverview(false, 45, 180, 360, "low", 1, 0, "piggyback", List.of());
        final var legacyActive = new TeamApiClient.CheckinOverview(true, 30, 120, 300, "low", 1, 0, "", List.of());
        final var piggyback = new TeamApiClient.CheckinOverview(true, 30, 120, 300, "low", 1, 0, "piggyback", List.of());
        final var triage = new TeamApiClient.CheckinOverview(true, 30, 120, 300, "low", 1, 0, "triage", List.of());
        assertEquals("👀 Ambient: off", AmbientCatchUp.expectedPillText(paused));
        assertEquals("👀 Ambient: 30\u2013120m", AmbientCatchUp.expectedPillText(legacyActive));
        assertEquals("👀 Ambient: piggyback", AmbientCatchUp.expectedPillText(piggyback));
        assertEquals("👀 Ambient: triage 30\u2013120m", AmbientCatchUp.expectedPillText(triage));
    }

    @Test
    void federationOpsAndDiagnosticSecretHelpersBehaveDeterministically() throws Exception {

        assertEquals("0 peers", FederationOps.expectedPeersPillText(0));
        assertEquals("1 peer", FederationOps.expectedPeersPillText(1));
        assertEquals("3 peers", FederationOps.expectedPeersPillText(3));

        final ObjectMapper mapper = new ObjectMapper();
        final var clean = mapper.readTree("{\"schema\":\"bot-team-diagnostics-v1\",\"health\":{\"status\":\"ok\",\"port\":8090},\"configStatus\":{\"workspaceCount\":4}}");
        assertEquals(List.of(), TeamApiClient.findForbiddenDiagnosticKeys(clean));

        final var leaky = mapper.readTree("{\"health\":{\"api_key\":\"x\"},\"nested\":[{\"peerSecret\":\"y\",\"memories\":\"z\"}]}");
        final List<String> hits = TeamApiClient.findForbiddenDiagnosticKeys(leaky);
        assertEquals(3, hits.size(), "Expected 3 forbidden diagnostic keys, got: " + hits);
        assertTrue(hits.contains("health.api_key"));
        assertTrue(hits.contains("nested[0].peerSecret"));
        assertTrue(hits.contains("nested[0].memories"));

        final var gitCfg = TeamApiClient.parseGitConfig(mapper.readTree("{\"driftWarningThreshold\":15}"));
        assertEquals(15, gitCfg.driftWarningThreshold());
        final var repoSnap = TeamApiClient.parseAgentRepo(mapper.readTree(
                "{\"exists\":true,\"gitRepo\":true,\"resolvedPath\":\"/tmp/r\",\"branch\":\"main\","
                        + "\"changedFiles\":15,\"modifiedFiles\":7,\"untrackedFiles\":8,"
                        + "\"driftWarningThreshold\":15,\"driftWarning\":true}"));
        assertTrue(repoSnap.exists());
        assertTrue(repoSnap.gitRepo());
        assertEquals(15, repoSnap.changedFiles());
        assertEquals(7, repoSnap.modifiedFiles());
        assertEquals(8, repoSnap.untrackedFiles());
        assertEquals(15, repoSnap.driftWarningThreshold());
        assertTrue(repoSnap.driftWarning());

        final var idleSleep = TeamApiClient.parseAgentSleepiness(mapper.readTree(
                "{\"agentId\":\"alpha-lab/dev\",\"sessionId\":\"s1\",\"score\":12,\"level\":\"FRESH\","
                        + "\"contextScore\":5,\"compactionScore\":0,\"loadScore\":2,\"unconsolidatedScore\":5,\"frictionScore\":0,"
                        + "\"autoSleepEnabled\":false,\"autoSleepThreshold\":80,"
                        + "\"autoSleepTicketSwitchSoftCapTokens\":100000,\"autoSleepGraceSeconds\":5,"
                        + "\"firstTurnAutoSleep\":false,\"pendingAutoSleep\":null}"));
        assertEquals(5, idleSleep.autoSleepGraceSeconds());
        assertFalse(idleSleep.hasPendingAutoSleep());
        assertTrue(idleSleep.hasFirstTurnAutoSleep());
        assertFalse(idleSleep.firstTurnAutoSleep());

        final var pendingSleep = TeamApiClient.parseAgentSleepiness(mapper.readTree(
                "{\"agentId\":\"alpha-lab/dev\",\"sessionId\":\"s1\",\"score\":85,\"level\":\"CRITICAL\","
                        + "\"autoSleepEnabled\":true,\"autoSleepThreshold\":80,\"autoSleepGraceSeconds\":12,"
                        + "\"firstTurnAutoSleep\":true,"
                        + "\"pendingAutoSleep\":{\"sessionId\":\"s1\",\"held\":false,\"remainingMillis\":4200,"
                        + "\"firstTurnAutoSleep\":true,\"willAutoContinue\":true,\"continuationNextStep\":\"Run tests\","
                        + "\"continuationDepth\":0,\"maxAutoContinuations\":2}}"));
        assertEquals(12, pendingSleep.autoSleepGraceSeconds());
        assertTrue(pendingSleep.hasPendingAutoSleep());
        assertTrue(pendingSleep.hasFirstTurnAutoSleep());
        assertTrue(pendingSleep.firstTurnAutoSleep());

        final var bt81Ov = new TeamApiClient.SleepinessOverview(false, 80, 220_000, 100_000, 5, 2, 0, List.of(idleSleep));
        assertTrue(bt81Ov.supportsMaxAutoContinuations());
        assertEquals(2, bt81Ov.maxAutoContinuations());
        final var legacyOv = new TeamApiClient.SleepinessOverview(false, 80, 220_000, 100_000, 5, -1, 0, List.of(idleSleep));
        assertFalse(legacyOv.supportsMaxAutoContinuations());

        final var quotaOv = TeamApiClient.parseQuotaOverview(mapper.readTree(
                "{\"config\":{\"enabled\":true,\"sampleOnRunEnd\":true,\"pollMinutes\":12,\"cooldownSeconds\":15,"
                        + "\"llmCmd\":\"agy\",\"cliSupported\":true,\"sandboxProfile\":false,\"fixtureActive\":true},"
                        + "\"latest\":{\"geminiWeeklyPct\":13,\"gemini5hPct\":16},"
                        + "\"pacing\":{\"worstStatus\":\"SURPLUS\","
                        + "\"geminiWeekly\":{\"actualPct\":13,\"expectedPct\":0.4,\"paceDeltaPct\":12.6,\"status\":\"SURPLUS\",\"willExhaustBeforeReset\":false},"
                        + "\"gemini5h\":{\"actualPct\":16,\"expectedPct\":8.3,\"paceDeltaPct\":7.7,\"status\":\"SURPLUS\",\"willExhaustBeforeReset\":false}},"
                        + "\"lastAttemptError\":null}"));
        assertTrue(quotaOv.config().enabled());
        assertTrue(quotaOv.config().sampleOnRunEnd());
        assertEquals(12, quotaOv.config().pollMinutes());
        assertTrue(quotaOv.hasLatest());
        assertEquals(13, quotaOv.latestWeeklyPct());
        assertEquals(16, quotaOv.latest5hPct());
        assertEquals("SURPLUS", quotaOv.worstStatus());
        assertNotNull(quotaOv.weeklyPacing());
        assertEquals("SURPLUS", TeamApiClient.expectedResetAwareQuotaStatus(quotaOv.weeklyPacing()));
        assertEquals("ok", TeamApiClient.expectedQuotaToneClass("SURPLUS"));
        assertEquals("ok", TeamApiClient.expectedQuotaToneClass("ON_PACE"));
        assertEquals("warn", TeamApiClient.expectedQuotaToneClass("HOT"));
        assertEquals("err", TeamApiClient.expectedQuotaToneClass("CRITICAL"));
        // BT-79 reset- and runway-aware low-remaining classification matrix
        assertEquals("CRITICAL", TeamApiClient.expectedResetAwareQuotaStatus(
                new TeamApiClient.BucketPacingSnapshot(14, 22.7, -8.7, "CRITICAL", false)));
        assertEquals("CRITICAL", TeamApiClient.expectedResetAwareQuotaStatus(
                new TeamApiClient.BucketPacingSnapshot(12, 10.0, 2.0, "CRITICAL", true)));
        assertEquals("CRITICAL", TeamApiClient.expectedResetAwareQuotaStatus(
                new TeamApiClient.BucketPacingSnapshot(0, 0.0, 0.0, "CRITICAL", false)));
        assertEquals("CRITICAL", TeamApiClient.expectedResetAwareQuotaStatus(
                new TeamApiClient.BucketPacingSnapshot(13, null, null, "CRITICAL", false)));
        assertEquals("ON_PACE", TeamApiClient.expectedResetAwareQuotaStatus(
                new TeamApiClient.BucketPacingSnapshot(15, 15.0, 0.0, "ON_PACE", false)));
        assertEquals("ON_PACE", TeamApiClient.expectedResetAwareQuotaStatus(
                new TeamApiClient.BucketPacingSnapshot(16, 20.0, -4.0, "ON_PACE", true)));
        assertEquals("", quotaOv.lastAttemptError());

        final var opProfile = TeamApiClient.parseOperatorProfile(mapper.readTree(
                "{\"name\":\"Operator\",\"title\":\"Founder\",\"instanceName\":\"DEV\","
                        + "\"avatar\":{\"hasAvatar\":true,\"avatarFile\":\"operator.jpg\",\"focusX\":48,\"focusY\":24,\"zoom\":1.75,"
                        + "\"etag\":\"abc123\",\"thumbUrl\":\"/api/v1/avatars/operator?size=thumb&v=abc123\","
                        + "\"fullUrl\":\"/api/v1/avatars/operator?size=full&v=def456\"},"
                        + "\"workspaceCount\":4,\"enabledAgentCount\":6,\"permanentAgentCount\":6,\"ephemeralAgentCount\":0}"));
        assertEquals("Operator", opProfile.name());
        assertEquals("Founder", opProfile.title());
        assertTrue(opProfile.avatar().hasAvatar());
        assertEquals(48, opProfile.avatar().focusX());
        assertEquals(1.75, opProfile.avatar().zoom(), 0.001);

        final var agProfile = TeamApiClient.parseAgentProfile(mapper.readTree(
                "{\"id\":\"alpha-lab/dev\",\"workspaceId\":\"alpha-lab\",\"role\":\"DEV\",\"roleCssClass\":\"dev\","
                        + "\"displayName\":\"Alpha Dev\",\"lifecycle\":\"PERMANENT\",\"enabled\":true,"
                        + "\"bio\":\"Builds stuff\",\"effectiveBio\":\"Builds stuff\",\"memoryLineCount\":42,\"memoryHealth\":\"OK\","
                        + "\"avatar\":{\"hasAvatar\":false,\"avatarFile\":\"\",\"focusX\":50,\"focusY\":26,\"zoom\":1.65}}"));
        assertEquals("alpha-lab/dev", agProfile.id());
        assertEquals("dev", agProfile.roleCssClass());
        assertEquals(42, agProfile.memoryLineCount());
        assertFalse(agProfile.avatar().hasAvatar());
    }

    @Test
    void everyMutatingTeamApiMethodIsSandboxGuarded() throws IOException {

        final String source = Files.readString(
                MAIN_JAVA.resolve("bot/shared/util/TeamApiClient.java"), StandardCharsets.UTF_8);
        final String[] sections = source.split("public static ");
        int checkedMutators = 0;
        for (int i = 1; i < sections.length; i++) {
            final String body = sections[i];
            if (body.contains("postJsonRaw(") || body.contains("postMultipartRaw(") || body.contains("deleteRaw(")) {
                checkedMutators++;
                assertTrue(body.contains("requireSandbox("),
                        "Mutating TeamApiClient method must call requireSandbox(...): "
                                + body.substring(0, Math.min(80, body.length())));
            }
        }
        assertTrue(checkedMutators >= 10,
                "Expected >= 10 sandbox-guarded mutating methods in TeamApiClient, found " + checkedMutators);
    }

    private static Fraction parseFraction(final String raw) {

        final String trimmed = raw.trim();
        final int slash = trimmed.indexOf('/');
        if (slash < 0) {
            return new Fraction(Integer.parseInt(trimmed), 1);
        }
        return new Fraction(
                Integer.parseInt(trimmed.substring(0, slash).trim()),
                Integer.parseInt(trimmed.substring(slash + 1).trim()));
    }

    private static Properties loadProperties(final Path file) throws IOException {

        final Properties props = new Properties();
        props.load(new StringReader(Files.readString(file, StandardCharsets.UTF_8)));
        return props;
    }

    private static List<String> findMatchingLines(final Pattern pattern) throws IOException {

        final List<String> offenders = new ArrayList<>();
        try (final Stream<Path> files = Files.walk(MAIN_JAVA)) {
            for (final Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                final List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    final String line = lines.get(i).trim();
                    if (line.startsWith("//") || line.startsWith("*")) continue;
                    if (pattern.matcher(line).find()) {
                        offenders.add(MAIN_JAVA.relativize(file) + ":" + (i + 1) + " -> " + line);
                    }
                }
            }
        }
        return offenders;
    }

    private static Map<String, String> parseLocatorsFile() throws IOException {

        final Map<String, String> map = new LinkedHashMap<>();
        final Set<String> lowerKeys = new HashSet<>();
        final List<String> lines = Files.readAllLines(LOCATORS_FILE, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            final String raw = lines.get(i).trim();
            if (raw.isEmpty() || raw.startsWith("#")) continue;
            final String[] parts = raw.split("==", 2);
            assertEquals(2, parts.length, "Malformed locator line " + (i + 1) + ": " + raw);
            final String key = parts[0].trim();
            assertFalse(map.containsKey(key), "Duplicate locator key '" + key + "' at line " + (i + 1));
            assertTrue(lowerKeys.add(key.toLowerCase(Locale.ROOT)),
                    "Case-colliding locator key '" + key + "' at line " + (i + 1));
            map.put(key, parts[1].trim());
        }
        return map;
    }
}
