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

import static bot.shared.Locators.NOTIFICATION_TOAST;
import static bot.shared.Locators.SECTION_HEADING_EXACT;
import static bot.shared.Locators.SETTINGS_AUTOSLEEP_ENABLED;
import static bot.shared.Locators.SETTINGS_AUTOSLEEP_SOFTCAP_FIELD;
import static bot.shared.Locators.SETTINGS_AUTOSLEEP_SOFTCAP_INPUT;
import static bot.shared.Locators.SETTINGS_AUTOSLEEP_THRESHOLD_FIELD;
import static bot.shared.Locators.SETTINGS_AUTOSLEEP_THRESHOLD_INPUT;
import static bot.shared.Locators.SETTINGS_SAVE_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-37} Session Sleepiness &amp; Auto-Sleep settings UI and REST contracts:
 * <ul>
 *     <li>Read-only on live instances: reconciles {@code settings-autosleep-enabled} and
 *         {@code settings-autosleep-threshold} against {@code GET /api/v1/sleepiness}, verifies
 *         per-agent {@code GET /api/v1/agents/{ws}/{role}/sleepiness} parity and unknown-agent error handling.</li>
 *     <li>On isolated DEV sandboxes ({@code isSandbox()}): verifies sandbox defaults ({@code enabled=false},
 *         {@code threshold=80}), negative REST bounds ({@code 40}/{@code 49}/{@code 96}/{@code 99} -> HTTP {@code 400}
 *         with zero mutation), live UI persistence of non-multiple-of-5 threshold ({@code 77}, confirming no HTML5
 *         {@code stepMismatch}), {@code /api/v1/config/yaml} sync, and guaranteed restoration to initial defaults.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class AutoSleep extends Leaf {

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.SleepinessOverview initialOverview;
    private boolean sectionAndControlsPresent = false;
    private boolean uiEnabled = false;
    private String uiThreshold = "";
    private String uiSoftCap = "";
    private boolean fleetAgentsValid = false;
    private boolean perAgentEndpointVerified = false;
    private boolean unknownAgentRejected = false;

    private boolean sandboxExercised = false;
    private boolean sandboxDefaultsVerified = false;
    private boolean negativeBoundsRejected = false;
    private boolean uiNonMultipleOfFiveSavedVerified = false;
    private boolean yamlSyncVerified = false;
    private boolean uiRestoreVerified = false;
    private boolean mutatedConfig = false;

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        initialOverview = TeamApiClient.fetchSleepinessOverview();
        sectionAndControlsPresent = false;
        uiEnabled = false;
        uiThreshold = "";
        fleetAgentsValid = false;
        perAgentEndpointVerified = false;
        unknownAgentRejected = false;
        sandboxExercised = false;
        sandboxDefaultsVerified = false;
        negativeBoundsRejected = false;
        uiNonMultipleOfFiveSavedVerified = false;
        yamlSyncVerified = false;
        uiRestoreVerified = false;
        mutatedConfig = false;

        UiHelper.dismissOverlays(this);
        sectionAndControlsPresent = UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "Session Sleepiness & Auto-Sleep"))
                && UiHelper.isPresentFast(SETTINGS_AUTOSLEEP_ENABLED)
                && UiHelper.isPresentFast(SETTINGS_AUTOSLEEP_THRESHOLD_FIELD)
                && UiHelper.isPresentFast(SETTINGS_AUTOSLEEP_THRESHOLD_INPUT)
                && (!initialOverview.supportsSoftCap()
                        || (UiHelper.isPresentFast(SETTINGS_AUTOSLEEP_SOFTCAP_FIELD)
                                && UiHelper.isPresentFast(SETTINGS_AUTOSLEEP_SOFTCAP_INPUT)));

        final WebElement enabledBox = find(SETTINGS_AUTOSLEEP_ENABLED);
        uiEnabled = isChecked(enabledBox);
        uiThreshold = safeTrim(readInput(find(SETTINGS_AUTOSLEEP_THRESHOLD_INPUT)));
        uiSoftCap = initialOverview.supportsSoftCap()
                ? safeTrim(readInput(find(SETTINGS_AUTOSLEEP_SOFTCAP_INPUT)))
                : "";

        fleetAgentsValid = initialOverview.agents().size() == health.agents()
                && initialOverview.agents().stream().allMatch(a ->
                        !a.agentId().isBlank()
                                && a.score() >= 0 && a.score() <= 100
                                && !a.level().isBlank()
                                && a.autoSleepEnabled() == initialOverview.enabled()
                                && a.autoSleepThreshold() == initialOverview.threshold());

        // Verify per-agent /api/v1/agents/{ws}/{role}/sleepiness endpoint & unknown-agent rejection
        final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
        String sampleWs = "";
        String sampleRole = "";
        String sampleId = "";
        for (final TeamApiClient.WorkspaceSummary ws : workspaces) {
            if (!ws.agents().isEmpty()) {
                final TeamApiClient.AgentSummary ag = ws.agents().get(0);
                final int slash = ag.id().indexOf('/');
                if (slash > 0) {
                    sampleWs = ag.id().substring(0, slash);
                    sampleRole = ag.id().substring(slash + 1);
                    sampleId = ag.id();
                    break;
                }
            }
        }
        if (!sampleWs.isBlank()) {
            final TeamApiClient.ApiResult singleRes = TeamApiClient.fetchAgentSleepinessRaw(sampleWs, sampleRole);
            final TeamApiClient.AgentSleepinessSnapshot parsed = TeamApiClient.parseAgentSleepiness(singleRes.json());
            final TeamApiClient.AgentSleepinessSnapshot fleetSnap = initialOverview.findAgent(sampleId);
            perAgentEndpointVerified = singleRes.statusCode() == 200
                    && null != fleetSnap
                    && sampleId.equalsIgnoreCase(parsed.agentId())
                    && parsed.score() == fleetSnap.score()
                    && fleetSnap.level().equals(parsed.level());

            final int unkStatus = TeamApiClient.fetchAgentSleepinessRaw(sampleWs, "nonexistent-role").statusCode();
            unknownAgentRejected = unkStatus == 400 || unkStatus == 404;
        } else {
            perAgentEndpointVerified = true;
            unknownAgentRejected = true;
        }

        if (!health.isSandbox()) {
            return;
        }
        sandboxExercised = true;
        sandboxDefaultsVerified = !initialOverview.enabled()
                && initialOverview.threshold() == 80
                && (!initialOverview.supportsSoftCap() || initialOverview.contextSoftCapTokens() == 220_000);

        try {
            // 1. Negative REST bounds (all-or-nothing: state must not mutate)
            final int c40 = TeamApiClient.updateSleepinessConfigRaw(Map.of("enabled", true, "threshold", 40)).statusCode();
            final int c49 = TeamApiClient.updateSleepinessConfigRaw(Map.of("enabled", true, "threshold", 49)).statusCode();
            final int c96 = TeamApiClient.updateSleepinessConfigRaw(Map.of("enabled", true, "threshold", 96)).statusCode();
            final int c99 = TeamApiClient.updateSleepinessConfigRaw(Map.of("enabled", true, "threshold", 99)).statusCode();
            final boolean badSoftCapOk = !initialOverview.supportsSoftCap()
                    || (TeamApiClient.updateSleepinessConfigRaw(Map.of("contextSoftCapTokens", -1)).statusCode() == 400
                            && TeamApiClient.updateSleepinessConfigRaw(Map.of("contextSoftCapTokens", 10_000)).statusCode() == 400
                            && TeamApiClient.updateSleepinessConfigRaw(Map.of("contextSoftCapTokens", 2_000_000)).statusCode() == 400);
            final TeamApiClient.SleepinessOverview afterBad = TeamApiClient.fetchSleepinessOverview();
            negativeBoundsRejected = c40 == 400 && c49 == 400 && c96 == 400 && c99 == 400
                    && badSoftCapOk
                    && afterBad.enabled() == initialOverview.enabled()
                    && afterBad.threshold() == initialOverview.threshold()
                    && afterBad.contextSoftCapTokens() == initialOverview.contextSoftCapTokens();

            // 2. UI round-trip: toggle Auto-Sleep ON + set threshold to 77 (non-multiple-of-5) -> Save Settings
            mutatedConfig = true;
            UiHelper.scrollIntoView(find(SETTINGS_AUTOSLEEP_ENABLED));
            UiHelper.clickVisible(this, SETTINGS_AUTOSLEEP_ENABLED);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Auto-sleep checkbox to toggle on",
                    () -> isChecked(find(SETTINGS_AUTOSLEEP_ENABLED)) == !initialOverview.enabled());

            final WebElement thresholdInput = find(SETTINGS_AUTOSLEEP_THRESHOLD_INPUT);
            UiHelper.clickElement(this, thresholdInput);
            UiHelper.clearInput(this, thresholdInput);
            thresholdInput.sendKeys("77", Keys.TAB);
            UiHelper.waitForIdle(this);
            final boolean fieldInvalid = "true".equalsIgnoreCase(
                    String.valueOf(find(SETTINGS_AUTOSLEEP_THRESHOLD_FIELD).getDomProperty("invalid")));

            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Existing toast to clear before Save Settings",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.clickVisible(this, SETTINGS_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "UI Auto-Sleep settings (enabled=true, threshold=77) to persist", () -> {
                final TeamApiClient.SleepinessOverview cur = TeamApiClient.fetchSleepinessOverview();
                return cur.enabled() == !initialOverview.enabled() && cur.threshold() == 77;
            });
            UiHelper.waitForIdle(this);
            final TeamApiClient.SleepinessOverview afterSave = TeamApiClient.fetchSleepinessOverview();
            uiNonMultipleOfFiveSavedVerified = !fieldInvalid
                    && afterSave.enabled() == !initialOverview.enabled()
                    && afterSave.threshold() == 77;

            // 3. Verify /api/v1/config/yaml includes updated autoSleep section (incl. BT-61 soft-cap)
            final TeamApiClient.ApiResult yamlRes = TeamApiClient.fetchConfigYamlRaw();
            final String yaml = yamlRes.body();
            yamlSyncVerified = yamlRes.statusCode() == 200
                    && yaml.contains("autoSleep:")
                    && yaml.contains("threshold: 77")
                    && (!initialOverview.supportsSoftCap()
                            || yaml.contains("contextSoftCapTokens: " + initialOverview.contextSoftCapTokens()));

            // 4. Restore UI controls back to initial sandbox defaults (OFF, 80) and Save Settings
            UiHelper.clickVisible(this, SETTINGS_AUTOSLEEP_ENABLED);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Auto-sleep checkbox to toggle back off",
                    () -> isChecked(find(SETTINGS_AUTOSLEEP_ENABLED)) == initialOverview.enabled());
            final WebElement restoreInput = find(SETTINGS_AUTOSLEEP_THRESHOLD_INPUT);
            UiHelper.clickElement(this, restoreInput);
            UiHelper.clearInput(this, restoreInput);
            restoreInput.sendKeys(String.valueOf(initialOverview.threshold()), Keys.TAB);
            UiHelper.waitForIdle(this);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Settings saved toast to clear before restoring defaults",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.clickVisible(this, SETTINGS_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "UI Auto-Sleep defaults to restore", () -> {
                final TeamApiClient.SleepinessOverview cur = TeamApiClient.fetchSleepinessOverview();
                return cur.enabled() == initialOverview.enabled()
                        && cur.threshold() == initialOverview.threshold();
            });
            UiHelper.waitForIdle(this);
            final TeamApiClient.SleepinessOverview afterRestore = TeamApiClient.fetchSleepinessOverview();
            uiRestoreVerified = afterRestore.enabled() == initialOverview.enabled()
                    && afterRestore.threshold() == initialOverview.threshold();
            if (uiRestoreVerified) {
                mutatedConfig = false;
            }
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

        return UiHelper.isPresentFast(SETTINGS_AUTOSLEEP_ENABLED)
                && UiHelper.isPresentFast(SETTINGS_AUTOSLEEP_THRESHOLD_INPUT);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(sectionAndControlsPresent, "Settings Session Sleepiness & Auto-Sleep section or controls missing");
        assertEquals(initialOverview.enabled(), uiEnabled,
                "Settings auto-sleep enabled checkbox disagrees with /api/v1/sleepiness");
        assertEquals(String.valueOf(initialOverview.threshold()), uiThreshold,
                "Settings auto-sleep threshold field disagrees with /api/v1/sleepiness");
        if (initialOverview.supportsSoftCap()) {
            assertEquals(String.valueOf(initialOverview.contextSoftCapTokens()), uiSoftCap,
                    "Settings auto-sleep context soft-cap field disagrees with /api/v1/sleepiness");
        }
        assertTrue(fleetAgentsValid,
                "GET /api/v1/sleepiness agents list disagrees with /api/v1/health or has out-of-range scores");
        assertTrue(perAgentEndpointVerified,
                "GET /api/v1/agents/{ws}/{role}/sleepiness disagrees with /api/v1/sleepiness");
        assertTrue(unknownAgentRejected,
                "GET /api/v1/agents/{ws}/nonexistent-role/sleepiness did not return HTTP 400/404");
        if (sandboxExercised) {
            assertTrue(sandboxDefaultsVerified,
                    "Sandbox :8090 must default Auto-Sleep enabled=false and threshold=80");
            assertTrue(negativeBoundsRejected,
                    "POST /api/v1/sleepiness/config must reject out-of-range thresholds (40/49/96/99) with HTTP 400 and zero mutation");
            assertTrue(uiNonMultipleOfFiveSavedVerified,
                    "Settings UI failed to validate/persist Auto-Sleep ON + non-multiple-of-5 threshold 77");
            assertTrue(yamlSyncVerified,
                    "GET /api/v1/config/yaml did not reflect updated autoSleep threshold 77");
            assertTrue(uiRestoreVerified,
                    "Settings UI did not restore initial Auto-Sleep defaults cleanly");
        }
        return true;
    }

    private void restoreConfigViaApiIfNeeded() {

        if (mutatedConfig && null != initialOverview) {
            try {
                if (initialOverview.supportsSoftCap()) {
                    TeamApiClient.updateSleepinessConfigRaw(Map.of(
                            "enabled", initialOverview.enabled(),
                            "threshold", initialOverview.threshold(),
                            "contextSoftCapTokens", initialOverview.contextSoftCapTokens()));
                } else {
                    TeamApiClient.updateSleepinessConfig(initialOverview.enabled(), initialOverview.threshold());
                }
                mutatedConfig = false;
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
    }

    private static boolean isChecked(final WebElement checkbox) {

        return "true".equalsIgnoreCase(String.valueOf(checkbox.getDomProperty("checked")));
    }

    private static String safeTrim(final String s) {

        return null == s ? "" : s.trim();
    }
}
