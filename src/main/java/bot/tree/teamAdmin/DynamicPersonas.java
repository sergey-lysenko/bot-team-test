package bot.tree.teamAdmin;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.JavascriptExecutor;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;

import static bot.shared.Locators.DIALOG_BUTTON;
import static bot.shared.Locators.DIALOG_BY_HEADER;
import static bot.shared.Locators.NAV_PENDING_PROPOSALS_BADGE;
import static bot.shared.Locators.PROPOSAL_REJECT_BUTTON;
import static bot.shared.Locators.PROPOSAL_REVIEW_BUTTON;
import static bot.shared.Locators.SPAWN_NAME_INPUT;
import static bot.shared.Locators.SPAWN_PURPOSE_INPUT;
import static bot.shared.Locators.SPAWN_ROLE_INPUT;
import static bot.shared.Locators.SPAWN_SUBMIT_BUTTON;
import static bot.shared.Locators.TEAM_PROPOSALS_GRID;
import static bot.shared.Locators.TEAM_PROPOSALS_SECTION;
import static bot.shared.Locators.TEAM_QUOTA_PILL;
import static bot.shared.Locators.TEAM_SPAWN_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-16} Phase 2 Dynamic Persona Creation &amp; {@code BT-17} sandbox memory isolation on {@code /team}:
 * reconciles the ephemeral quota pill against {@code GET /api/v1/personas}, verifies the
 * {@code Spawn Specialist} and quota modals cleanly, and — on isolated DEV sandboxes ({@code isSandbox()}) —
 * exercises BOTH Tier 1 ephemeral specialist lifecycle (spawn → {@code BT-17} {@code data-dev/memories/} isolation
 * check → live {@code @Push} quota update → retire cleanup) and Tier 2 permanent persona proposal approval queue
 * (propose → UI badge &amp; approval buttons → reject cleanup).
 */
@SuppressWarnings("unused")
public class DynamicPersonas extends Leaf {

    private TeamApiClient.PersonasOverviewSnapshot apiOverview;
    private String quotaPillText = "";
    private boolean spawnDialogVerified = false;
    private boolean quotaDialogVerified = false;

    private boolean sandboxExercised = false;
    private boolean ephemeralSpawnIsolated = false;
    private boolean ephemeralQuotaPushVerified = false;
    private boolean ephemeralRetireRestored = false;
    private boolean proposalLiveRendered = false;
    private boolean navBadgeVisible = false;
    private int pendingAfterReject = -1;

    private String spawnedRole = "";
    private boolean retiredSpawned = false;
    private String createdProposalId = "";
    private boolean rejectedProposal = false;

    @Override
    public final void action() throws SafeguardException {

        quotaPillText = "";
        spawnDialogVerified = false;
        quotaDialogVerified = false;
        sandboxExercised = false;
        ephemeralSpawnIsolated = false;
        ephemeralQuotaPushVerified = false;
        ephemeralRetireRestored = false;
        proposalLiveRendered = false;
        navBadgeVisible = false;
        pendingAfterReject = -1;
        spawnedRole = "";
        retiredSpawned = false;
        createdProposalId = "";
        rejectedProposal = false;

        UiHelper.dismissOverlays(this);
        apiOverview = TeamApiClient.fetchPersonasOverview();
        quotaPillText = find(TEAM_QUOTA_PILL).getText().trim();

        // 1. Open and cancel Spawn Ephemeral Activity Specialist modal (read-only)
        UiHelper.clickVisible(this, TEAM_SPAWN_BUTTON);
        final boolean spawnOpened = UiHelper.waitForPresence(this, descriptor(DIALOG_BY_HEADER, "Spawn Ephemeral"));
        UiHelper.waitForIdle(this);
        spawnDialogVerified = spawnOpened
                && UiHelper.isPresentFast(SPAWN_ROLE_INPUT)
                && UiHelper.isPresentFast(SPAWN_NAME_INPUT)
                && UiHelper.isPresentFast(SPAWN_PURPOSE_INPUT)
                && UiHelper.isPresentFast(SPAWN_SUBMIT_BUTTON);
        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Cancel"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Spawn Specialist dialog to close",
                () -> !UiHelper.hasOpenedDialog());
        UiHelper.waitForIdle(this);

