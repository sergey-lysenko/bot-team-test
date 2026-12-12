package bot.tree.workspace;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import bot.shared.util.ViewportHelper;
import org.openqa.selenium.JavascriptExecutor;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;

import static bot.shared.Locators.BRAND_TITLE;
import static bot.shared.Locators.DRAWER_THEME_FOOTER;
import static bot.shared.Locators.NAVBAR_ANALYTICS_LINK;
import static bot.shared.Locators.NAVBAR_BACKOFF_PILL;
import static bot.shared.Locators.NAVBAR_BAR;
import static bot.shared.Locators.NAVBAR_CLI_PILL;
import static bot.shared.Locators.NAVBAR_INSTANCE_BADGE;
import static bot.shared.Locators.NAVBAR_JIRA_PILL;
import static bot.shared.Locators.NAVBAR_METRICS_CPU;
import static bot.shared.Locators.NAVBAR_METRICS_RAM;
import static bot.shared.Locators.NAVBAR_METRICS_WIDGET;
import static bot.shared.Locators.NAVBAR_MOBILE_TOGGLE;
import static bot.shared.Locators.NAVBAR_PAUSE_BUTTON;
import static bot.shared.Locators.NAVBAR_RIGHT;
import static bot.shared.Locators.NAVBAR_RUNNING_PILL;
import static bot.shared.Locators.NAVBAR_SELECT;
import static bot.shared.Locators.NAVBAR_VERSION_BADGE;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies navbar controls, health pills, {@code bot-ui} telemetry/version/instance badges,
 * drawer theme footer, and {@code <html>} theme attributes against {@code GET /api/v1/health}.
 */
@SuppressWarnings("unused")
public class NavbarHealth extends Leaf {

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.HealthSnapshot statusAlias;
    private String brandText = "";
    private String versionText = "";
    private boolean instanceBadgePresent = false;
    private String instanceBadgeText = "";
    private boolean metricsPresent = false;
    private String cpuText = "";
    private String ramText = "";
    private boolean drawerThemeFooterPresent = false;
    private String uiThemeAttr = "";
    private String shellAttr = "";
    private String busyIndicatorAttr = "";
    private int selectCount = 0;
    private String cliText = "";
    private String jiraText = "";
    private String runningText = "";
    private boolean analyticsLinkAbsent = false;
    private boolean pauseBtnPresent = false;
    private String pauseBtnText = "";
    private TeamApiClient.PauseStateSnapshot pauseState;
    private TeamApiClient.BackoffStatusSnapshot backoffStatus;
    private boolean backoffPillDisplayed = false;
    private List<String> navbarOverflows = List.of();
    private boolean narrowViewport = false;
    private boolean mobileToggleVerified = false;

