package bot.tree.workspace;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;

import static bot.shared.Locators.DIALOG_BUTTON;
import static bot.shared.Locators.LIGHTS_OUT_AGENTS_LIST;
import static bot.shared.Locators.LIGHTS_OUT_AGENT_CHECKBOX;
import static bot.shared.Locators.LIGHTS_OUT_BUTTON;
import static bot.shared.Locators.LIGHTS_OUT_COMMIT_AGENTS;
import static bot.shared.Locators.LIGHTS_OUT_COMMIT_MSG;
import static bot.shared.Locators.LIGHTS_OUT_COMMIT_TOGGLE;
import static bot.shared.Locators.LIGHTS_OUT_DIALOG;
import static bot.shared.Locators.LIGHTS_OUT_DIRTY_REPOS;
import static bot.shared.Locators.LIGHTS_OUT_EXPORT_SQL;
import static bot.shared.Locators.LIGHTS_OUT_GEN_SNAPSHOT;
import static bot.shared.Locators.LIGHTS_OUT_INCLUDE_SQL_GIT;
import static bot.shared.Locators.LIGHTS_OUT_NOTE;
import static bot.shared.Locators.LIGHTS_OUT_OPEN_PRINT;
import static bot.shared.Locators.LIGHTS_OUT_RUN_BUTTON;
import static bot.shared.Locators.LIGHTS_OUT_SNAPSHOT_NAME;
import static bot.shared.Locators.LIGHTS_OUT_WAIT_ALL;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of the {@code 🌙 Lights Out!} fleet checkpoint &amp; collective snapshot modal:
 * opens from the drawer footer, reconciles persona checkboxes and default selection against
 * {@code GET /api/v1/fleet/lights-out}, verifies snapshot name, {@code WAITING_FOR_WORK} barrier toggle,
 * collective snapshot / print / SQL / git checkbox dependencies, and {@code /api/v1/snapshots} +
 * {@code /api/print/snapshot/{name}} HTTP contracts — closing cleanly without triggering any LLM run or commit.
 */
@SuppressWarnings("unused")
public class LightsOutModal extends Leaf {

    private TeamApiClient.LightsOutPreviewSnapshot apiPreview;
    private TeamApiClient.SnapshotsListSnapshot apiSnapshots;
    private boolean dialogOpened = false;
    private int checkboxCount = 0;
    private int initialCheckedCount = -1;
    private int expectedDefaultChecked = 0;
    private int checkedAfterAll = -1;
    private int checkedAfterNone = -1;
    private int checkedAfterActiveOnly = -1;
    private boolean snapshotControlsPresent = false;
    private boolean snapshotNamePrefilled = false;
    private boolean waitAllDefaultChecked = false;
    private boolean openPrintDependencyVerified = false;
    private boolean includeSqlDependencyVerified = false;
    private boolean commitSectionInitiallyHidden = false;
    private boolean commitSectionVisibleAfterToggle = false;
    private boolean commitMessagePrefilled = false;
    private boolean snapshotsEndpointsVerified = false;
    private boolean coreControlsPresent = false;
    private boolean dialogClosed = false;

