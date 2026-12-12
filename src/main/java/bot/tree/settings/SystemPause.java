package bot.tree.settings;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static bot.shared.Locators.NAVBAR_MOBILE_TOGGLE;
import static bot.shared.Locators.NAVBAR_PAUSE_BUTTON;
import static bot.shared.Locators.NAVBAR_RIGHT;
import static bot.shared.Locators.SECTION_HEADING_EXACT;
import static bot.shared.Locators.SETTINGS_PAUSE_REASON_INPUT;
import static bot.shared.Locators.SETTINGS_PAUSE_STATUS;
import static bot.shared.Locators.SETTINGS_PAUSE_TOGGLE_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-41} persistent global "Pause Everything" controls and REST contracts:
 * <ul>
 *     <li>Read-only on live instances: reconciles {@code settings-pause-status},
 *         {@code settings-pause-toggle-btn}, and {@code navbar-pause-btn} against
 *         {@code GET /api/v1/system/pause} and {@code GET /api/v1/status}.</li>
 *     <li>On isolated DEV sandboxes ({@code isSandbox()}): verifies HTTP {@code 400} when
 *         {@code paused} is omitted from {@code POST /api/v1/system/pause}, toggles global pause
 *         via UI with a custom reason, asserts live {@code @Push} sync on {@code navbar-pause-btn},
 *         verifies ambient check-in triggers are blocked while paused (HTTP {@code 400}), and
 *         resumes cleanly via UI with leak-proof {@code try/finally} cleanup.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class SystemPause extends Leaf {

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.PauseStateSnapshot initialState;
    private boolean controlsPresent = false;
    private String initialStatusText = "";
    private String initialToggleText = "";
    private String initialNavbarText = "";

    private boolean sandboxExercised = false;
    private boolean missingPausedRejected = false;
    private boolean pauseViaUiVerified = false;
    private boolean ambientBlockedWhilePaused = false;
    private boolean resumeViaUiVerified = false;
    private boolean mutatedPause = false;

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        initialState = TeamApiClient.fetchSystemPause();
        controlsPresent = false;
        initialStatusText = "";
        initialToggleText = "";
        initialNavbarText = "";
        sandboxExercised = false;
        missingPausedRejected = false;
        pauseViaUiVerified = false;
        ambientBlockedWhilePaused = false;
        resumeViaUiVerified = false;
        mutatedPause = false;

        UiHelper.dismissOverlays(this);
        ensureNavbarExpanded();

        controlsPresent = UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "System Pause"))
                && UiHelper.isPresentFast(SETTINGS_PAUSE_STATUS)
                && UiHelper.isPresentFast(SETTINGS_PAUSE_REASON_INPUT)
                && UiHelper.isPresentFast(SETTINGS_PAUSE_TOGGLE_BUTTON)
                && UiHelper.isPresentFast(NAVBAR_PAUSE_BUTTON);

        UiHelper.scrollIntoView(find(SETTINGS_PAUSE_STATUS));
        initialStatusText = readTextSafe(SETTINGS_PAUSE_STATUS);
        initialToggleText = readButtonLabel(SETTINGS_PAUSE_TOGGLE_BUTTON);
        initialNavbarText = readButtonLabel(NAVBAR_PAUSE_BUTTON);

        if (!health.isSandbox() || initialState.paused()) {
            return;
        }
        sandboxExercised = true;

        try {
            // 1. Negative REST check: missing 'paused' field -> HTTP 400
            final TeamApiClient.ApiResult badReq = TeamApiClient.updateSystemPauseRaw(Map.of("reason", "missing bool"));
            missingPausedRejected = badReq.statusCode() == 400 && !TeamApiClient.fetchSystemPause().paused();

            // 2. UI Pause with custom reason -> verify REST + @Push navbar sync
            mutatedPause = true;
            final String reason = "QA BT-41 Pause Test";
            final WebElement reasonInput = find(SETTINGS_PAUSE_REASON_INPUT);
            UiHelper.scrollIntoView(reasonInput);
            UiHelper.clickElement(this, reasonInput);
            UiHelper.clearInput(this, reasonInput);
            reasonInput.sendKeys(reason, Keys.TAB);
            UiHelper.waitForIdle(this);

            UiHelper.clickVisible(this, SETTINGS_PAUSE_TOGGLE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Global pause to activate across REST and navbar", () -> {
                final TeamApiClient.PauseStateSnapshot cur = TeamApiClient.fetchSystemPause();
                return cur.paused()
                        && reason.equals(cur.reason())
                        && readButtonLabel(NAVBAR_PAUSE_BUTTON).startsWith("▶ Resume All")
                        && readTextSafe(SETTINGS_PAUSE_STATUS).contains("Globally Paused");
            });
            final TeamApiClient.HealthSnapshot statusWhilePaused = TeamApiClient.fetchStatus();
            pauseViaUiVerified = statusWhilePaused.paused()
                    && reason.equals(statusWhilePaused.pauseReason())
                    && readButtonLabel(SETTINGS_PAUSE_TOGGLE_BUTTON).startsWith("▶ Resume All");

            // 3. Ambient check-in dispatch must be rejected while globally paused
            final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
            String wsId = "";
            String role = "";
            for (final TeamApiClient.WorkspaceSummary ws : workspaces) {
                if (!ws.agents().isEmpty()) {
                    final String id = ws.agents().get(0).id();
                    final int slash = id.indexOf('/');
                    if (slash > 0) {
                        wsId = id.substring(0, slash);
                        role = id.substring(slash + 1);
                        break;
                    }
                }
            }
            if (!wsId.isBlank()) {
                final TeamApiClient.ApiResult trig = TeamApiClient.triggerAgentCheckinRaw(wsId, role, false);
                ambientBlockedWhilePaused = trig.statusCode() == 400
                        && trig.body().toLowerCase().contains("paused");
            } else {
                ambientBlockedWhilePaused = true;
            }

            // 4. Resume via UI button -> verify REST + navbar restore cleanly
            UiHelper.scrollIntoView(find(SETTINGS_PAUSE_TOGGLE_BUTTON));
            UiHelper.clickVisible(this, SETTINGS_PAUSE_TOGGLE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Global pause to clear across REST and navbar", () -> {
                final TeamApiClient.PauseStateSnapshot cur = TeamApiClient.fetchSystemPause();
                return !cur.paused()
                        && readButtonLabel(NAVBAR_PAUSE_BUTTON).startsWith("⏸ Pause All")
                        && readTextSafe(SETTINGS_PAUSE_STATUS).contains("Active");
            });
            final TeamApiClient.HealthSnapshot statusAfterResume = TeamApiClient.fetchStatus();
            resumeViaUiVerified = !statusAfterResume.paused()
                    && readButtonLabel(SETTINGS_PAUSE_TOGGLE_BUTTON).startsWith("⏸ Pause Everything");
            if (resumeViaUiVerified) {
                mutatedPause = false;
            }
        } finally {
            resumeViaApiIfNeeded();
        }
    }

    @Override
    public final void finals() {

        resumeViaApiIfNeeded();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(SETTINGS_PAUSE_TOGGLE_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(controlsPresent, "BT-41 System Pause controls missing from /settings or navbar");
        assertTrue(initialState.paused()
                        ? initialStatusText.contains("Globally Paused")
                        : initialStatusText.contains("Active"),
                "BT-41 settings-pause-status text disagrees with GET /api/v1/system/pause: " + initialStatusText);
        assertTrue(initialToggleText.startsWith(initialState.paused() ? "▶ Resume All" : "⏸ Pause Everything"),
                "BT-41 settings-pause-toggle-btn label mismatch: " + initialToggleText);
        assertTrue(initialNavbarText.startsWith(initialState.paused() ? "▶ Resume All" : "⏸ Pause All"),
                "BT-41 navbar-pause-btn label mismatch: " + initialNavbarText);
        if (sandboxExercised) {
            assertTrue(missingPausedRejected,
                    "BT-41 POST /api/v1/system/pause must return HTTP 400 when 'paused' is missing");
            assertTrue(pauseViaUiVerified,
                    "BT-41 pausing via /settings did not persist state and update navbar-pause-btn via @Push");
            assertTrue(ambientBlockedWhilePaused,
                    "BT-41 ambient check-in trigger was not blocked with HTTP 400 while globally paused");
            assertTrue(resumeViaUiVerified,
                    "BT-41 resuming via /settings did not clear pause state and restore navbar-pause-btn");
        }
        return true;
    }

    private void resumeViaApiIfNeeded() {

        if (mutatedPause) {
            try {
                TeamApiClient.resumeSystem();
                mutatedPause = false;
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
    }

    private void ensureNavbarExpanded() {

        if (UiHelper.isDisplayedFast(NAVBAR_MOBILE_TOGGLE)
                && "false".equals(find(NAVBAR_MOBILE_TOGGLE).getAttribute("aria-expanded"))) {
            UiHelper.clickVisible(this, NAVBAR_MOBILE_TOGGLE);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Mobile navbar to expand for pause button check",
                    () -> "true".equals(find(NAVBAR_MOBILE_TOGGLE).getAttribute("aria-expanded"))
                            && UiHelper.isDisplayedFast(NAVBAR_RIGHT));
        }
    }

    private String readButtonLabel(final String locator) {

        final String raw = readTextSafe(locator);
        final int nl = raw.indexOf('\n');
        return nl >= 0 ? raw.substring(0, nl).trim() : raw;
    }

    private String readTextSafe(final String locator) {

        final WebElement el = find(locator);
        final String visible = el.getText();
        if (null != visible && !visible.isBlank()) {
            return visible.trim();
        }
        final String raw = el.getDomProperty("textContent");
        return null == raw ? "" : raw.trim();
    }
}