    @Override
    public final void action() throws SafeguardException {

        narrowViewport = ViewportHelper.isNarrow();
        mobileToggleVerified = false;
        ensureNavbarExpanded();

        health = TeamApiClient.fetchHealth();
        statusAlias = TeamApiClient.fetchStatus();
        brandText = find(BRAND_TITLE).getText().trim();
        versionText = UiHelper.isPresentFast(NAVBAR_VERSION_BADGE) ? find(NAVBAR_VERSION_BADGE).getText().trim() : "";
        instanceBadgePresent = UiHelper.isPresentFast(NAVBAR_INSTANCE_BADGE);
        instanceBadgeText = instanceBadgePresent ? find(NAVBAR_INSTANCE_BADGE).getText().trim() : "";
        metricsPresent = UiHelper.isPresentFast(NAVBAR_METRICS_WIDGET)
                && UiHelper.isPresentFast(NAVBAR_METRICS_CPU)
                && UiHelper.isPresentFast(NAVBAR_METRICS_RAM);
        cpuText = UiHelper.isPresentFast(NAVBAR_METRICS_CPU) ? readTextSafe(NAVBAR_METRICS_CPU) : "";
        ramText = UiHelper.isPresentFast(NAVBAR_METRICS_RAM) ? readTextSafe(NAVBAR_METRICS_RAM) : "";
        drawerThemeFooterPresent = UiHelper.isPresentFast(DRAWER_THEME_FOOTER);
        uiThemeAttr = readHtmlAttribute("data-ui-theme");
        shellAttr = readHtmlAttribute("data-shell");
        busyIndicatorAttr = readHtmlAttribute("data-busy-indicator");
        selectCount = findAll(NAVBAR_SELECT, Duration.ZERO).size();
        cliText = find(NAVBAR_CLI_PILL).getText().trim();
        jiraText = find(NAVBAR_JIRA_PILL).getText().trim();
        runningText = find(NAVBAR_RUNNING_PILL).getText().trim();
        analyticsLinkAbsent = !UiHelper.isPresentFast(NAVBAR_ANALYTICS_LINK);
        pauseBtnPresent = UiHelper.isPresentFast(NAVBAR_PAUSE_BUTTON);
        pauseBtnText = pauseBtnPresent ? readTextSafe(NAVBAR_PAUSE_BUTTON) : "";
        pauseState = TeamApiClient.fetchSystemPause();
        backoffStatus = TeamApiClient.fetchBackoffStatus();
        backoffPillDisplayed = UiHelper.isDisplayedFast(NAVBAR_BACKOFF_PILL);
        navbarOverflows = findNavbarRightEdgeOverflows();

        if (narrowViewport) {
            final boolean toggleVisible = UiHelper.isDisplayedFast(NAVBAR_MOBILE_TOGGLE);
            final int heightBefore = readNavbarHeight();
            if (toggleVisible) {
                UiHelper.clickVisible(this, NAVBAR_MOBILE_TOGGLE);
                UiHelper.waitUntil(this, Duration.ofSeconds(5), "Mobile navbar controls to collapse",
                        () -> "false".equals(find(NAVBAR_MOBILE_TOGGLE).getAttribute("aria-expanded"))
                                && !UiHelper.isDisplayedFast(NAVBAR_RIGHT));
                final int heightCollapsed = readNavbarHeight();
                final String storedCollapsed = readLocalStorage("bot_team_nav_compact");

                UiHelper.clickVisible(this, NAVBAR_MOBILE_TOGGLE);
                UiHelper.waitUntil(this, Duration.ofSeconds(5), "Mobile navbar controls to re-expand",
                        () -> "true".equals(find(NAVBAR_MOBILE_TOGGLE).getAttribute("aria-expanded"))
                                && UiHelper.isDisplayedFast(NAVBAR_RIGHT));
                final String storedExpanded = readLocalStorage("bot_team_nav_compact");
                mobileToggleVerified = heightCollapsed > 0 && heightCollapsed < heightBefore
                        && "1".equals(storedCollapsed)
                        && "0".equals(storedExpanded);
            }
        } else {
            mobileToggleVerified = !UiHelper.isDisplayedFast(NAVBAR_MOBILE_TOGGLE);
        }
    }

