package bot.tree.teamAdmin;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

import static bot.shared.Locators.DIALOG_BUTTON;
import static bot.shared.Locators.DIALOG_BY_HEADER;
import static bot.shared.Locators.EXPORT_CONFIG_COPY_PROMPTS;
import static bot.shared.Locators.EXPORT_CONFIG_SUBMIT_BUTTON;
import static bot.shared.Locators.EXPORT_CONFIG_TARGET_INPUT;
import static bot.shared.Locators.EXPORT_CONFIG_YAML_PREVIEW;
import static bot.shared.Locators.SYNC_CONFIG_BUTTON;
import static bot.shared.Locators.TEAM_EXPORT_CONFIG_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-22} declarative {@code team.yaml} config layer on {@code /team}:
 * reconciles {@code GET /api/v1/config/status} and {@code GET /api/v1/config/yaml} (zero secrets),
 * opens the {@code Declarative Config (team.yaml)} dialog read-only (checking viewport bounds,
 * pre-filled target path, read-only YAML preview parity, and Close cleanup), and — on isolated
 * DEV sandboxes — verifies {@code POST /api/v1/config/export} rejects core-repo and outside-sandbox
 * targets with HTTP {@code 400}.
 */
@SuppressWarnings("unused")
public class ConfigDialog extends Leaf {

    private static final Pattern SECRET_PATTERN = Pattern.compile(
            "(?mi)(ATATT[A-Za-z0-9_\\-:=+/.]{20,}|^\\s*(?:jira[_.-]?api[_.-]?token|apiToken|jira[_.-]?username|clientSecret|refreshToken|gemini[_.-]?api[_.-]?key|password)\\s*:)");

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.ConfigStatusSnapshot apiStatus;
    private TeamApiClient.ApiResult apiYaml;
    private boolean dialogOpened = false;
    private boolean controlsPresent = false;
    private boolean syncButtonVisible = false;
    private String targetFieldValue = "";
    private String previewYaml = "";
    private boolean dialogClosedCleanly = false;
    private boolean sandboxContainmentVerified = true;

    @Override
    public final void action() throws SafeguardException {

        dialogOpened = false;
        controlsPresent = false;
        syncButtonVisible = false;
        targetFieldValue = "";
        previewYaml = "";
        dialogClosedCleanly = false;
        sandboxContainmentVerified = true;

        UiHelper.dismissOverlays(this);
        health = TeamApiClient.fetchHealth();
        apiStatus = TeamApiClient.fetchConfigStatus();
        apiYaml = TeamApiClient.fetchConfigYamlRaw();

        UiHelper.clickVisible(this, TEAM_EXPORT_CONFIG_BUTTON);
        dialogOpened = UiHelper.waitForPresence(this, descriptor(DIALOG_BY_HEADER, "Declarative Config"));
        UiHelper.waitForIdle(this);
        UiHelper.assertOpenedDialogWithinViewport("Declarative Config dialog");

        controlsPresent = UiHelper.isPresentFast(EXPORT_CONFIG_TARGET_INPUT)
                && UiHelper.isPresentFast(EXPORT_CONFIG_COPY_PROMPTS)
                && UiHelper.isPresentFast(EXPORT_CONFIG_SUBMIT_BUTTON)
                && UiHelper.isPresentFast(EXPORT_CONFIG_YAML_PREVIEW)
                && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Close"));
        syncButtonVisible = UiHelper.isDisplayedFast(SYNC_CONFIG_BUTTON);

        if (UiHelper.isPresentFast(EXPORT_CONFIG_TARGET_INPUT)) {
            targetFieldValue = readInput(find(EXPORT_CONFIG_TARGET_INPUT));
        }
        if (UiHelper.isPresentFast(EXPORT_CONFIG_YAML_PREVIEW)) {
            previewYaml = readInput(find(EXPORT_CONFIG_YAML_PREVIEW));
        }

        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Close"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Declarative Config dialog to close",
                () -> !UiHelper.hasOpenedDialog());
        UiHelper.waitForIdle(this);
        dialogClosedCleanly = !UiHelper.hasOpenedDialog();

        if (health.isSandbox()) {
            boolean allRejected = true;
            for (final String unsafeTarget : List.of("./config", ".", "./src")) {
                final TeamApiClient.ApiResult res = TeamApiClient.exportConfigRaw(unsafeTarget, false);
                if (res.statusCode() != 400) {
                    allRejected = false;
                }
            }
            sandboxContainmentVerified = allRejected;
        }
    }

    @Override
    public final void finals() {

        UiHelper.dismissOverlays(this);
    }

    @Override
    public final boolean fits() {

        return UiHelper.isDisplayedFast(TEAM_EXPORT_CONFIG_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(null != apiStatus && !apiStatus.configDir().isBlank(),
                "GET /api/v1/config/status returned blank configDir");
        assertTrue(null != apiYaml && apiYaml.is2xx() && apiYaml.body().contains("schemaVersion: 1"),
                "GET /api/v1/config/yaml did not return HTTP 200 schemaVersion: 1 YAML");
        assertTrue(!SECRET_PATTERN.matcher(apiYaml.body()).find(),
                "Security violation: GET /api/v1/config/yaml leaked a secret pattern");

        assertTrue(dialogOpened, "Declarative Config (team.yaml) dialog did not open");
        assertTrue(controlsPresent, "Declarative Config dialog missing expected fields or buttons");
        assertEquals(apiStatus.teamYamlExists(), syncButtonVisible,
                "Reload from team.yaml button visibility disagrees with /api/v1/config/status teamYamlExists");
        assertTrue(null != targetFieldValue && !targetFieldValue.isBlank(),
                "Export Target Directory field should be pre-filled");
        if (health.isSandbox()) {
            assertTrue(!apiStatus.writeBackActive(),
                    "BT-22 sandbox invariant violated: writeBackActive must be false in dev/sandbox profile");
            assertTrue(targetFieldValue.endsWith("/config-export") || targetFieldValue.endsWith("\\config-export"),
                    "Expected sandbox default export target under <BOT_TEAM_DATA_DIR>/config-export, got: " + targetFieldValue);
            assertTrue(sandboxContainmentVerified,
                    "BT-22 sandbox containment violated: POST /api/v1/config/export must reject ./config, ., and ./src with HTTP 400");
        } else {
            assertEquals(apiStatus.configDir(), targetFieldValue.trim(),
                    "Default export target on non-sandbox instance should match configDir");
        }

        final String normApiYaml = apiYaml.body().replace("\r\n", "\n").trim();
        final String normPreviewYaml = (previewYaml == null ? "" : previewYaml).replace("\r\n", "\n").trim();
        assertEquals(normApiYaml, normPreviewYaml,
                "Declarative Config dialog YAML preview disagrees with GET /api/v1/config/yaml");
        assertTrue(!SECRET_PATTERN.matcher(normPreviewYaml).find(),
                "Security violation: Declarative Config dialog YAML preview leaked a secret pattern");
        assertTrue(dialogClosedCleanly, "Declarative Config dialog remained open after Close");
        return true;
    }
}
