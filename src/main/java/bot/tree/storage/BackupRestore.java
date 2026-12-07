package bot.tree.storage;

import bot.shared.util.GridHelper;
import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static bot.shared.Locators.DIALOG_BUTTON;
import static bot.shared.Locators.DIALOG_BY_HEADER;
import static bot.shared.Locators.NOTIFICATION_TOAST;
import static bot.shared.Locators.STORAGE_BACKUPS_GRID;
import static bot.shared.Locators.STORAGE_BACKUP_CRON;
import static bot.shared.Locators.STORAGE_BACKUP_DRIVE_FOLDER;
import static bot.shared.Locators.STORAGE_BACKUP_FIRST_DELETE_BUTTON;
import static bot.shared.Locators.STORAGE_BACKUP_FIRST_RESTORE_BUTTON;
import static bot.shared.Locators.STORAGE_BACKUP_GOOGLE_BAR;
import static bot.shared.Locators.STORAGE_BACKUP_GOOGLE_CONNECT_BUTTON;
import static bot.shared.Locators.STORAGE_BACKUP_GOOGLE_PILL;
import static bot.shared.Locators.STORAGE_BACKUP_INCLUDE_RUNS;
import static bot.shared.Locators.STORAGE_BACKUP_KEEP_COUNT;
import static bot.shared.Locators.STORAGE_BACKUP_LOCAL_DIR;
import static bot.shared.Locators.STORAGE_BACKUP_NOW_BUTTON;
import static bot.shared.Locators.STORAGE_BACKUP_ON_LIGHTS_OUT;
import static bot.shared.Locators.STORAGE_BACKUP_PANEL;
import static bot.shared.Locators.STORAGE_BACKUP_PROGRESS;
import static bot.shared.Locators.STORAGE_BACKUP_PROVIDER;
import static bot.shared.Locators.STORAGE_BACKUP_RELOAD_BUTTON;
import static bot.shared.Locators.STORAGE_BACKUP_SAVE_BUTTON;
import static bot.shared.Locators.STORAGE_BACKUP_SCHEDULE_ENABLED;
import static bot.shared.Locators.STORAGE_BACKUP_STATUS_PILL;
import static bot.shared.Locators.STORAGE_REFRESH_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-24} Atomic Data Backup &amp; Restore section on {@code /storage}:
 * <ul>
 *     <li>Read-only on live instances: reconciles {@code GET /api/v1/backup/status}, controls,
 *         status pills, Google Drive OAuth2 state, grid headers, and zero horizontal overflow.</li>
 *     <li>On isolated DEV sandboxes ({@code isSandbox()}): verifies negative API guards (missing
 *         Google credentials, all-or-nothing invalid config, invalid restore ID), clicks
 *         {@code Backup Now} and asserts live {@code @Push} progress + {@code backups} storage bucket
 *         + uncrushed Actions buttons, exercises the {@code Restore from Backup?} and
 *         {@code Delete Backup?} confirm dialogs end-to-end, and cleans up all test artifacts.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class BackupRestore extends Leaf {

    private static final List<String> EXPECTED_BACKUP_HEADERS = List.of(
            "Created", "Archive", "Provider", "Size", "Files", "Runs", "Actions");

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.BackupStatusSnapshot initialStatus;
    private boolean allControlsPresent = false;
    private String statusPillText = "";
    private String googlePillText = "";
    private boolean connectBtnDisabled = false;
    private GridHelper.GridSnapshot backupsGrid;

    private boolean sandboxExercised = false;
    private TeamApiClient.ApiResult googleConnectResult;
    private TeamApiClient.ApiResult badConfigResult;
    private TeamApiClient.BackupStatusSnapshot statusAfterBadConfig;
    private TeamApiClient.ApiResult badRestoreResult;
    private String createdBackupId = "";
    private boolean backupsBucketSurfaced = false;
    private String actionButtonsDiagnostic = "";
    private boolean actionButtonsRenderCleanly = true;
    private boolean restoreDialogVerified = false;
    private boolean restoreCompletedCleanly = false;
    private String safetyBackupName = "";
    private boolean deleteDialogVerified = false;
    private int backupCountAfterCleanup = -1;
    private List<String> listFormattingViolations = List.of();

    private final Set<String> cleanupBackupIds = new LinkedHashSet<>();

    @Override
    public final void action() throws SafeguardException {

        allControlsPresent = false;
        statusPillText = "";
        googlePillText = "";
        connectBtnDisabled = false;
        backupsGrid = new GridHelper.GridSnapshot(List.of(), List.of());
        sandboxExercised = false;
        googleConnectResult = null;
        badConfigResult = null;
        statusAfterBadConfig = null;
        badRestoreResult = null;
        createdBackupId = "";
        backupsBucketSurfaced = false;
        actionButtonsDiagnostic = "";
        actionButtonsRenderCleanly = true;
        restoreDialogVerified = false;
        restoreCompletedCleanly = false;
        safetyBackupName = "";
        deleteDialogVerified = false;
        backupCountAfterCleanup = -1;
        listFormattingViolations = List.of();
        cleanupBackupIds.clear();

        UiHelper.dismissOverlays(this);
        health = TeamApiClient.fetchHealth();
        initialStatus = TeamApiClient.fetchBackupStatus();

        UiHelper.scrollIntoView(find(STORAGE_BACKUP_PANEL));
        UiHelper.waitForIdle(this);

        allControlsPresent = UiHelper.isPresentFast(STORAGE_BACKUP_STATUS_PILL)
                && UiHelper.isPresentFast(STORAGE_BACKUP_NOW_BUTTON)
                && UiHelper.isPresentFast(STORAGE_BACKUP_RELOAD_BUTTON)
                && UiHelper.isPresentFast(STORAGE_BACKUP_PROGRESS)
                && UiHelper.isPresentFast(STORAGE_BACKUP_GOOGLE_BAR)
                && UiHelper.isPresentFast(STORAGE_BACKUP_GOOGLE_PILL)
                && UiHelper.isPresentFast(STORAGE_BACKUP_GOOGLE_CONNECT_BUTTON)
                && UiHelper.isPresentFast(STORAGE_BACKUP_PROVIDER)
                && UiHelper.isPresentFast(STORAGE_BACKUP_DRIVE_FOLDER)
                && UiHelper.isPresentFast(STORAGE_BACKUP_LOCAL_DIR)
                && UiHelper.isPresentFast(STORAGE_BACKUP_KEEP_COUNT)
                && UiHelper.isPresentFast(STORAGE_BACKUP_CRON)
                && UiHelper.isPresentFast(STORAGE_BACKUP_SCHEDULE_ENABLED)
                && UiHelper.isPresentFast(STORAGE_BACKUP_ON_LIGHTS_OUT)
                && UiHelper.isPresentFast(STORAGE_BACKUP_INCLUDE_RUNS)
                && UiHelper.isPresentFast(STORAGE_BACKUP_SAVE_BUTTON)
                && UiHelper.isPresentFast(STORAGE_BACKUPS_GRID);

        statusPillText = find(STORAGE_BACKUP_STATUS_PILL).getText().trim();
        googlePillText = find(STORAGE_BACKUP_GOOGLE_PILL).getText().trim();
        connectBtnDisabled = find(STORAGE_BACKUP_GOOGLE_CONNECT_BUTTON).getAttribute("disabled") != null;
        backupsGrid = GridHelper.readGrid(this, STORAGE_BACKUPS_GRID);
        UiHelper.assertNoHorizontalOverflow("/storage backup section");

        if (!health.isSandbox()) {
            return;
        }
        sandboxExercised = true;

        final Set<String> preExistingIds = new LinkedHashSet<>();
        for (final TeamApiClient.BackupRecordSnapshot b : initialStatus.backups()) {
            preExistingIds.add(b.id());
        }

        try {
            // 1. Negative API guards (missing Google creds, all-or-nothing invalid config, invalid restore ID)
            googleConnectResult = TeamApiClient.connectGoogleBackupJsonRaw();
            final Map<String, Object> badCfg = new LinkedHashMap<>();
            badCfg.put("provider", "disabled");
            badCfg.put("keepCount", 3);
            badCfg.put("scheduleCron", "not-a-cron");
            badConfigResult = TeamApiClient.updateBackupConfigRaw(badCfg);
            statusAfterBadConfig = TeamApiClient.fetchBackupStatus();
            badRestoreResult = TeamApiClient.restoreBackupRaw("nonexistent-qa-bt24.tar.gz");

            // 2. Click "Backup Now" in UI and verify live @Push completion + backups bucket + grid rendering
            UiHelper.scrollIntoView(find(STORAGE_BACKUP_NOW_BUTTON));
            UiHelper.clickVisible(this, STORAGE_BACKUP_NOW_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(20), "UI Backup Now to complete via @Push", () -> {
                final TeamApiClient.BackupStatusSnapshot st = TeamApiClient.fetchBackupStatus();
                if (!"BACKUP".equals(st.lastOpKind()) || st.lastOpInProgress() || !st.lastOpSuccess()) {
                    return false;
                }
                final String bid = st.lastOpBackupId();
                if (bid == null || bid.isBlank() || preExistingIds.contains(bid)) {
                    return false;
                }
                final String progress = UiHelper.isPresentFast(STORAGE_BACKUP_PROGRESS)
                        ? find(STORAGE_BACKUP_PROGRESS).getText()
                        : "";
                return progress.contains("✅") && progress.contains(bid);
            });
            UiHelper.waitForIdle(this);

            final TeamApiClient.BackupStatusSnapshot afterBackup = TeamApiClient.fetchBackupStatus();
            createdBackupId = afterBackup.lastOpBackupId();
            if (!createdBackupId.isBlank()) {
                cleanupBackupIds.add(createdBackupId);
            }
            backupsBucketSurfaced = TeamApiClient.fetchStorageOverview().bucketIds().contains("backups");

            UiHelper.scrollIntoView(find(STORAGE_BACKUPS_GRID));
            backupsGrid = GridHelper.readGrid(this, STORAGE_BACKUPS_GRID);
            final List<String> violations = new ArrayList<>();
            for (final Map<String, String> row : backupsGrid.rows()) {
                for (final Map.Entry<String, String> cell : row.entrySet()) {
                    ListFormattingValidator.collectViolations(
                            "Backups grid [" + cell.getKey() + "]", cell.getValue(), violations);
                }
            }
            listFormattingViolations = List.copyOf(violations);

            // 3. Scroll grid right (critical on narrow mobile viewports) & verify Actions buttons are NOT clipped/crushed
            scrollBackupsGridToRight();
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Backups grid Restore & Delete buttons to become visible",
                    () -> UiHelper.isDisplayedFast(STORAGE_BACKUP_FIRST_RESTORE_BUTTON)
                            && UiHelper.isDisplayedFast(STORAGE_BACKUP_FIRST_DELETE_BUTTON));
            inspectActionsColumnButtons();

            // 4. Exercise "Restore" confirm dialog -> Verify & Restore -> wait for clean restore + safety snapshot
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Backup notification toast to clear before clicking Restore",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.clickVisible(this, STORAGE_BACKUP_FIRST_RESTORE_BUTTON);
            final boolean restoreOpened = UiHelper.waitForPresence(this, descriptor(DIALOG_BY_HEADER, "Restore from Backup?"));
            UiHelper.waitForIdle(this);
            UiHelper.assertOpenedDialogWithinViewport("Restore from Backup dialog");
            restoreDialogVerified = restoreOpened
                    && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Cancel"))
                    && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "↺ Verify & Restore"));

            UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "↺ Verify & Restore"));
            UiHelper.waitUntil(this, Duration.ofSeconds(25), "UI Verify & Restore to complete cleanly", () -> {
                if (UiHelper.hasOpenedDialog()) {
                    return false;
                }
                final TeamApiClient.BackupStatusSnapshot st = TeamApiClient.fetchBackupStatus();
                if (!"RESTORE".equals(st.lastOpKind()) || st.lastOpInProgress() || !st.lastOpSuccess()) {
                    return false;
                }
                final String progress = UiHelper.isPresentFast(STORAGE_BACKUP_PROGRESS)
                        ? find(STORAGE_BACKUP_PROGRESS).getText()
                        : "";
                return progress.contains("Restore completed cleanly");
            });
            UiHelper.waitForIdle(this);

            final TeamApiClient.BackupStatusSnapshot afterRestore = TeamApiClient.fetchBackupStatus();
            restoreCompletedCleanly = afterRestore.lastOpSuccess()
                    && "RESTORE".equals(afterRestore.lastOpKind())
                    && !afterRestore.lastOpSafetyBackupPath().isBlank();
            for (final TeamApiClient.BackupRecordSnapshot b : afterRestore.backups()) {
                if (!preExistingIds.contains(b.id())) {
                    cleanupBackupIds.add(b.id());
                    if (b.fileName().startsWith("pre-restore-safety-")) {
                        safetyBackupName = b.fileName();
                    }
                }
            }

            // 5. Exercise UI "Delete" confirm dialog on the first row
            final int countBeforeDelete = afterRestore.backups().size();
            scrollBackupsGridToRight();
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Delete button to be visible in backups grid",
                    () -> UiHelper.isDisplayedFast(STORAGE_BACKUP_FIRST_DELETE_BUTTON));
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Restore notification toast to clear before clicking Delete",
                    () -> !UiHelper.isDisplayedFast(NOTIFICATION_TOAST));
            UiHelper.clickVisible(this, STORAGE_BACKUP_FIRST_DELETE_BUTTON);
            final boolean deleteOpened = UiHelper.waitForPresence(this, descriptor(DIALOG_BY_HEADER, "Delete Backup?"));
            UiHelper.waitForIdle(this);
            UiHelper.assertOpenedDialogWithinViewport("Delete Backup dialog");
            deleteDialogVerified = deleteOpened
                    && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Cancel"))
                    && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Delete"));
            UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Delete"));
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Backup count to decrement after UI Delete",
                    () -> !UiHelper.hasOpenedDialog()
                            && TeamApiClient.fetchBackupStatus().backups().size() < countBeforeDelete);
            UiHelper.waitForIdle(this);
        } finally {
            cleanupSandboxBackups();
            if (UiHelper.isDisplayedFast(STORAGE_REFRESH_BUTTON)) {
                UiHelper.scrollIntoView(find(STORAGE_REFRESH_BUTTON));
                UiHelper.clickVisible(this, STORAGE_REFRESH_BUTTON);
                UiHelper.waitForIdle(this);
            }
            backupCountAfterCleanup = TeamApiClient.fetchBackupStatus().backups().size();
        }
    }

    @Override
    public final void finals() {

        UiHelper.dismissOverlays(this);
        cleanupSandboxBackups();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(STORAGE_BACKUP_PANEL) && UiHelper.isPresentFast(STORAGE_BACKUPS_GRID);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(null != initialStatus && !initialStatus.provider().isBlank(),
                "GET /api/v1/backup/status returned blank provider");
        assertTrue(allControlsPresent,
                "BT-24 /storage Atomic Data Backup & Restore panel is missing one or more required controls");
        assertEquals(initialStatus.activeProviderStatusMessage(), statusPillText,
                "Backup status pill disagrees with GET /api/v1/backup/status");
        assertTrue(!googlePillText.isBlank(), "Google Drive auth status pill should not be blank");
        if (!initialStatus.googleCredentialsPresent()) {
            assertTrue(googlePillText.contains("Credentials missing"),
                    "Expected 'Credentials missing' on Google Drive pill when env creds absent, got: " + googlePillText);
            assertTrue(connectBtnDisabled,
                    "Connect Google Drive button must be disabled when GOOGLE_DRIVE_CLIENT_ID/SECRET are not set");
        }
        for (final String header : EXPECTED_BACKUP_HEADERS) {
            assertTrue(backupsGrid.headers().contains(header),
                    "Backups grid missing column '" + header + "' (actual: " + backupsGrid.headers() + ")");
        }

        if (sandboxExercised) {
            assertTrue(initialStatus.sandboxProfile(), "Sandbox :8090 must report sandboxProfile=true");
            assertTrue(!initialStatus.scheduleEnabled(), "Sandbox :8090 must default scheduleEnabled=false");
            assertTrue(!initialStatus.onLightsOut(), "Sandbox :8090 must default onLightsOut=false");
            assertEquals("local-folder", initialStatus.provider(),
                    "Sandbox :8090 expected default local-folder backup provider");

            if (!initialStatus.googleCredentialsPresent()) {
                assertTrue(null != googleConnectResult && googleConnectResult.statusCode() == 400
                                && googleConnectResult.body().contains("GOOGLE_DRIVE_CLIENT_ID"),
                        "GET /api/v1/backup/google/connect?mode=json should return 400 with env hint when unconfigured, got: "
                                + (googleConnectResult == null ? "null" : googleConnectResult.statusCode() + " " + googleConnectResult.body()));
            } else {
                final String authUrl = null == googleConnectResult ? "" : googleConnectResult.json().path("authUrl").asText("");
                final String redirectUri = null == googleConnectResult ? "" : googleConnectResult.json().path("redirectUri").asText("");
                assertTrue(null != googleConnectResult && googleConnectResult.statusCode() == 200
                                && authUrl.startsWith("https://accounts.google.com/o/oauth2/v2/auth")
                                && authUrl.contains("code_challenge_method=S256")
                                && authUrl.contains("drive.file")
                                && redirectUri.endsWith("/api/v1/backup/google/callback"),
                        "GET /api/v1/backup/google/connect?mode=json should return 200 with PKCE S256 drive.file authUrl when configured, got: "
                                + (googleConnectResult == null ? "null" : googleConnectResult.statusCode() + " " + googleConnectResult.body()));
            }

            assertTrue(null != badConfigResult && badConfigResult.statusCode() == 400,
                    "POST /api/v1/backup/config must reject invalid cron with HTTP 400");
            assertEquals(initialStatus.provider(), statusAfterBadConfig.provider(),
                    "All-or-nothing backup config validation violated: provider mutated on rejected update");
            assertEquals(initialStatus.keepCount(), statusAfterBadConfig.keepCount(),
                    "All-or-nothing backup config validation violated: keepCount mutated on rejected update");

            assertTrue(null != badRestoreResult && badRestoreResult.statusCode() == 400,
                    "POST /api/v1/backup/restore/{badId} must return HTTP 400");

            assertTrue(!createdBackupId.isBlank() && createdBackupId.startsWith("bot-team-backup-"),
                    "UI Backup Now did not produce a bot-team-backup-*.tar.gz archive: " + createdBackupId);
            assertTrue(backupsBucketSurfaced,
                    "GET /api/v1/storage did not surface 'backups' bucket after creating local backup");
            assertTrue(actionButtonsRenderCleanly,
                    "BT-24 Backups grid Actions column buttons clipped or crushed: " + actionButtonsDiagnostic);
            assertTrue(restoreDialogVerified,
                    "Restore from Backup confirmation dialog failed to render expected buttons");
            assertTrue(restoreCompletedCleanly,
                    "UI Verify & Restore did not complete cleanly with pre-restore safety backup");
            assertTrue(!safetyBackupName.isBlank(),
                    "Expected pre-restore-safety-*.tar.gz to be created during restore");
            assertTrue(deleteDialogVerified,
                    "Delete Backup confirmation dialog failed to render expected buttons");
            assertEquals(initialStatus.backups().size(), backupCountAfterCleanup,
                    "Sandbox backup cleanup did not restore initial backup count");
            assertTrue(listFormattingViolations.isEmpty(),
                    ListFormattingValidator.formatFailureMessage("Backups grid", listFormattingViolations));
        }
        return true;
    }

    private void scrollBackupsGridToRight() {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js
                && UiHelper.isPresentFast(STORAGE_BACKUPS_GRID)) {
            js.executeScript(
                    "const g = arguments[0];"
                            + "const t = g && g.shadowRoot && g.shadowRoot.querySelector('#table');"
                            + "if (t) { t.scrollLeft = t.scrollWidth; }",
                    find(STORAGE_BACKUPS_GRID));
        }
    }

    private void inspectActionsColumnButtons() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return;
        }
        final WebElement restoreBtn = find(STORAGE_BACKUP_FIRST_RESTORE_BUTTON);
        final WebElement deleteBtn = find(STORAGE_BACKUP_FIRST_DELETE_BUTTON);
        final Object raw = js.executeScript(
                "const rBtn = arguments[0], dBtn = arguments[1];"
                        + "const cell = rBtn.closest('vaadin-grid-cell-content');"
                        + "const rr = rBtn.getBoundingClientRect();"
                        + "const dr = dBtn.getBoundingClientRect();"
                        + "const cr = cell ? cell.getBoundingClientRect() : null;"
                        + "return [Math.round(rr.width), Math.round(rr.height), Math.round(dr.width), Math.round(dr.height), "
                        + "cr ? Math.round(cr.width) : -1, cr ? Math.round(dr.right - cr.right) : 0];",
                restoreBtn, deleteBtn);
        if (raw instanceof final List<?> list && list.size() >= 6) {
            final int rw = ((Number) list.get(0)).intValue();
            final int rh = ((Number) list.get(1)).intValue();
            final int dw = ((Number) list.get(2)).intValue();
            final int dh = ((Number) list.get(3)).intValue();
            final int cw = ((Number) list.get(4)).intValue();
            final int overflowPx = ((Number) list.get(5)).intValue();
            actionButtonsDiagnostic = "restore=" + rw + "x" + rh + ", delete=" + dw + "x" + dh
                    + ", cellWidth=" + cw + ", rightOverflowPx=" + overflowPx;
            actionButtonsRenderCleanly = rw >= 44 && rh >= 20 && dw >= 44 && dh >= 20 && overflowPx <= 4;
        }
    }

    private void cleanupSandboxBackups() {

        if (null == health || !health.isSandbox()) {
            return;
        }
        for (final String id : new ArrayList<>(cleanupBackupIds)) {
            try {
                TeamApiClient.deleteBackupRaw(id);
            } catch (final Exception ignored) {
                // Already deleted via UI or cleanup
            }
        }
        cleanupBackupIds.clear();
    }
}