    @Override
    public final void finals() {

        ensureNavbarExpanded();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(BRAND_TITLE) && UiHelper.isPresentFast(NAVBAR_CLI_PILL);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(brandText.contains("Bot Team"), "Unexpected navbar brand text: " + brandText);
        assertTrue(null != statusAlias && "ok".equals(statusAlias.status()),
                "BT-25 GET /api/v1/status alias did not return status='ok': " + statusAlias);
        assertEquals(health.instanceName(), statusAlias.instanceName(),
                "BT-25 /api/v1/status instanceName disagrees with /api/v1/health");
        assertEquals(health.seedProfile(), statusAlias.seedProfile(),
                "BT-25 /api/v1/status seedProfile disagrees with /api/v1/health");
        assertEquals(health.port(), statusAlias.port(),
                "BT-25 /api/v1/status port disagrees with /api/v1/health");
        assertEquals(health.workspaces(), statusAlias.workspaces(),
                "BT-25 /api/v1/status workspaces count disagrees with /api/v1/health");
        assertEquals(health.agents(), statusAlias.agents(),
                "BT-25 /api/v1/status agents count disagrees with /api/v1/health");
        assertEquals(health.llmCmd(), statusAlias.llmCmd(),
                "BT-25 /api/v1/status llmCmd disagrees with /api/v1/health");
        assertEquals(health.jiraEnabled(), statusAlias.jiraEnabled(),
                "BT-25 /api/v1/status jiraEnabled disagrees with /api/v1/health");
        assertEquals(health.jiraConfigured(), statusAlias.jiraConfigured(),
                "BT-25 /api/v1/status jiraConfigured disagrees with /api/v1/health");
        assertTrue(!hasEncodingMojibake(brandText),
                "Navbar brand contains UTF-8/ISO-8859-1 mojibake: '" + brandText + "'");
        assertTrue(versionText.startsWith("v") && versionText.length() > 1,
                "Expected app-version-badge starting with 'v', got: '" + versionText + "'");
        if (null != health.instanceName() && !health.instanceName().isBlank()) {
            assertTrue(instanceBadgePresent, "Expected instance-badge for instanceName='" + health.instanceName() + "'");
            assertEquals(health.instanceName(), instanceBadgeText, "Instance badge disagrees with /api/v1/health");
        }
        assertTrue(metricsPresent, "SystemMetricsWidget (CPU/RAM) missing from navbar");
        assertTrue(cpuText.startsWith("CPU "), "Unexpected CPU telemetry text: '" + cpuText + "'");
        assertTrue(ramText.startsWith("RAM "), "Unexpected RAM telemetry text: '" + ramText + "'");
        assertTrue(drawerThemeFooterPresent, "Drawer theme switcher footer (.bt-drawer-footer) missing");
        assertTrue(!uiThemeAttr.isBlank(), "Expected non-blank data-ui-theme attribute on <html>");
        assertTrue(!shellAttr.isBlank(), "Expected non-blank data-shell attribute on <html>");
        assertTrue(!busyIndicatorAttr.isBlank(), "Expected non-blank data-busy-indicator attribute on <html>");
        assertEquals(3, selectCount, "Expected 3 navbar selects (model, effort, mode)");
        assertTrue(cliText.contains(health.llmCmd()),
                "CLI pill '" + cliText + "' does not match /api/v1/health llmCmd '" + health.llmCmd() + "'");
        final String expectedJira = health.jiraConfigured() ? "Jira: ok" : "Jira: unconfigured";
        assertEquals(expectedJira, jiraText, "Jira navbar pill mismatch against /api/v1/health");
        assertTrue("Idle".equals(runningText) || runningText.startsWith("Running:"),
                "Unexpected running pill text: " + runningText);
        assertTrue(analyticsLinkAbsent,
                "BT-40 regression: Analytics navbar link must be removed");
        assertTrue(pauseBtnPresent,
                "BT-41 navbar global pause button (navbar-pause-btn) missing");
        assertEquals(health.paused(), statusAlias.paused(),
                "BT-41 /api/v1/status paused flag disagrees with /api/v1/health");
        assertEquals(health.paused(), pauseState.paused(),
                "BT-41 GET /api/v1/system/pause disagrees with /api/v1/health");
        final String expectedPauseText = health.paused() ? "▶ Resume All" : "⏸ Pause All";
        assertTrue(pauseBtnText.startsWith(expectedPauseText),
                "BT-41 navbar-pause-btn label disagrees with /api/v1/system/pause: expected prefix '"
                        + expectedPauseText + "', got '" + pauseBtnText + "'");
        assertEquals(backoffStatus.config().enabled(), health.errorBackoffEnabled(),
                "BT-42 /api/v1/health errorBackoff.enabled disagrees with /api/v1/system/backoff");
        assertEquals(backoffStatus.fleetConsecutiveErrors(), health.fleetConsecutiveErrors(),
                "BT-42 /api/v1/health fleetConsecutiveErrors disagrees with /api/v1/system/backoff");
        if (backoffStatus.fleetConsecutiveErrors() == 0 && backoffStatus.pendingRetryCount() == 0) {
            assertTrue(!backoffPillDisplayed,
                    "BT-42 navbar-backoff-pill should stay hidden when consecutive errors & pending retries are 0");
        }
        assertTrue(navbarOverflows.isEmpty(),
                "BT-12 regression: navbar controls clip past viewport right edge: " + navbarOverflows);
        if (narrowViewport) {
            assertTrue(mobileToggleVerified,
                    "BT-12 mobile navbar collapse toggle (navbar-mobile-toggle) did not shrink navbar & persist state cleanly");
        } else {
            assertTrue(mobileToggleVerified,
                    "Mobile navbar collapse toggle (navbar-mobile-toggle) should remain hidden on desktop viewports");
        }
        return true;
    }

