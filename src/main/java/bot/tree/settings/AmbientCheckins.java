package bot.tree.settings;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.util.LinkedHashMap;
import java.util.Map;

import static bot.shared.Locators.SECTION_HEADING_EXACT;
import static bot.shared.Locators.SETTINGS_AMBIENT_CONCURRENT_INPUT;
import static bot.shared.Locators.SETTINGS_AMBIENT_EFFORT;
import static bot.shared.Locators.SETTINGS_AMBIENT_ENABLED;
import static bot.shared.Locators.SETTINGS_AMBIENT_MAX_INPUT;
import static bot.shared.Locators.SETTINGS_AMBIENT_MIN_INPUT;
import static bot.shared.Locators.SETTINGS_AMBIENT_MODE;
import static bot.shared.Locators.SETTINGS_AMBIENT_QUIET_INPUT;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-14} Ambient Meeting Room Catch-Ups settings UI against
 * {@code GET /api/v1/room/checkins}, and on isolated DEV sandboxes ({@code isSandbox()})
 * exercises invalid-bounds HTTP {@code 400} validation and config persistence roundtrips
 * (restoring original values in {@code finals()}).
 */
@SuppressWarnings("unused")
public class AmbientCheckins extends Leaf {

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.CheckinOverview initialOverview;
    private boolean headingAndControlsPresent = false;
    private boolean uiEnabled = false;
    private String uiMin = "";
    private String uiMax = "";
    private String uiQuiet = "";
    private String uiEffort = "";
    private String uiMode = "";
    private String uiConcurrent = "";
    private boolean agentsValid = false;

    private boolean sandboxMutationsExercised = false;
    private boolean invalidBoundsRejected = false;
    private boolean configRoundtripVerified = false;
    private boolean mutatedConfig = false;

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        initialOverview = TeamApiClient.fetchRoomCheckins();
        sandboxMutationsExercised = false;
        invalidBoundsRejected = false;
        configRoundtripVerified = false;
        mutatedConfig = false;