        // 2. Open and cancel Ephemeral Specialist Quota modal (read-only)
        UiHelper.clickVisible(this, TEAM_QUOTA_PILL);
        quotaDialogVerified = UiHelper.waitForPresence(this, descriptor(DIALOG_BY_HEADER, "Ephemeral Specialist Quota"));
        UiHelper.waitForIdle(this);
        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Cancel"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Quota dialog to close",
                () -> !UiHelper.hasOpenedDialog());
        UiHelper.waitForIdle(this);

        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        if (!health.isSandbox()) {
            return;
        }
        sandboxExercised = true;

        try {
            // 3. Tier 1: Spawn ephemeral specialist -> verify BT-17 memory isolation under data-dev/memories/ -> retire
            final long suffix = System.currentTimeMillis() % 100000;
            spawnedRole = "qa-bt17-" + suffix;
            final TeamApiClient.ApiResult spawnRes = TeamApiClient.spawnEphemeralPersonaRaw(
                    "activities", spawnedRole, "QaSpecialist",
                    "BT-16/BT-17 sandbox isolation verification", "plan", "user");
            assertTrue(spawnRes.is2xx(), "Failed to spawn ephemeral specialist: HTTP " + spawnRes.statusCode() + " " + spawnRes.body());
            final String memFile = spawnRes.json().path("agent").path("memoryFile").asText("");
            final String cwd = spawnRes.json().path("agent").path("cwd").asText("");
            ephemeralSpawnIsolated = !memFile.isBlank()
                    && !memFile.startsWith("data/memories/")
                    && !memFile.startsWith("./data/memories/")
                    && memFile.contains("memories/")
                    && !cwd.isBlank()
                    && !cwd.startsWith("data/dynamic-workspaces/");

            final String expectedElevatedRatio = (apiOverview.activeEphemeralCount() + 1) + "/" + apiOverview.maxEphemeral();
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Quota pill to reflect spawned ephemeral specialist via @Push",
                    () -> find(TEAM_QUOTA_PILL).getText().contains(expectedElevatedRatio));
            ephemeralQuotaPushVerified = find(TEAM_QUOTA_PILL).getText().contains(expectedElevatedRatio);

            final TeamApiClient.ApiResult retireRes = TeamApiClient.retirePersonaRaw(
                    "activities", spawnedRole, "user", "QA BT-16/BT-17 cleanup");
            retiredSpawned = retireRes.is2xx();
            final String expectedBaselineRatio = apiOverview.activeEphemeralCount() + "/" + apiOverview.maxEphemeral();
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Quota pill to restore after retiring ephemeral specialist",
                    () -> find(TEAM_QUOTA_PILL).getText().contains(expectedBaselineRatio));
            ephemeralRetireRestored = retiredSpawned
                    && TeamApiClient.fetchPersonasOverview().activeEphemeralCount() == apiOverview.activeEphemeralCount();

            // 4. Tier 2: Submit permanent persona proposal -> verify live @Push UI & drawer badge -> reject cleanup
            final String roleSlug = "QA_AUDIT_" + (suffix % 10000);
            final TeamApiClient.ApiResult propRes = TeamApiClient.proposePermanentPersonaRaw(
                    "alpha-lab", false, "", roleSlug, "HypatiaQA",
                    "BT-16 approval queue E2E verification", "alpha-lab/dev");
            assertTrue(propRes.is2xx(), "Failed to create persona proposal: HTTP " + propRes.statusCode() + " " + propRes.body());
            createdProposalId = propRes.json().path("id").asText("");
            assertTrue(!createdProposalId.isBlank(), "Created persona proposal returned blank id");

            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Proposals section and review/reject buttons to appear via @Push",
                    () -> UiHelper.isDisplayedFast(TEAM_PROPOSALS_SECTION)
                            && UiHelper.isPresentFast(PROPOSAL_REVIEW_BUTTON)
                            && UiHelper.isPresentFast(PROPOSAL_REJECT_BUTTON)
                            && find(TEAM_QUOTA_PILL).getText().contains("pending"));
            scrollProposalsGridToRight();
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Proposal review/reject action buttons to become visible in grid",
                    () -> UiHelper.isDisplayedFast(PROPOSAL_REVIEW_BUTTON)
                            && UiHelper.isDisplayedFast(PROPOSAL_REJECT_BUTTON));
            proposalLiveRendered = UiHelper.isDisplayedFast(TEAM_PROPOSALS_SECTION)
                    && UiHelper.isDisplayedFast(PROPOSAL_REVIEW_BUTTON)
                    && UiHelper.isDisplayedFast(PROPOSAL_REJECT_BUTTON);

            UiHelper.ensureDrawerOpen(this);
            try {
                UiHelper.waitUntil(this, Duration.ofSeconds(5), "Drawer nav-pending-proposals-badge to become visible",
                        () -> UiHelper.isDisplayedFast(NAV_PENDING_PROPOSALS_BADGE));
                navBadgeVisible = true;
            } catch (final org.openqa.selenium.TimeoutException ignored) {
                navBadgeVisible = false;
            }
            UiHelper.closeOverlayDrawerIfOpen(this);

            final TeamApiClient.ApiResult rejRes = TeamApiClient.rejectPersonaProposalRaw(
                    createdProposalId, "QA BT-16 automated verification cleanup");
            rejectedProposal = rejRes.is2xx();
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Pending proposal count to return to baseline",
                    () -> TeamApiClient.fetchPersonasOverview().pendingProposalCount() == apiOverview.pendingProposalCount());
            pendingAfterReject = TeamApiClient.fetchPersonasOverview().pendingProposalCount();
        } finally {
            cleanupSandboxArtifacts();
        }
    }

    @Override
    public final void finals() {

        UiHelper.dismissOverlays(this);
        UiHelper.closeOverlayDrawerIfOpen(this);
        cleanupSandboxArtifacts();
    }

    private void scrollProposalsGridToRight() {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js
                && UiHelper.isPresentFast(TEAM_PROPOSALS_GRID)) {
            js.executeScript(
                    "const g = arguments[0];"
                            + "const t = g && g.shadowRoot && g.shadowRoot.querySelector('#table');"
                            + "if (t) { t.scrollLeft = t.scrollWidth; }",
                    find(TEAM_PROPOSALS_GRID));
        }
    }

    private void cleanupSandboxArtifacts() {

        if (!spawnedRole.isBlank() && !retiredSpawned) {
            try {
                retiredSpawned = TeamApiClient.retirePersonaRaw("activities", spawnedRole, "user", "QA finals cleanup").is2xx();
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
        if (!createdProposalId.isBlank() && !rejectedProposal) {
            try {
                rejectedProposal = TeamApiClient.rejectPersonaProposalRaw(createdProposalId, "QA finals cleanup").is2xx();
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(TEAM_QUOTA_PILL) && UiHelper.isPresentFast(TEAM_SPAWN_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        final String expectedRatio = apiOverview.activeEphemeralCount() + "/" + apiOverview.maxEphemeral();
        assertTrue(quotaPillText.contains(expectedRatio),
                "Ephemeral quota pill '" + quotaPillText + "' disagrees with GET /api/v1/personas (" + expectedRatio + ")");
        assertTrue(spawnDialogVerified, "Spawn Ephemeral Activity Specialist modal missing expected inputs/button");
        assertTrue(quotaDialogVerified, "Dynamic Ephemeral Specialist Quota modal did not open cleanly");
        if (sandboxExercised) {
            assertTrue(ephemeralSpawnIsolated,
                    "BT-17 regression: spawned ephemeral specialist memoryFile/cwd leaked outside sandbox data-dir");
            assertTrue(ephemeralQuotaPushVerified,
                    "Quota pill did not increment live via @Push after spawning ephemeral specialist");
            assertTrue(ephemeralRetireRestored,
                    "Retiring ephemeral specialist did not restore active ephemeral quota count");
            assertTrue(proposalLiveRendered, "Pending permanent persona proposal did not render live via @Push");
            assertTrue(navBadgeVisible, "Drawer nav-pending-proposals-badge did not appear for pending proposal");
            assertEquals(apiOverview.pendingProposalCount(), pendingAfterReject,
                    "Rejecting test persona proposal did not restore pending proposal count");
        }
        return true;
    }
}