    private void ensureNavbarExpanded() {

        if (UiHelper.isDisplayedFast(NAVBAR_MOBILE_TOGGLE)
                && "false".equals(find(NAVBAR_MOBILE_TOGGLE).getAttribute("aria-expanded"))) {
            UiHelper.clickVisible(this, NAVBAR_MOBILE_TOGGLE);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Mobile navbar to restore expanded state",
                    () -> "true".equals(find(NAVBAR_MOBILE_TOGGLE).getAttribute("aria-expanded"))
                            && UiHelper.isDisplayedFast(NAVBAR_RIGHT));
        }
    }

    private static int readNavbarHeight() {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object h = js.executeScript(
                    "const al = document.querySelector('vaadin-app-layout');"
                            + "const part = al && al.shadowRoot && al.shadowRoot.querySelector('[part=\"navbar\"]');"
                            + "return part ? Math.round(part.getBoundingClientRect().height) : -1;");
            return h instanceof final Number n ? n.intValue() : -1;
        }
        return -1;
    }

    private static String readLocalStorage(final String key) {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object val = js.executeScript("return window.localStorage.getItem(arguments[0]) || '';", key);
            return val instanceof final String s ? s : "";
        }
        return "";
    }

    @SuppressWarnings("unchecked")
    private static List<String> findNavbarRightEdgeOverflows() {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object raw = js.executeScript(
                    "const vw = window.innerWidth || 0;"
                            + "const bar = document.querySelector('.bt-navbar-bar');"
                            + "if (!bar || vw <= 0) return [];"
                            + "const out = [];"
                            + "for (const el of bar.querySelectorAll('vaadin-select, .bt-pill, [data-testid=\"system-metrics-badge\"], [data-testid=\"navbar-mobile-toggle\"], [data-testid=\"navbar-pause-btn\"], [data-testid=\"navbar-backoff-pill\"], .bt-brand')) {"
                            + "  const r = el.getBoundingClientRect();"
                            + "  if (r.width > 0 && r.height > 0 && r.right > vw + 1) {"
                            + "    out.push(el.tagName + '(' + (el.textContent || '').trim().slice(0, 20) + '): right=' + Math.round(r.right) + '>vw=' + vw);"
                            + "  }"
                            + "}"
                            + "return out;");
            if (raw instanceof final List<?> list) {
                return list.stream().map(String::valueOf).toList();
            }
        }
        return List.of();
    }

    public static boolean hasEncodingMojibake(final String text) {

        if (null == text || text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            if (c == '\uFFFD' || (c >= '\u0080' && c <= '\u009F')) {
                return true;
            }
            if ((c == '\u00E2' || c == '\u00C3') && i + 1 < text.length()) {
                final char next = text.charAt(i + 1);
                if (next == ' ' || next == '\u00A0' || (next >= '\u0080' && next <= '\u00BF')) {
                    return true;
                }
            }
        }
        return false;
    }

    private String readTextSafe(final String locator) {

        final var el = find(locator);
        final String visible = el.getText();
        if (null != visible && !visible.isBlank()) {
            return visible.trim();
        }
        final String raw = el.getDomProperty("textContent");
        return null == raw ? "" : raw.trim();
    }

    private static String readHtmlAttribute(final String attrName) {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object val = js.executeScript("return document.documentElement.getAttribute(arguments[0]);", attrName);
            return val instanceof final String s ? s.trim() : "";
        }
        return "";
    }
}