        headingAndControlsPresent = UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "Ambient Meeting Room Catch-Ups"))
                && UiHelper.isPresentFast(SETTINGS_AMBIENT_ENABLED)
                && (!initialOverview.supportsModes() || UiHelper.isPresentFast(SETTINGS_AMBIENT_MODE))
                && UiHelper.isPresentFast(SETTINGS_AMBIENT_MIN_INPUT)
                && UiHelper.isPresentFast(SETTINGS_AMBIENT_MAX_INPUT)
                && UiHelper.isPresentFast(SETTINGS_AMBIENT_QUIET_INPUT)
                && UiHelper.isPresentFast(SETTINGS_AMBIENT_EFFORT)
                && UiHelper.isPresentFast(SETTINGS_AMBIENT_CONCURRENT_INPUT);

        final WebElement enabledBox = find(SETTINGS_AMBIENT_ENABLED);
        uiEnabled = "true".equalsIgnoreCase(String.valueOf(enabledBox.getDomProperty("checked")));
        uiMode = initialOverview.supportsModes() ? readSelectLabel(find(SETTINGS_AMBIENT_MODE)) : "";
        uiMin = safeTrim(readInput(find(SETTINGS_AMBIENT_MIN_INPUT)));
        uiMax = safeTrim(readInput(find(SETTINGS_AMBIENT_MAX_INPUT)));
        uiQuiet = safeTrim(readInput(find(SETTINGS_AMBIENT_QUIET_INPUT)));
        uiEffort = readSelectLabel(find(SETTINGS_AMBIENT_EFFORT));
        uiConcurrent = safeTrim(readInput(find(SETTINGS_AMBIENT_CONCURRENT_INPUT)));

        agentsValid = initialOverview.agents().size() == health.agents()
                && initialOverview.agents().stream().allMatch(a ->
                        !a.agentId().isBlank()
                                && a.unreadCount() >= 0
                                && !a.lastOutcome().isBlank()
                                && !a.nextCheckAt().isBlank());

        if (health.isSandbox()) {
            sandboxMutationsExercised = true;

            try {
                final TeamApiClient.ApiResult badRange = TeamApiClient.updateRoomCheckinsConfigRaw(
                        Map.of("minMinutes", 120, "maxMinutes", 60));
                final TeamApiClient.ApiResult badQuiet = TeamApiClient.updateRoomCheckinsConfigRaw(
                        Map.of("minMinutes", 45, "maxMinutes", 180, "maxQuietMinutes", 100));
                final TeamApiClient.ApiResult badEffort = TeamApiClient.updateRoomCheckinsConfigRaw(
                        Map.of("effort", "turbo"));
                final TeamApiClient.ApiResult badConc = TeamApiClient.updateRoomCheckinsConfigRaw(
                        Map.of("maxConcurrent", 9));
                final boolean badModeOk = !initialOverview.supportsModes()
                        || TeamApiClient.updateRoomCheckinsConfigRaw(Map.of("mode", "invalid-mode")).statusCode() == 400;
                invalidBoundsRejected = badRange.statusCode() == 400
                        && badQuiet.statusCode() == 400
                        && badEffort.statusCode() == 400
                        && badConc.statusCode() == 400
                        && badModeOk;

                mutatedConfig = true;
                final boolean targetEnabled = !initialOverview.enabled();
                final String targetMode = initialOverview.supportsModes()
                        ? ("triage".equalsIgnoreCase(initialOverview.mode()) ? "piggyback" : "triage")
                        : null;
                final TeamApiClient.CheckinOverview updated = TeamApiClient.updateRoomCheckinsConfig(
                        targetEnabled, 30, 90, 240, "medium", 2, targetMode);
                final TeamApiClient.CheckinOverview reloaded = TeamApiClient.fetchRoomCheckins();

                final boolean modeRoundtripOk = !initialOverview.supportsModes()
                        || (targetMode.equalsIgnoreCase(updated.mode()) && targetMode.equalsIgnoreCase(reloaded.mode()));
                configRoundtripVerified = updated.enabled() == targetEnabled
                        && updated.minMinutes() == 30
                        && updated.maxMinutes() == 90
                        && updated.maxQuietMinutes() == 240
                        && "medium".equals(updated.effort())
                        && updated.maxConcurrent() == 2
                        && reloaded.enabled() == targetEnabled
                        && reloaded.minMinutes() == 30
                        && reloaded.maxMinutes() == 90
                        && reloaded.maxQuietMinutes() == 240
                        && "medium".equals(reloaded.effort())
                        && reloaded.maxConcurrent() == 2
                        && modeRoundtripOk;
            } finally {
                restoreConfig();
            }
        }
    }

    @Override
    public final void finals() {

        restoreConfig();
    }

    private void restoreConfig() {

        if (mutatedConfig && null != initialOverview) {
            try {
                final Map<String, Object> restore = new LinkedHashMap<>();
                restore.put("enabled", initialOverview.enabled());
                restore.put("minMinutes", initialOverview.minMinutes());
                restore.put("maxMinutes", initialOverview.maxMinutes());
                restore.put("maxQuietMinutes", initialOverview.maxQuietMinutes());
                restore.put("effort", initialOverview.effort());
                restore.put("maxConcurrent", initialOverview.maxConcurrent());
                if (initialOverview.supportsModes()) {
                    restore.put("mode", initialOverview.mode());
                }
                TeamApiClient.updateRoomCheckinsConfigRaw(restore);
            } catch (final Exception ignored) {
                // Best-effort restore
            }
            mutatedConfig = false;
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(SETTINGS_AMBIENT_ENABLED);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(headingAndControlsPresent, "Settings Ambient Meeting Room Catch-Ups section or controls missing");
        assertEquals(initialOverview.enabled(), uiEnabled,
                "Settings ambient enabled checkbox disagrees with /api/v1/room/checkins");
        assertEquals(String.valueOf(initialOverview.minMinutes()), uiMin,
                "Settings ambient min interval disagrees with /api/v1/room/checkins");
        assertEquals(String.valueOf(initialOverview.maxMinutes()), uiMax,
                "Settings ambient max interval disagrees with /api/v1/room/checkins");
        assertEquals(String.valueOf(initialOverview.maxQuietMinutes()), uiQuiet,
                "Settings ambient quiet backoff ceiling disagrees with /api/v1/room/checkins");
        assertEquals(initialOverview.effort(), uiEffort,
                "Settings ambient effort select disagrees with /api/v1/room/checkins");
        if (initialOverview.supportsModes()) {
            assertTrue(uiMode.toLowerCase().startsWith(initialOverview.mode().toLowerCase()),
                    "Settings ambient mode select ('" + uiMode + "') disagrees with /api/v1/room/checkins mode='"
                            + initialOverview.mode() + "'");
        }
        assertEquals(String.valueOf(initialOverview.maxConcurrent()), uiConcurrent,
                "Settings ambient max concurrent field disagrees with /api/v1/room/checkins");
        assertTrue(agentsValid,
                "Room check-ins agent list disagrees with /api/v1/health or has missing schedules/outcomes");
        if (sandboxMutationsExercised) {
            assertTrue(invalidBoundsRejected,
                    "Expected HTTP 400 on invalid BT-14 config bounds (max<min, quietMax<max, bad effort, maxConcurrent=9)");
            assertTrue(configRoundtripVerified,
                    "BT-14 config POST /api/v1/room/checkins/config persistence roundtrip failed");
        }
        return true;
    }

    private static String readSelectLabel(final WebElement selectEl) {

        if (null != selectEl && null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object text = js.executeScript(
                    "const el = arguments[0];"
                            + "const vb = el.querySelector('vaadin-select-value-button');"
                            + "if (vb && vb.textContent && vb.textContent.trim()) return vb.textContent.trim();"
                            + "const sel = el.querySelector('vaadin-item[selected]');"
                            + "if (sel && sel.textContent && sel.textContent.trim()) return sel.textContent.trim();"
                            + "return el.value || '';",
                    selectEl);
            if (text instanceof final String s) {
                return s.trim();
            }
        }
        return safeTrim(null == selectEl ? "" : selectEl.getText());
    }

    private static String safeTrim(final String s) {

        return null == s ? "" : s.trim();
    }
}
