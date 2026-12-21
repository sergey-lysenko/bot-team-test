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
import static bot.shared.Locators.SETTINGS_GIT_DRIFT_FIELD;
import static bot.shared.Locators.SETTINGS_GIT_DRIFT_INPUT;
import static bot.shared.Locators.SETTINGS_SAVE_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-70} Workspace Git &amp; Uncommitted-Drift Guardrail settings UI and REST contracts:
 * <ul>
 *     <li>Read-only on live instances: reconciles {@code settings-git-drift-threshold} against
 *         {@code GET /api/v1/git/config} and verifies per-agent {@code GET /api/v1/agents/{ws}/{role}/repo}
 *         payload consistency ({@code gitRepo}, {@code modifiedFiles + untrackedFiles == changedFiles},
 *         {@code driftWarningThreshold}, {@code driftWarning}).</li>
 *     <li>On isolated DEV sandboxes ({@code isSandbox()}): verifies negative REST bounds
 *         ({@code -1}/{@code 501}/{@code {}} -&gt; HTTP {@code 400} with zero mutation), clean-repo
 *         {@code POST /api/v1/agents/{ws}/{role}/repo/audit} {@code 400}, {@code --diff-working-tree}
 *         mutual exclusivity {@code 400}, live UI round-trip ({@code 11} -&gt; Save Settings -&gt;
 *         {@code /api/v1/git/config} &amp; {@code /api/v1/config/yaml} sync), and guaranteed restoration.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class GitDrift extends Leaf {

    private TeamApiClient.HealthSnapshot health;
    private int initialThreshold = -1;
    private boolean sectionAndControlsPresent = false;
    private String uiThreshold = "";
    private boolean agentRepoContractVerified = false;
    private String agentRepoDiagnostic = "";

    private boolean sandboxExercised = false;
    private boolean negativeBoundsRejected = false;
    private boolean cleanAuditRejected = false;
    private boolean diffWorkingTreeExclusivityRejected = false;
    private boolean uiRoundTripVerified = false;
    private boolean yamlSyncVerified = false;
    private boolean uiRestoreVerified = false;
    private boolean mutatedConfig = false;

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        initialThreshold = -1;
        sectionAndControlsPresent = false;
        uiThreshold = "";
        agentRepoContractVerified = false;
        agentRepoDiagnostic = "";
        sandboxExercised = false;
        negativeBoundsRejected = false;
        cleanAuditRejected = false;
        diffWorkingTreeExclusivityRejected = false;
        uiRoundTripVerified = false;
        yamlSyncVerified = false;
        uiRestoreVerified = false;
        mutatedConfig = false;

        UiHelper.dismissOverlays(this);
        final TeamApiClient.ApiResult cfgRes = TeamApiClient.fetchGitConfigRaw();
        if (cfgRes.statusCode() == 200) {
            initialThreshold = TeamApiClient.parseGitConfig(cfgRes.json()).driftWarningThreshold();
        }
        sectionAndControlsPresent = UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "Workspace Git & Drift Guardrail"))
                && UiHelper.isPresentFast(SETTINGS_GIT_DRIFT_FIELD)
                && UiHelper.isPresentFast(SETTINGS_GIT_DRIFT_INPUT);

        final WebElement driftInput = find(SETTINGS_GIT_DRIFT_INPUT);
        UiHelper.scrollIntoView(driftInput);
        uiThreshold = safeTrim(readInput(driftInput));

        // Verify per-agent /api/v1/agents/{ws}/{role}/repo payload consistency
        final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
        String sampleWs = "";
        String sampleRole = "";
        TeamApiClient.AgentRepoSnapshot sampleRepo = null;
        for (final TeamApiClient.WorkspaceSummary ws : workspaces) {
            for (final TeamApiClient.AgentSummary ag : ws.agents()) {
                final int slash = ag.id().indexOf('/');
                if (slash > 0) {
                    sampleWs = ag.id().substring(0, slash);
                    sampleRole = ag.id().substring(slash + 1);
                    final TeamApiClient.ApiResult repoRes = TeamApiClient.fetchAgentRepoRaw(sampleWs, sampleRole);
                    if (repoRes.statusCode() == 200) {
                        sampleRepo = TeamApiClient.parseAgentRepo(repoRes.json());
                    } else {
                        agentRepoDiagnostic = "HTTP " + repoRes.statusCode() + " for " + ag.id();
                    }
                    break;
                }
            }
            if (!sampleWs.isBlank()) {
                break;
            }
        }
        if (null != sampleRepo) {
            final boolean expectedWarn = sampleRepo.gitRepo()
                    && sampleRepo.driftWarningThreshold() > 0
                    && sampleRepo.changedFiles() >= sampleRepo.driftWarningThreshold();
            agentRepoContractVerified = sampleRepo.driftWarningThreshold() == initialThreshold
                    && sampleRepo.changedFiles() == (sampleRepo.modifiedFiles() + sampleRepo.untrackedFiles())
                    && sampleRepo.driftWarning() == expectedWarn;
            if (!agentRepoContractVerified) {
                agentRepoDiagnostic = "sample=" + sampleRepo + ", expectedWarn=" + expectedWarn + ", cfg=" + initialThreshold;
            }
        } else if (sampleWs.isBlank()) {
            agentRepoContractVerified = true;
        }

        if (!health.isSandbox()) {
            return;
        }
        sandboxExercised = true;

        try {
            // 1. Negative REST bounds on /api/v1/git/config (all-or-nothing: zero mutation)
            final int cm1 = TeamApiClient.updateGitConfigRaw(Map.of("driftWarningThreshold", -1)).statusCode();
            final int c501 = TeamApiClient.updateGitConfigRaw(Map.of("driftWarningThreshold", 501)).statusCode();
            final int cEmpty = TeamApiClient.updateGitConfigRaw(Map.of()).statusCode();
            final int afterBad = TeamApiClient.parseGitConfig(TeamApiClient.fetchGitConfigRaw().json()).driftWarningThreshold();
            negativeBoundsRejected = cm1 == 400 && c501 == 400 && cEmpty == 400 && afterBad == initialThreshold;

            // 2. Clean-repo one-click audit returns 400 (no ghost persona)
            if (null != sampleRepo && sampleRepo.gitRepo() && sampleRepo.changedFiles() == 0) {
                final TeamApiClient.ApiResult auditRes = TeamApiClient.auditAgentDirtyTreeRaw(sampleWs, sampleRole);
                cleanAuditRejected = auditRes.statusCode() == 400;
            } else {
                cleanAuditRejected = true;
            }

            // 3. --diff-working-tree mutual exclusivity returns 400 (no ghost persona)
            final TeamApiClient.ApiResult exclRes = TeamApiClient.spawnEphemeralPersonaRaw(Map.of(
                    "role", "qa-bt70-excl",
                    "purpose", "mutual-exclusivity guard",
                    "diffWorkingTree", true,
                    "diffRef", "HEAD~1..HEAD"
            ));
            diffWorkingTreeExclusivityRejected = exclRes.statusCode() == 400;

            // 4. UI round-trip: change drift threshold -> targetVal (11 or 12) -> Save Settings -> verify REST + YAML
            final int targetVal = initialThreshold == 11 ? 12 : 11;
            mutatedConfig = true;
            setFieldValue(SETTINGS_GIT_DRIFT_INPUT, String.valueOf(targetVal));
            final boolean fieldInvalid = "true".equalsIgnoreCase(
                    String.valueOf(find(SETTINGS_GIT_DRIFT_FIELD).getDomProperty("invalid")));

            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Existing toast to clear before Save Settings",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.scrollIntoView(find(SETTINGS_SAVE_BUTTON));
            UiHelper.clickVisible(this, SETTINGS_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Git drift threshold UI value to persist", () -> {
                final TeamApiClient.ApiResult r = TeamApiClient.fetchGitConfigRaw();
                return r.statusCode() == 200
                        && TeamApiClient.parseGitConfig(r.json()).driftWarningThreshold() == targetVal;
            });
            UiHelper.waitForIdle(this);
            uiRoundTripVerified = !fieldInvalid
                    && TeamApiClient.parseGitConfig(TeamApiClient.fetchGitConfigRaw().json()).driftWarningThreshold() == targetVal;

            final TeamApiClient.ApiResult yamlRes = TeamApiClient.fetchConfigYamlRaw();
            yamlSyncVerified = yamlRes.statusCode() == 200
                    && yamlRes.body().contains("git:")
                    && yamlRes.body().contains("driftWarningThreshold: " + targetVal);

            // 5. Restore UI value back to initialThreshold and Save Settings
            setFieldValue(SETTINGS_GIT_DRIFT_INPUT, String.valueOf(initialThreshold));
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Settings saved toast to clear before restoring drift threshold",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.scrollIntoView(find(SETTINGS_SAVE_BUTTON));
            UiHelper.clickVisible(this, SETTINGS_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Git drift threshold UI default to restore", () -> {
                final TeamApiClient.ApiResult r = TeamApiClient.fetchGitConfigRaw();
                return r.statusCode() == 200
                        && TeamApiClient.parseGitConfig(r.json()).driftWarningThreshold() == initialThreshold;
            });
            UiHelper.waitForIdle(this);
            uiRestoreVerified = TeamApiClient.parseGitConfig(TeamApiClient.fetchGitConfigRaw().json()).driftWarningThreshold()
                    == initialThreshold;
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

        return UiHelper.isPresentFast(SETTINGS_GIT_DRIFT_INPUT);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(sectionAndControlsPresent, "BT-70 Settings 'Workspace Git & Drift Guardrail' section or field missing");
        assertTrue(initialThreshold >= 0, "GET /api/v1/git/config did not return a valid driftWarningThreshold");
        assertEquals(String.valueOf(initialThreshold), uiThreshold,
                "Settings git drift threshold input disagrees with /api/v1/git/config");
        assertTrue(agentRepoContractVerified,
                "BT-70 /api/v1/agents/{ws}/{role}/repo payload contract failed: " + agentRepoDiagnostic);
        if (sandboxExercised) {
            assertTrue(negativeBoundsRejected,
                    "BT-70 /api/v1/git/config did not reject invalid bounds (-1, 501, {}) with 400 and zero mutation");
            assertTrue(cleanAuditRejected,
                    "BT-70 POST /api/v1/agents/{ws}/{role}/repo/audit did not reject clean working tree with 400");
            assertTrue(diffWorkingTreeExclusivityRejected,
                    "BT-70 POST /api/v1/personas/spawn did not reject mutually exclusive diffWorkingTree + diffRef with 400");
            assertTrue(uiRoundTripVerified,
                    "BT-70 Settings UI git drift threshold save did not persist cleanly");
            assertTrue(yamlSyncVerified,
                    "BT-70 /api/v1/config/yaml did not reflect updated git.driftWarningThreshold");
            assertTrue(uiRestoreVerified,
                    "BT-70 Settings UI failed to restore initial git drift threshold");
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

        if (mutatedConfig && null != health && health.isSandbox() && initialThreshold >= 0) {
            try {
                TeamApiClient.updateGitConfigRaw(Map.of("driftWarningThreshold", initialThreshold));
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
            mutatedConfig = false;
        }
    }

    private static String safeTrim(final String raw) {

        return null == raw ? "" : raw.trim();
    }
}
