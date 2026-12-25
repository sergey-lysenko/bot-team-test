package bot.tree.settings;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import static bot.shared.Locators.NOTIFICATION_TOAST;
import static bot.shared.Locators.SECTION_HEADING_EXACT;
import static bot.shared.Locators.SETTINGS_QUOTA_ENABLED;
import static bot.shared.Locators.SETTINGS_QUOTA_POLL_FIELD;
import static bot.shared.Locators.SETTINGS_QUOTA_POLL_INPUT;
import static bot.shared.Locators.SETTINGS_QUOTA_SAMPLE_ON_RUN_END;
import static bot.shared.Locators.SETTINGS_SAVE_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-74} Live CLI Quota &amp; Pacing Tracker settings UI and REST contracts:
 * <ul>
 *     <li>Read-only on live instances: reconciles {@code settings-quota-enabled},
 *         {@code settings-quota-sample-on-run-end}, and {@code settings-quota-poll-minutes} against
 *         {@code GET /api/v1/quota/config}, {@code GET /api/v1/quota}, and {@code GET /api/v1/quota/history?window=7d},
 *         and verifies {@code step=1} ({@code 0..180}) with zero client validation mismatch.</li>
 *     <li>On isolated DEV sandboxes ({@code isSandbox()}): verifies sandbox defaults ({@code enabled=false},
 *         {@code pollMinutes=15}, disabled refresh {@code 400}), negative REST bounds
 *         ({@code window=bogus}, {@code {}}, {@code -1}, {@code 181} -&gt; HTTP {@code 400} with zero mutation),
 *         non-multiple-of-5 persistence ({@code 7} via REST, {@code 12} via Settings UI -&gt; REST &amp;
 *         {@code /api/v1/config/yaml}), invalid out-of-range ({@code 181}) save block, and guaranteed restoration.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class QuotaPacing extends Leaf {

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.QuotaConfigSnapshot initialConfig;
    private boolean apiParityVerified = false;
    private boolean historyContractVerified = false;
    private boolean sectionAndControlsPresent = false;
    private boolean uiEnabled = false;
    private boolean uiSampleOnRunEnd = false;
    private String uiPollMinutes = "";
    private String uiPollStep = "";
    private boolean uiPollInitiallyInvalid = true;

    private boolean sandboxExercised = false;
    private boolean sandboxDefaultsVerified = false;
    private boolean negativeBoundsRejected = false;
    private boolean nonMultipleOfFiveRestAccepted = false;
    private boolean uiNonMultipleOfFiveSaved = false;
    private boolean yamlSyncVerified = false;
    private boolean invalidOutOfRangeBlocked = false;
    private boolean uiRestoreVerified = false;
    private boolean mutatedConfig = false;

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        initialConfig = null;
        apiParityVerified = false;
        historyContractVerified = false;
        sectionAndControlsPresent = false;
        uiEnabled = false;
        uiSampleOnRunEnd = false;
        uiPollMinutes = "";
        uiPollStep = "";
        uiPollInitiallyInvalid = true;
        sandboxExercised = false;
        sandboxDefaultsVerified = false;
        negativeBoundsRejected = false;
        nonMultipleOfFiveRestAccepted = false;
        uiNonMultipleOfFiveSaved = false;
        yamlSyncVerified = false;
        invalidOutOfRangeBlocked = false;
        uiRestoreVerified = false;
        mutatedConfig = false;

        UiHelper.dismissOverlays(this);

        final TeamApiClient.ApiResult ovRes = TeamApiClient.fetchQuotaOverviewRaw();
        final TeamApiClient.ApiResult cfgRes = TeamApiClient.fetchQuotaConfigRaw();
        final TeamApiClient.ApiResult histRes = TeamApiClient.fetchQuotaHistoryRaw("7d");
        if (ovRes.statusCode() == 200 && cfgRes.statusCode() == 200) {
            final TeamApiClient.QuotaOverviewSnapshot ov = TeamApiClient.parseQuotaOverview(ovRes.json());
            initialConfig = TeamApiClient.parseQuotaConfig(cfgRes.json());
            apiParityVerified = initialConfig.enabled() == ov.config().enabled()
                    && initialConfig.sampleOnRunEnd() == ov.config().sampleOnRunEnd()
                    && initialConfig.pollMinutes() == ov.config().pollMinutes()
                    && initialConfig.pollMinutes() >= 0 && initialConfig.pollMinutes() <= 180;
        }
        historyContractVerified = histRes.statusCode() == 200
                && "7d".equals(histRes.json().path("window").asText(""))
                && histRes.json().path("snapshots").isArray();

        sectionAndControlsPresent = UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "CLI Quota & Pacing Tracker"))
                && UiHelper.isPresentFast(SETTINGS_QUOTA_ENABLED)
                && UiHelper.isPresentFast(SETTINGS_QUOTA_SAMPLE_ON_RUN_END)
                && UiHelper.isPresentFast(SETTINGS_QUOTA_POLL_FIELD)
                && UiHelper.isPresentFast(SETTINGS_QUOTA_POLL_INPUT);

        final WebElement enabledBox = find(SETTINGS_QUOTA_ENABLED);
        UiHelper.scrollIntoView(enabledBox);
        uiEnabled = isChecked(enabledBox);

        final WebElement runEndBox = find(SETTINGS_QUOTA_SAMPLE_ON_RUN_END);
        UiHelper.scrollIntoView(runEndBox);
        uiSampleOnRunEnd = isChecked(runEndBox);

        final WebElement pollField = find(SETTINGS_QUOTA_POLL_FIELD);
        final WebElement pollInput = find(SETTINGS_QUOTA_POLL_INPUT);
        UiHelper.scrollIntoView(pollInput);
        uiPollMinutes = safeTrim(readInput(pollInput));
        uiPollStep = safeTrim(pollInput.getAttribute("step"));
        uiPollInitiallyInvalid = "true".equalsIgnoreCase(String.valueOf(pollField.getDomProperty("invalid")));

        if (!health.isSandbox() || null == initialConfig) {
            return;
        }
        sandboxExercised = true;

        final boolean disabledRefreshBlocked = initialConfig.enabled() || initialConfig.fixtureActive()
                || TeamApiClient.refreshQuotaRaw(false).statusCode() == 400;
        sandboxDefaultsVerified = !initialConfig.enabled()
                && initialConfig.sandboxProfile()
                && initialConfig.pollMinutes() == 15
                && disabledRefreshBlocked;

        try {
            // 1. Negative REST bounds (zero mutation)
            final int badHist = TeamApiClient.fetchQuotaHistoryRaw("bogus").statusCode();
            final int cEmpty = TeamApiClient.updateQuotaConfigRaw(Map.of()).statusCode();
            final int cNeg = TeamApiClient.updateQuotaConfigRaw(Map.of("pollMinutes", -1)).statusCode();
            final int cOver = TeamApiClient.updateQuotaConfigRaw(Map.of("pollMinutes", 181)).statusCode();
            final TeamApiClient.QuotaConfigSnapshot afterBad =
                    TeamApiClient.parseQuotaConfig(TeamApiClient.fetchQuotaConfigRaw().json());
            negativeBoundsRejected = badHist == 400 && cEmpty == 400 && cNeg == 400 && cOver == 400
                    && afterBad.enabled() == initialConfig.enabled()
                    && afterBad.sampleOnRunEnd() == initialConfig.sampleOnRunEnd()
                    && afterBad.pollMinutes() == initialConfig.pollMinutes();

            // 2. REST accepts non-multiple of 5 (7)
            mutatedConfig = true;
            final TeamApiClient.ApiResult rest7 = TeamApiClient.updateQuotaConfigRaw(Map.of("pollMinutes", 7));
            nonMultipleOfFiveRestAccepted = rest7.statusCode() == 200
                    && TeamApiClient.parseQuotaConfig(rest7.json()).pollMinutes() == 7;

            // 3. UI round-trip for non-multiple of 5 (12, guaranteed != initialConfig.pollMinutes())
            final int targetPoll = initialConfig.pollMinutes() == 12 ? 7 : 12;
            setFieldValue(SETTINGS_QUOTA_POLL_INPUT, String.valueOf(targetPoll));
            final boolean targetInvalid = "true".equalsIgnoreCase(
                    String.valueOf(find(SETTINGS_QUOTA_POLL_FIELD).getDomProperty("invalid")));

            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Existing toast to clear before saving quota pollMinutes",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.scrollIntoView(find(SETTINGS_SAVE_BUTTON));
            UiHelper.clickVisible(this, SETTINGS_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Quota pollMinutes UI value to persist", () -> {
                final TeamApiClient.ApiResult r = TeamApiClient.fetchQuotaConfigRaw();
                return r.statusCode() == 200
                        && TeamApiClient.parseQuotaConfig(r.json()).pollMinutes() == targetPoll;
            });
            UiHelper.waitForIdle(this);
            uiNonMultipleOfFiveSaved = !targetInvalid
                    && TeamApiClient.parseQuotaConfig(TeamApiClient.fetchQuotaConfigRaw().json()).pollMinutes() == targetPoll;

            final TeamApiClient.ApiResult yamlRes = TeamApiClient.fetchConfigYamlRaw();
            yamlSyncVerified = yamlRes.statusCode() == 200
                    && yamlRes.body().contains("quota:")
                    && yamlRes.body().contains("pollMinutes: " + targetPoll);

            // 4. Invalid out-of-range input (181) must fail validation and block Save Settings
            setFieldValue(SETTINGS_QUOTA_POLL_INPUT, "181");
            final boolean overInvalid = "true".equalsIgnoreCase(
                    String.valueOf(find(SETTINGS_QUOTA_POLL_FIELD).getDomProperty("invalid")));
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Settings saved toast to clear before invalid poll test",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.scrollIntoView(find(SETTINGS_SAVE_BUTTON));
            UiHelper.clickVisible(this, SETTINGS_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Validation error notification for invalid pollMinutes",
                    () -> !readVisibleToastText().isBlank());
            final String errToast = readVisibleToastText();
            UiHelper.waitForIdle(this);
            final int afterInvalidSave = TeamApiClient.parseQuotaConfig(TeamApiClient.fetchQuotaConfigRaw().json()).pollMinutes();
            invalidOutOfRangeBlocked = overInvalid
                    && errToast.contains("between 0 and 180")
                    && !errToast.contains("Settings saved")
                    && afterInvalidSave == targetPoll;

            // 5. Restore initial pollMinutes via UI and Save Settings
            setFieldValue(SETTINGS_QUOTA_POLL_INPUT, String.valueOf(initialConfig.pollMinutes()));
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Validation toast to clear before restoring pollMinutes",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.scrollIntoView(find(SETTINGS_SAVE_BUTTON));
            UiHelper.clickVisible(this, SETTINGS_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Initial quota pollMinutes to restore", () -> {
                final TeamApiClient.ApiResult r = TeamApiClient.fetchQuotaConfigRaw();
                return r.statusCode() == 200
                        && TeamApiClient.parseQuotaConfig(r.json()).pollMinutes() == initialConfig.pollMinutes();
            });
            UiHelper.waitForIdle(this);
            uiRestoreVerified = TeamApiClient.parseQuotaConfig(TeamApiClient.fetchQuotaConfigRaw().json()).pollMinutes()
                    == initialConfig.pollMinutes();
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

        return UiHelper.isPresentFast(SETTINGS_QUOTA_POLL_INPUT);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(sectionAndControlsPresent, "BT-74 Settings 'CLI Quota & Pacing Tracker' section or controls missing");
        assertTrue(null != initialConfig && apiParityVerified,
                "BT-74 GET /api/v1/quota and /api/v1/quota/config did not return consistent valid config");
        assertTrue(historyContractVerified,
                "BT-74 GET /api/v1/quota/history?window=7d did not return valid window/snapshots contract");
        assertEquals(initialConfig.enabled(), uiEnabled,
                "Settings quota enabled checkbox disagrees with /api/v1/quota/config");
        assertEquals(initialConfig.sampleOnRunEnd(), uiSampleOnRunEnd,
                "Settings quota sampleOnRunEnd checkbox disagrees with /api/v1/quota/config");
        assertEquals(String.valueOf(initialConfig.pollMinutes()), uiPollMinutes,
                "Settings quota pollMinutes input disagrees with /api/v1/quota/config");
        assertEquals("1", uiPollStep,
                "BT-74 P1 regression: settings-quota-poll-minutes must use step=1 (not step=5)");
        assertTrue(!uiPollInitiallyInvalid,
                "BT-74 settings-quota-poll-minutes should not be invalid on initial load");
        if (sandboxExercised) {
            assertTrue(sandboxDefaultsVerified,
                    "BT-74 sandbox defaults mismatch (expected enabled=false, sandboxProfile=true, pollMinutes=15, disabled refresh=400)");
            assertTrue(negativeBoundsRejected,
                    "BT-74 negative REST bounds (window=bogus, {}, -1, 181) were not rejected with 400 and zero mutation");
            assertTrue(nonMultipleOfFiveRestAccepted,
                    "BT-74 POST /api/v1/quota/config did not accept non-multiple-of-5 pollMinutes=7");
            assertTrue(uiNonMultipleOfFiveSaved,
                    "BT-74 P1 regression: Settings UI failed to validate and save non-multiple-of-5 pollMinutes");
            assertTrue(yamlSyncVerified,
                    "BT-74 /api/v1/config/yaml did not sync updated instance.quota.pollMinutes");
            assertTrue(invalidOutOfRangeBlocked,
                    "BT-74 invalid pollMinutes=181 did not block Save Settings or mutated persisted config");
            assertTrue(uiRestoreVerified,
                    "BT-74 Settings UI failed to restore initial quota pollMinutes");
        }
        return true;
    }

    private void setFieldValue(final String inputLocator, final String value) {

        final WebElement input = find(inputLocator);
        UiHelper.scrollIntoView(input);
        UiHelper.clickElement(this, input);
        UiHelper.clearInput(this, input);
        input.sendKeys(value, Keys.TAB);
        UiHelper.waitForIdle(this);
    }

    private void restoreConfigViaApiIfNeeded() {

        if (mutatedConfig && null != health && health.isSandbox() && null != initialConfig) {
            try {
                final Map<String, Object> restore = new LinkedHashMap<>();
                restore.put("enabled", initialConfig.enabled());
                restore.put("sampleOnRunEnd", initialConfig.sampleOnRunEnd());
                restore.put("pollMinutes", initialConfig.pollMinutes());
                TeamApiClient.updateQuotaConfigRaw(restore);
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
            mutatedConfig = false;
        }
    }

    private String readVisibleToastText() {

        final StringBuilder sb = new StringBuilder();
        for (final WebElement card : findAll(NOTIFICATION_TOAST, Duration.ZERO)) {
            if (card.isDisplayed()) {
                final String t = safeTrim(card.getText());
                if (!t.isBlank()) {
                    if (!sb.isEmpty()) {
                        sb.append(" | ");
                    }
                    sb.append(t);
                }
            }
        }
        return sb.toString();
    }

    private static boolean isChecked(final WebElement checkbox) {

        return "true".equalsIgnoreCase(String.valueOf(checkbox.getDomProperty("checked")))
                || null != checkbox.getAttribute("checked");
    }

    private static String safeTrim(final String raw) {

        return null == raw ? "" : raw.trim();
    }
}
