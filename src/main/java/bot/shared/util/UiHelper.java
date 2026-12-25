package bot.shared.util;

import bot.shared.View;
import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.SearchContext;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.Core;
import works.lysenko.util.func.ui.Descriptors;

import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static bot.shared.Locators.APP_LAYOUT;
import static bot.shared.Locators.BRAND_TITLE;
import static bot.shared.Locators.DRAWER_NAV_BY_HREF;
import static bot.shared.Locators.DRAWER_OPENED;
import static bot.shared.Locators.DRAWER_TOGGLE;
import static bot.shared.Locators.DRAWER_WORKSPACE_LINK;
import static bot.shared.Locators.JIRA_COLUMN_TITLE;
import static bot.shared.Locators.MEETING_HEADER;
import static bot.shared.Locators.OPENED_DIALOG;
import static bot.shared.Locators.OPENED_OVERLAY;
import static bot.shared.Locators.PAGE_HEADER_TITLE;
import static bot.shared.Locators.SECTION_HEADING_EXACT;
import static works.lysenko.util.func.core.Assertions.assertTrue;
import static works.lysenko.util.func.ui.Descriptors.fill;

/**
 * Deterministic UI interaction and drawer-aware navigation helpers for Bot Team.
 * Synchronizes exclusively on Vaadin Flow idle and explicit {@code WebDriverWait} postconditions — never {@code sleep()}.
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record UiHelper() {

    private static final Duration WAIT_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration SHORT_TIMEOUT = Duration.ofSeconds(3);

    public static String baseUrl() {

        final String raw = null != Base.parameters ? Base.parameters.getDomain() : "";
        if (null == raw || raw.isBlank()) {
            return "http://localhost:8091";
        }
        final String trimmed = raw.trim().replaceAll("/+$", "");
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return "http://" + trimmed;
    }

    public static void clearInput(final Core scenario, final WebElement input) {

        final String current = scenario.readInput(input);
        if (null != current && !current.isEmpty()) {
            final int count = current.length() + 2;
            input.sendKeys(Keys.BACK_SPACE.toString().repeat(count) + Keys.DELETE.toString().repeat(count));
        }
    }

    public static void clickVisible(final Core scenario, final String locator) {

        RuntimeException lastError = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                final WebElement el = findRaw(scenario, locator);
                scrollIntoView(el);
                scenario.clickOn(el);
                return;
            } catch (final ElementClickInterceptedException | StaleElementReferenceException e) {
                lastError = e;
                waitForIdle(scenario);
            }
        }
        throw lastError;
    }

    public static void clickElement(final Core scenario, final WebElement element) {

        scrollIntoView(element);
        scenario.clickOn(element);
    }

    public static void closeOverlayDrawerIfOpen(final Core scenario) {

        if (!isOverlayDrawerOpen()) {
            return;
        }
        // In Vaadin AppLayout overlay mode the open drawer covers <vaadin-drawer-toggle>,
        // so dismiss via ESC first (and fall back to safe backdrop / toggle click only if still open).
        scenario.sendKeys(Keys.ESCAPE);
        try {
            waitUntil(scenario, SHORT_TIMEOUT, () -> !isOverlayDrawerOpen());
            return;
        } catch (final TimeoutException ignored) {
            // Fall back to drawer toggle if ESC was consumed by another focusable element
        }
        if (isOverlayDrawerOpen() && isDisplayedFast(DRAWER_TOGGLE)) {
            try {
                scenario.clickOn(DRAWER_TOGGLE);
                waitUntil(scenario, SHORT_TIMEOUT, () -> !isOverlayDrawerOpen());
            } catch (final ElementClickInterceptedException | TimeoutException ignored) {
                // Non-overlay drawer remains open intentionally on desktop or covered by overlay
            }
        }
    }

    public static String currentUrl() {

        return null != Base.exec && null != Base.exec.wd() ? Base.exec.wd().getCurrentUrl() : "";
    }

    public static String descriptor(final String templateKey, final String value) {

        final String key = templateKey + " '" + value + "'";
        Descriptors.put(key, fill(templateKey, value));
        return key;
    }

    public static void dismissOverlays(final Core scenario) {

        for (int attempt = 0; attempt < 4; attempt++) {
            if (!hasOpenedOverlay()) return;
            scenario.sendKeys(Keys.ESCAPE);
            try {
                waitUntil(scenario, Duration.ofSeconds(1), () -> !hasOpenedOverlay());
                return;
            } catch (final TimeoutException ignored) {
                // Retry ESC for nested overlays
            }
        }
        assertTrue(!hasOpenedOverlay(), "Opened overlay remained visible after dismissal attempts");
    }

    public static void ensureAppOpen(final Core scenario) {

        if (!isPresentFast(APP_LAYOUT) || !isDisplayedFast(BRAND_TITLE)) {
            scenario.open(baseUrl());
            waitUntil(scenario, "Bot Team AppLayout and brand title to load",
                    () -> isPresentFast(APP_LAYOUT) && isDisplayedFast(BRAND_TITLE));
            waitForIdle(scenario);
        }
    }

    public static void ensureDrawerOpen(final Core scenario) {

        if (isPresentFast(DRAWER_OPENED)) {
            return;
        }
        waitUntil(scenario, "Drawer toggle to become visible", () -> isDisplayedFast(DRAWER_TOGGLE));
        scenario.clickOn(DRAWER_TOGGLE);
        waitUntil(scenario, "Navigation drawer to open", () -> isPresentFast(DRAWER_OPENED));
        waitForIdle(scenario);
    }

    public static List<WebElement> findFast(final SearchContext context, final By selector) {

        return withZeroImplicitWait(() -> context.findElements(selector));
    }

    public static WebElement findRaw(final Core scenario, final String locator) {

        final List<WebElement> els = scenario.findAll(locator, Duration.ZERO);
        if (!els.isEmpty()) {
            return els.get(0);
        }
        return scenario.find(locator);
    }

    public static boolean hasOpenedDialog() {

        if (null == Base.exec || null == Base.exec.wd()) return false;
        return !findFast(Base.exec.wd(), By.xpath(Descriptors.get(OPENED_DIALOG))).isEmpty();
    }

    public static boolean hasOpenedOverlay() {

        if (null == Base.exec || null == Base.exec.wd()) return false;
        return !findFast(Base.exec.wd(), By.xpath(Descriptors.get(OPENED_OVERLAY))).isEmpty();
    }

    public static boolean isDisplayedFast(final String locator) {

        if (null == Base.exec || null == Base.exec.wd()) return false;
        final List<WebElement> els = findFast(Base.exec.wd(), By.xpath(Descriptors.get(locator)));
        for (final WebElement el : els) {
            if (isDisplayedSafe(el)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPresentFast(final String locator) {

        if (null == Base.exec || null == Base.exec.wd()) return false;
        return !findFast(Base.exec.wd(), By.xpath(Descriptors.get(locator))).isEmpty();
    }

    public static boolean isWithinViewport(final WebElement element) {

        if (null == element) return false;
        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object visible = js.executeScript(
                    "const r = arguments[0].getBoundingClientRect();"
                            + "const vh = window.innerHeight || document.documentElement.clientHeight;"
                            + "const vw = window.innerWidth || document.documentElement.clientWidth;"
                            + "if (r.width <= 0 || r.height <= 0) return false;"
                            + "return r.top >= 0 && r.left >= 0 && r.bottom <= vh - 4 && r.right <= vw - 4;",
                    element);
            return Boolean.TRUE.equals(visible);
        }
        return true;
    }

    public static void navigate(final Core scenario, final View view) {

        ensureAppOpen(scenario);
        dismissOverlays(scenario);
        final String markerLoc = markerLocatorFor(view);
        if (view.matchesUrl(currentUrl()) && isPresentFast(markerLoc)) {
            closeOverlayDrawerIfOpen(scenario);
            waitForIdle(scenario);
            return;
        }

        final String linkLocator = (view == View.WORKSPACE)
                ? DRAWER_WORKSPACE_LINK
                : descriptor(DRAWER_NAV_BY_HREF, view.navHref());
        clickDrawerAndWait(scenario, linkLocator,
                "Drawer link for " + view.displayName() + " to become visible",
                "Route and marker for " + view.displayName(),
                () -> view.matchesUrl(currentUrl()) && isPresentFast(markerLoc));
        if (ViewportHelper.isNarrow()) {
            waitUntil(scenario, SHORT_TIMEOUT, "Overlay drawer to auto-close after navigation",
                    () -> !isOverlayDrawerOpen());
        }
        closeOverlayDrawerIfOpen(scenario);
        waitForIdle(scenario);
    }

    public static void navigateToWorkspace(final Core scenario, final String workspaceId) {

        ensureAppOpen(scenario);
        dismissOverlays(scenario);
        if (null != workspaceId
                && workspaceId.equals(TeamDataValidator.extractWorkspaceIdFromUrl(currentUrl()))
                && isDisplayedFast(JIRA_COLUMN_TITLE)) {
            closeOverlayDrawerIfOpen(scenario);
            waitForIdle(scenario);
            return;
        }
        final String href = "workspace/" + workspaceId;
        final String linkLoc = descriptor(DRAWER_NAV_BY_HREF, href);
        clickDrawerAndWait(scenario, linkLoc,
                "Drawer link for workspace '" + workspaceId + "'",
                "Workspace '" + workspaceId + "' to load",
                () -> null != workspaceId
                        && workspaceId.equals(TeamDataValidator.extractWorkspaceIdFromUrl(currentUrl()))
                        && isDisplayedFast(JIRA_COLUMN_TITLE));
        if (ViewportHelper.isNarrow()) {
            waitUntil(scenario, SHORT_TIMEOUT, "Overlay drawer to auto-close after workspace navigation",
                    () -> !isOverlayDrawerOpen());
        }
        closeOverlayDrawerIfOpen(scenario);
        waitForIdle(scenario);
    }

    private static void clickDrawerAndWait(
            final Core scenario,
            final String linkLocator,
            final String linkReadyDescription,
            final String arrivedDescription,
            final BooleanSupplier arrived) {

        for (int attempt = 0; attempt < 2; attempt++) {
            waitForIdle(scenario);
            ensureDrawerOpen(scenario);
            waitUntil(scenario, linkReadyDescription, () -> isDisplayedFast(linkLocator));
            clickVisible(scenario, linkLocator);
            try {
                waitUntil(scenario, attempt == 0 ? SHORT_TIMEOUT : WAIT_TIMEOUT, arrivedDescription, arrived);
                return;
            } catch (final TimeoutException e) {
                if (attempt == 1) {
                    throw e;
                }
                // Guard against @Push MainLayout.rebuildDrawerNav() detaching the anchor mid-click
                waitForIdle(scenario);
            }
        }
    }

    public static void scrollIntoView(final WebElement element) {

        if (null != element && null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            js.executeScript("arguments[0].scrollIntoView({block: 'center', inline: 'nearest'});", element);
        }
    }

    public static void assertNoHorizontalOverflow(final String context) {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return;
        }
        final Object raw = js.executeScript(
                "return [document.documentElement.scrollWidth || 0, window.innerWidth || 0];");
        if (raw instanceof final List<?> list && list.size() >= 2
                && list.get(0) instanceof final Number sw
                && list.get(1) instanceof final Number vw
                && vw.intValue() > 0) {
            assertTrue(sw.intValue() <= vw.intValue() + 1,
                    "Horizontal overflow detected on " + context + " (scrollWidth=" + sw.intValue()
                            + " > innerWidth=" + vw.intValue() + ")");
        }
    }

    public static void assertOpenedDialogWithinViewport(final String label) {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return;
        }
        final Object raw = js.executeScript(
                "const ov = document.querySelector('vaadin-dialog-overlay[opened]');"
                        + "const part = ov && ov.shadowRoot && ov.shadowRoot.querySelector('[part=\"overlay\"]');"
                        + "if (!part) return null;"
                        + "const r = part.getBoundingClientRect();"
                        + "return [Math.round(r.left), Math.round(r.right), Math.round(r.top), Math.round(r.bottom), "
                        + "window.innerWidth || 0, window.innerHeight || 0];");
        if (raw instanceof final List<?> list && list.size() >= 6) {
            final int left = ((Number) list.get(0)).intValue();
            final int right = ((Number) list.get(1)).intValue();
            final int top = ((Number) list.get(2)).intValue();
            final int bottom = ((Number) list.get(3)).intValue();
            final int vw = ((Number) list.get(4)).intValue();
            final int vh = ((Number) list.get(5)).intValue();
            assertTrue(left >= -1 && right <= vw + 2 && top >= -1 && bottom <= vh + 2,
                    label + " overflows viewport bounds: rect=[" + left + ".." + right + ", " + top + ".." + bottom
                            + "] vs viewport=" + vw + "x" + vh);
        }
    }

    public static int readStatsGridColumnCount() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return -1;
        }
        final Object raw = js.executeScript(
                "const g = document.querySelector('.dashboard-stats-grid');"
                        + "if (!g) return -1;"
                        + "const cols = getComputedStyle(g).gridTemplateColumns;"
                        + "return cols ? cols.trim().split(/\\s+/).length : -1;");
        return raw instanceof final Number n ? n.intValue() : -1;
    }

    public static void verify(final Core scenario, final View view) {

        assertTrue(isDisplayedFast(BRAND_TITLE), "Bot Team brand title missing on " + view.displayName());
        final String markerLoc = markerLocatorFor(view);
        assertTrue(isPresentFast(markerLoc),
                "Primary marker missing for " + view.displayName() + " (expected: " + view.markerText() + ")");
        final String url = currentUrl();
        assertTrue(view.matchesUrl(url),
                "Route mismatch for " + view.displayName() + " (actual URL: " + url + ")");
        assertNoHorizontalOverflow(view.displayName());
        VisualHelper.verifyView(scenario, view);
    }

    public static void waitForIdle(final Core scenario) {

        waitUntil(scenario, WAIT_TIMEOUT, "Page and Vaadin client to become idle", UiHelper::isPageAndVaadinIdle);
    }

    public static boolean waitForPresence(final Core scenario, final String locator) {

        scenario.waitForVisibilityOf(locator, WAIT_TIMEOUT);
        return true;
    }

    public static void waitUntil(final Core scenario, final BooleanSupplier condition) {

        waitUntil(scenario, WAIT_TIMEOUT, null, condition);
    }

    public static void waitUntil(final Core scenario, final String description, final BooleanSupplier condition) {

        waitUntil(scenario, WAIT_TIMEOUT, description, condition);
    }

    public static void waitUntil(final Core scenario, final Duration timeout, final BooleanSupplier condition) {

        waitUntil(scenario, timeout, null, condition);
    }

    public static void waitUntil(
            final Core scenario, final Duration timeout, final String description, final BooleanSupplier condition) {

        if (null == Base.exec || null == Base.exec.wd()) {
            return;
        }
        final var wait = Base.exec.wdw(timeout);
        if (null != description && !description.isBlank()) {
            wait.withMessage(description);
        }
        wait.until(driver -> withZeroImplicitWait(() -> {
            try {
                return condition.getAsBoolean();
            } catch (final StaleElementReferenceException | NoSuchElementException e) {
                return false;
            }
        }));
    }

    public static <T> T withZeroImplicitWait(final Supplier<T> action) {

        if (null == Base.exec || null == Base.exec.wd()) {
            return action.get();
        }
        final Duration defIwait = Base.exec.wd().manage().timeouts().getImplicitWaitTimeout();
        final boolean changed = !Duration.ZERO.equals(defIwait);
        if (changed) {
            Base.exec.wd().manage().timeouts().implicitlyWait(Duration.ZERO);
        }
        try {
            return action.get();
        } finally {
            if (changed) {
                Base.exec.wd().manage().timeouts().implicitlyWait(defIwait);
            }
        }
    }

    private static String markerLocatorFor(final View view) {

        return switch (view) {
            case WORKSPACE -> JIRA_COLUMN_TITLE;
            case MEETING_ROOM -> MEETING_HEADER;
            case RUNS, ARCHIVE, STORAGE, PEOPLE -> descriptor(PAGE_HEADER_TITLE, view.markerText());
            case TEAM_ADMIN, SETTINGS -> descriptor(SECTION_HEADING_EXACT, view.markerText());
        };
    }

    private static boolean isOverlayDrawerOpen() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return false;
        }
        final Object open = js.executeScript(
                "const layout = document.querySelector('vaadin-app-layout');"
                        + "return !!(layout && layout.hasAttribute('drawer-opened') && layout.hasAttribute('overlay'));");
        return Boolean.TRUE.equals(open);
    }

    private static boolean isDisplayedSafe(final WebElement element) {

        try {
            return element.isDisplayed();
        } catch (final StaleElementReferenceException e) {
            return false;
        }
    }

    private static boolean isPageAndVaadinIdle() {

        if (null == Base.exec || null == Base.exec.wd()) return true;
        final WebDriver wd = Base.exec.wd();
        if (wd instanceof final JavascriptExecutor js) {
            final Object idle = js.executeScript(
                    "if (document.readyState !== 'complete') return false;"
                            + "if (document.querySelector('[data-testid=\"busy-overlay\"]:not([hidden])')) return false;"
                            + "const c = window.Vaadin && window.Vaadin.Flow && window.Vaadin.Flow.clients;"
                            + "if (!c) return true;"
                            + "return Object.values(c).every(cl => !cl.isActive || !cl.isActive());");
            return Boolean.TRUE.equals(idle);
        }
        return true;
    }
}
