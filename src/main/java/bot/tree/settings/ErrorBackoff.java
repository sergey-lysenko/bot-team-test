package bot.tree.settings;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static bot.shared.Locators.NOTIFICATION_TOAST;
import static bot.shared.Locators.SECTION_HEADING_EXACT;
import static bot.shared.Locators.SETTINGS_BACKOFF_BASE_INPUT;
import static bot.shared.Locators.SETTINGS_BACKOFF_ENABLED;
import static bot.shared.Locators.SETTINGS_BACKOFF_MAX_INPUT;
import static bot.shared.Locators.SETTINGS_BACKOFF_MULTIPLIER;
import static bot.shared.Locators.SETTINGS_BACKOFF_RETRIES_INPUT;
import static bot.shared.Locators.SETTINGS_BACKOFF_STATUS;
import static bot.shared.Locators.SETTINGS_SAVE_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-42} Continuous-Error Exponential Retry Backoff settings UI and REST contracts:
 * <ul>
 *     <li>Read-only on live instances: reconciles backoff form controls and status pill against
 *         {@code GET /api/v1/system/backoff}.</li>
 *     <li>On isolated DEV sandboxes ({@code isSandbox()}): verifies negative REST bounds (HTTP {@code 400}
 *         with zero mutation), live UI save round-trip + {@code /api/v1/config/yaml} sync,
 *         {@code /api/v1/system/backoff/reset} &amp; {@code /retry/cancel} / {@code /retry/now} endpoints,
 *         and leak-proof restoration to initial defaults.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class ErrorBackoff extends Leaf {

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.BackoffStatusSnapshot initialStatus;
    private boolean controlsPresent = false;
    private boolean uiEnabled = false;
    private String uiBase = "";
    private String uiMax = "";
    private String uiRetries = "";
    private String uiStatusText = "";

    private boolean sandboxExercised = false;
    private boolean negativeBoundsRejected = false;
    private boolean uiSaveAndYamlVerified = false;
    private boolean resetAndAgentEndpointsVerified = false;
    private boolean uiRestoreVerified = false;
    private boolean mutatedConfig = false;

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        initialStatus = TeamApiClient.fetchBackoffStatus();
        controlsPresent = false;
        uiEnabled = false;
        uiBase = "";
        uiMax = "";
        uiRetries = "";
        uiStatusText = "";
        sandboxExercised = false;
        negativeBoundsRejected = false;
        uiSaveAndYamlVerified = false;
        resetAndAgentEndpointsVerified = false;
        uiRestoreVerified = false;
        mutatedConfig = false;

        UiHelper.dismissOverlays(this);
        controlsPresent = UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "Continuous Error Backoff & Auto-Retry"))
                && UiHelper.isPresentFast(SETTINGS_BACKOFF_ENABLED)
                && UiHelper.isPresentFast(SETTINGS_BACKOFF_BASE_INPUT)
                && UiHelper.isPresentFast(SETTINGS_BACKOFF_MULTIPLIER)
                && UiHelper.isPresentFast(SETTINGS_BACKOFF_MAX_INPUT)
                && UiHelper.isPresentFast(SETTINGS_BACKOFF_RETRIES_INPUT)
                && UiHelper.isPresentFast(SETTINGS_BACKOFF_STATUS);

        UiHelper.scrollIntoView(find(SETTINGS_BACKOFF_ENABLED));
        uiEnabled = "true".equalsIgnoreCase(String.valueOf(find(SETTINGS_BACKOFF_ENABLED).getDomProperty("checked")));
        uiBase = safeTrim(readInput(find(SETTINGS_BACKOFF_BASE_INPUT)));
        uiMax = safeTrim(readInput(find(SETTINGS_BACKOFF_MAX_INPUT)));
        uiRetries = safeTrim(readInput(find(SETTINGS_BACKOFF_RETRIES_INPUT)));
        uiStatusText = readTextSafe(SETTINGS_BACKOFF_STATUS);

        if (!health.isSandbox()) {
            return;
        }
        sandboxExercised = true;

        try {
            // 1. Negative REST bounds (zero mutation)
            final int cLowBase = TeamApiClient.updateBackoffConfigRaw(Map.of("baseSeconds", 1)).statusCode();
            final int cBadMult = TeamApiClient.updateBackoffConfigRaw(Map.of("multiplier", 0.5)).statusCode();
            final int cMaxLtBase = TeamApiClient.updateBackoffConfigRaw(Map.of("baseSeconds", 60, "maxSeconds", 30)).statusCode();
            final int cHighRetries = TeamApiClient.updateBackoffConfigRaw(Map.of("maxAutoRetries", 99)).statusCode();
            final TeamApiClient.BackoffStatusSnapshot afterBad = TeamApiClient.fetchBackoffStatus();
            negativeBoundsRejected = cLowBase == 400 && cBadMult == 400 && cMaxLtBase == 400 && cHighRetries == 400
                    && afterBad.config().baseSeconds() == initialStatus.config().baseSeconds()
                    && afterBad.config().maxAutoRetries() == initialStatus.config().maxAutoRetries();

            // 2. UI round-trip: set base=45, maxAutoRetries=4 -> Save Settings -> verify REST + YAML
            mutatedConfig = true;
            final int targetBase = initialStatus.config().baseSeconds() == 45 ? 35 : 45;
            final int targetRetries = initialStatus.config().maxAutoRetries() == 4 ? 3 : 4;

            setInputValue(SETTINGS_BACKOFF_BASE_INPUT, String.valueOf(targetBase));
            setInputValue(SETTINGS_BACKOFF_RETRIES_INPUT, String.valueOf(targetRetries));
            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Existing toast to clear before Save Settings",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.clickVisible(this, SETTINGS_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "BT-42 backoff config to persist via UI", () -> {
                final TeamApiClient.BackoffConfigSnapshot cur = TeamApiClient.fetchBackoffStatus().config();
                return cur.baseSeconds() == targetBase && cur.maxAutoRetries() == targetRetries;
            });
            UiHelper.waitForIdle(this);

            final TeamApiClient.ApiResult yamlRes = TeamApiClient.fetchConfigYamlRaw();
            uiSaveAndYamlVerified = yamlRes.statusCode() == 200
                    && yamlRes.body().contains("errorBackoff:")
                    && yamlRes.body().contains("baseSeconds: " + targetBase)
                    && yamlRes.body().contains("maxAutoRetries: " + targetRetries);

            // 3. Reset & per-agent retry endpoints
            final TeamApiClient.ApiResult resetRes = TeamApiClient.resetBackoffRaw(true);
            final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
            boolean agentEndpointsOk = true;
            for (final TeamApiClient.WorkspaceSummary ws : workspaces) {
                if (!ws.agents().isEmpty()) {
                    final String id = ws.agents().get(0).id();
                    final int slash = id.indexOf('/');
                    if (slash > 0) {
                        final String wsId = id.substring(0, slash);
                        final String role = id.substring(slash + 1);
                        final TeamApiClient.ApiResult cancelRes = TeamApiClient.cancelAgentRetryRaw(wsId, role);
                        final TeamApiClient.ApiResult nowRes = TeamApiClient.retryAgentNowRaw(wsId, role);
                        agentEndpointsOk = cancelRes.statusCode() == 200
                                && !cancelRes.json().path("cancelled").asBoolean(true)
                                && (nowRes.statusCode() == 400 || nowRes.statusCode() == 404);
                        break;
                    }
                }
            }
            resetAndAgentEndpointsVerified = resetRes.statusCode() == 200
                    && resetRes.json().path("ok").asBoolean(false)
                    && agentEndpointsOk;

            // 4. Restore UI controls back to initial defaults and Save Settings
            setInputValue(SETTINGS_BACKOFF_BASE_INPUT, String.valueOf(initialStatus.config().baseSeconds()));
            setInputValue(SETTINGS_BACKOFF_RETRIES_INPUT, String.valueOf(initialStatus.config().maxAutoRetries()));
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Settings toast to clear before restoring backoff defaults",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.clickVisible(this, SETTINGS_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "BT-42 backoff defaults to restore via UI", () -> {
                final TeamApiClient.BackoffConfigSnapshot cur = TeamApiClient.fetchBackoffStatus().config();
                return cur.baseSeconds() == initialStatus.config().baseSeconds()
                        && cur.maxAutoRetries() == initialStatus.config().maxAutoRetries();
            });
            UiHelper.waitForIdle(this);
            uiRestoreVerified = true;
            mutatedConfig = false;
        } finally {
            restoreConfigViaApiIfNeeded();
        }
    }

    @Override
    public final void finals() {

        restoreConfigViaApiIfNeeded();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(SETTINGS_BACKOFF_ENABLED)
                && UiHelper.isPresentFast(SETTINGS_BACKOFF_BASE_INPUT);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(controlsPresent, "BT-42 Continuous Error Backoff & Auto-Retry controls missing in /settings");
        assertEquals(initialStatus.config().enabled(), uiEnabled,
                "BT-42 backoff enabled checkbox disagrees with /api/v1/system/backoff");
        assertEquals(String.valueOf(initialStatus.config().baseSeconds()), uiBase,
                "BT-42 backoff baseSeconds disagrees with /api/v1/system/backoff");
        assertEquals(String.valueOf(initialStatus.config().maxSeconds()), uiMax,
                "BT-42 backoff maxSeconds disagrees with /api/v1/system/backoff");
        assertEquals(String.valueOf(initialStatus.config().maxAutoRetries()), uiRetries,
                "BT-42 backoff maxAutoRetries disagrees with /api/v1/system/backoff");
        assertTrue(!uiStatusText.isBlank(), "BT-42 settings-backoff-status pill should display status text");
        if (sandboxExercised) {
            assertTrue(negativeBoundsRejected,
                    "BT-42 POST /api/v1/system/backoff/config must reject invalid bounds with HTTP 400 and zero mutation");
            assertTrue(uiSaveAndYamlVerified,
                    "BT-42 Settings UI save did not persist backoff config to REST and /api/v1/config/yaml");
            assertTrue(resetAndAgentEndpointsVerified,
                    "BT-42 reset or per-agent retry/cancel|now endpoints failed contract checks");
            assertTrue(uiRestoreVerified,
                    "BT-42 Settings UI did not restore initial backoff defaults cleanly");
        }
        return true;
    }

    private void setInputValue(final String locator, final String value) throws SafeguardException {

        final WebElement input = find(locator);
        UiHelper.scrollIntoView(input);
        UiHelper.clickElement(this, input);
        UiHelper.clearInput(this, input);
        input.sendKeys(value, Keys.TAB);
        UiHelper.waitForIdle(this);
    }

    private void restoreConfigViaApiIfNeeded() {

        if (mutatedConfig && null != initialStatus) {
            try {
                final TeamApiClient.BackoffConfigSnapshot cfg = initialStatus.config();
                final Map<String, Object> restore = new LinkedHashMap<>();
                restore.put("enabled", cfg.enabled());
                restore.put("baseSeconds", cfg.baseSeconds());
                restore.put("multiplier", cfg.multiplier());
                restore.put("maxSeconds", cfg.maxSeconds());
                restore.put("maxAutoRetries", cfg.maxAutoRetries());
                TeamApiClient.updateBackoffConfigRaw(restore);
                mutatedConfig = false;
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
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

    private static String safeTrim(final String s) {

        return null == s ? "" : s.trim();
    }
}