    @Override
    public final void action() throws SafeguardException {

        dialogOpened = false;
        checkboxCount = 0;
        initialCheckedCount = -1;
        checkedAfterAll = -1;
        checkedAfterNone = -1;
        checkedAfterActiveOnly = -1;
        snapshotControlsPresent = false;
        snapshotNamePrefilled = false;
        waitAllDefaultChecked = false;
        openPrintDependencyVerified = false;
        includeSqlDependencyVerified = false;
        commitSectionInitiallyHidden = false;
        commitSectionVisibleAfterToggle = false;
        commitMessagePrefilled = false;
        snapshotsEndpointsVerified = false;
        coreControlsPresent = false;
        dialogClosed = false;

        UiHelper.dismissOverlays(this);
        UiHelper.ensureDrawerOpen(this);
        apiPreview = TeamApiClient.fetchLightsOutPreview();
        apiSnapshots = TeamApiClient.fetchSnapshots();
        expectedDefaultChecked = (int) apiPreview.agents().stream()
                .filter(TeamApiClient.LightsOutAgentCandidate::defaultSelected)
                .count();

        final TeamApiClient.ApiResult missingMd = TeamApiClient.fetchSnapshotMarkdownRaw("nonexistent-qa-probe");
        final TeamApiClient.ApiResult missingPrint = TeamApiClient.fetchPrintSnapshotRaw("nonexistent-qa-probe");
        snapshotsEndpointsVerified = !apiSnapshots.snapshotDir().isBlank()
                && missingMd.statusCode() == 404
                && missingPrint.statusCode() == 404;

        UiHelper.clickVisible(this, LIGHTS_OUT_BUTTON);
        dialogOpened = UiHelper.waitForPresence(this, LIGHTS_OUT_DIALOG);
        UiHelper.waitForIdle(this);
        UiHelper.assertOpenedDialogWithinViewport("Lights Out modal");

        coreControlsPresent = UiHelper.isPresentFast(LIGHTS_OUT_AGENTS_LIST)
                && UiHelper.isPresentFast(LIGHTS_OUT_NOTE)
                && UiHelper.isPresentFast(LIGHTS_OUT_COMMIT_TOGGLE)
                && UiHelper.isPresentFast(LIGHTS_OUT_RUN_BUTTON);

        snapshotControlsPresent = UiHelper.isPresentFast(LIGHTS_OUT_SNAPSHOT_NAME)
                && UiHelper.isPresentFast(LIGHTS_OUT_WAIT_ALL)
                && UiHelper.isPresentFast(LIGHTS_OUT_GEN_SNAPSHOT)
                && UiHelper.isPresentFast(LIGHTS_OUT_OPEN_PRINT)
                && UiHelper.isPresentFast(LIGHTS_OUT_EXPORT_SQL)
                && UiHelper.isPresentFast(LIGHTS_OUT_INCLUDE_SQL_GIT);

        final String snapVal = find(LIGHTS_OUT_SNAPSHOT_NAME).getDomProperty("value");
        snapshotNamePrefilled = null != snapVal && snapVal.startsWith("snapshot-");
        waitAllDefaultChecked = isChecked(find(LIGHTS_OUT_WAIT_ALL));

        // Dependency 1: unchecking Generate Snapshot disables & unchecks Open Print View
        final boolean openPrintInitiallyEnabled = isChecked(find(LIGHTS_OUT_GEN_SNAPSHOT))
                && !isDisabled(find(LIGHTS_OUT_OPEN_PRINT));
        UiHelper.clickVisible(this, LIGHTS_OUT_GEN_SNAPSHOT);
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Open Print View to disable when Generate Snapshot is unchecked",
                () -> isDisabled(find(LIGHTS_OUT_OPEN_PRINT)) && !isChecked(find(LIGHTS_OUT_OPEN_PRINT)));
        final boolean openPrintDisabledWhenOff = isDisabled(find(LIGHTS_OUT_OPEN_PRINT))
                && !isChecked(find(LIGHTS_OUT_OPEN_PRINT));
        UiHelper.clickVisible(this, LIGHTS_OUT_GEN_SNAPSHOT);
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Open Print View to re-enable when Generate Snapshot is checked",
                () -> !isDisabled(find(LIGHTS_OUT_OPEN_PRINT)));
        openPrintDependencyVerified = openPrintInitiallyEnabled && openPrintDisabledWhenOff
                && !isDisabled(find(LIGHTS_OUT_OPEN_PRINT));

        // Verify optional repo checkpoint commit section & Include SQL into git dependency
        commitSectionInitiallyHidden = !UiHelper.isDisplayedFast(LIGHTS_OUT_COMMIT_MSG);
        final boolean includeSqlInitiallyDisabled = isDisabled(find(LIGHTS_OUT_INCLUDE_SQL_GIT));
        UiHelper.clickVisible(this, LIGHTS_OUT_COMMIT_TOGGLE);
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Repo checkpoint options to expand",
                () -> UiHelper.isDisplayedFast(LIGHTS_OUT_COMMIT_MSG)
                        && UiHelper.isDisplayedFast(LIGHTS_OUT_COMMIT_AGENTS)
                        && UiHelper.isDisplayedFast(LIGHTS_OUT_DIRTY_REPOS));
        commitSectionVisibleAfterToggle = UiHelper.isDisplayedFast(LIGHTS_OUT_COMMIT_MSG)
                && UiHelper.isDisplayedFast(LIGHTS_OUT_COMMIT_AGENTS)
                && UiHelper.isDisplayedFast(LIGHTS_OUT_DIRTY_REPOS);
        final String defaultMsg = find(LIGHTS_OUT_COMMIT_MSG).getDomProperty("value");
        commitMessagePrefilled = null != defaultMsg && defaultMsg.startsWith("chore: lights-out checkpoint");

        // Dependency 2: Include SQL into git unlocks only when BOTH Commit to Git AND Export SQL are checked
        UiHelper.clickVisible(this, LIGHTS_OUT_EXPORT_SQL);
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Include SQL into git to enable when git commit + export SQL checked",
                () -> !isDisabled(find(LIGHTS_OUT_INCLUDE_SQL_GIT)));
        includeSqlDependencyVerified = includeSqlInitiallyDisabled && !isDisabled(find(LIGHTS_OUT_INCLUDE_SQL_GIT));

        final List<WebElement> checkboxes = findAll(LIGHTS_OUT_AGENT_CHECKBOX, Duration.ZERO);
        checkboxCount = checkboxes.size();
        initialCheckedCount = countChecked(checkboxes);

        // Exercise Select All -> None -> Active Only
        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Select All"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "All Lights Out persona checkboxes to check",
                () -> countChecked(findAll(LIGHTS_OUT_AGENT_CHECKBOX, Duration.ZERO)) == checkboxCount);
        checkedAfterAll = countChecked(findAll(LIGHTS_OUT_AGENT_CHECKBOX, Duration.ZERO));

        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "None"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "All Lights Out persona checkboxes to clear",
                () -> countChecked(findAll(LIGHTS_OUT_AGENT_CHECKBOX, Duration.ZERO)) == 0);
        checkedAfterNone = countChecked(findAll(LIGHTS_OUT_AGENT_CHECKBOX, Duration.ZERO));

        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Active Only"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Lights Out Active Only selection to restore",
                () -> countChecked(findAll(LIGHTS_OUT_AGENT_CHECKBOX, Duration.ZERO)) == expectedDefaultChecked);
        checkedAfterActiveOnly = countChecked(findAll(LIGHTS_OUT_AGENT_CHECKBOX, Duration.ZERO));

        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Close"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Lights Out dialog to close",
                () -> !UiHelper.hasOpenedDialog());
        UiHelper.waitForIdle(this);
        UiHelper.closeOverlayDrawerIfOpen(this);
        dialogClosed = !UiHelper.hasOpenedDialog();
    }

    @Override
    public final void finals() {

        UiHelper.dismissOverlays(this);
        UiHelper.closeOverlayDrawerIfOpen(this);
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(LIGHTS_OUT_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(dialogOpened, "Lights Out modal did not open from drawer footer");
        assertTrue(coreControlsPresent, "Lights Out modal missing core list/note/commit/run controls");
        assertTrue(snapshotControlsPresent, "Lights Out modal missing collective snapshot / barrier / SQL controls");
        assertTrue(snapshotNamePrefilled, "Lights Out snapshot name was not pre-filled with snapshot-* timestamp");
        assertTrue(waitAllDefaultChecked, "Lights Out WAITING_FOR_WORK barrier checkbox should default to checked");
        assertTrue(openPrintDependencyVerified, "Open Print View did not disable/enable with Generate Snapshot checkbox");
        assertTrue(includeSqlDependencyVerified, "Include SQL in git did not unlock when Commit + Export SQL checked");
        assertTrue(snapshotsEndpointsVerified, "Collective snapshot API / print 404 endpoints failed contract check");
        assertEquals(apiPreview.agents().size(), checkboxCount,
                "Lights Out persona checkbox count disagrees with GET /api/v1/fleet/lights-out");
        assertEquals(expectedDefaultChecked, initialCheckedCount,
                "Lights Out initial defaultSelected checkbox count disagrees with API preview");
        assertEquals(checkboxCount, checkedAfterAll, "'Select All' did not check every persona");
        assertEquals(0, checkedAfterNone, "'None' did not uncheck every persona");
        assertEquals(expectedDefaultChecked, checkedAfterActiveOnly,
                "'Active Only' did not restore default active selection");
        assertTrue(commitSectionInitiallyHidden, "Repo checkpoint details should be hidden until toggled on");
        assertTrue(commitSectionVisibleAfterToggle, "Toggling repo checkpoint did not reveal commit controls");
        assertTrue(commitMessagePrefilled, "Repo checkpoint commit message was not pre-filled");
        assertTrue(dialogClosed, "Lights Out modal did not close cleanly");
        return true;
    }

    private static boolean isChecked(final WebElement cb) {

        return "true".equalsIgnoreCase(cb.getDomProperty("checked")) || null != cb.getAttribute("checked");
    }

    private static boolean isDisabled(final WebElement el) {

        return "true".equalsIgnoreCase(el.getDomProperty("disabled")) || null != el.getAttribute("disabled");
    }

    private static int countChecked(final List<WebElement> checkboxes) {

        int count = 0;
        for (final WebElement cb : checkboxes) {
            if (isChecked(cb)) {
                count++;
            }
        }
        return count;
    }
}
