package bot.tree.meetingRoom;

import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static bot.shared.Locators.MEETING_ARCHIVE_CHANNEL_BUTTON;
import static bot.shared.Locators.MEETING_ATTACH_STATUS_BUTTON;
import static bot.shared.Locators.MEETING_CHANNEL_ARCHIVED_BANNER;
import static bot.shared.Locators.MEETING_CHANNEL_BRIDGE_BADGE;
import static bot.shared.Locators.MEETING_CHANNEL_BY_ID;
import static bot.shared.Locators.MEETING_CHANNEL_LIST;
import static bot.shared.Locators.MEETING_CHANNEL_PAUSE_BANNER;
import static bot.shared.Locators.MEETING_CHANNEL_REOPEN_BUTTON;
import static bot.shared.Locators.MEETING_CHANNEL_RESUME_BUTTON;
import static bot.shared.Locators.MEETING_CHANNEL_RESUME_WAKE_BUTTON;
import static bot.shared.Locators.MEETING_CHANNEL_SETTINGS_BUTTON;
import static bot.shared.Locators.MEETING_CHAT_LOG_TESTID;
import static bot.shared.Locators.MEETING_COMPOSER_INPUT;
import static bot.shared.Locators.MEETING_EDIT_CHANNEL_HOPS;
import static bot.shared.Locators.MEETING_EDIT_CHANNEL_RESET_HOPS;
import static bot.shared.Locators.MEETING_EDIT_CHANNEL_SAVE_BUTTON;
import static bot.shared.Locators.MEETING_FED_ORIGIN_BADGE;
import static bot.shared.Locators.MEETING_FED_OUTBOX_BADGE;
import static bot.shared.Locators.MEETING_FED_WAKE_BUTTON;
import static bot.shared.Locators.MEETING_HEADER;
import static bot.shared.Locators.MEETING_SHOW_ARCHIVED_CHECKBOX;
import static bot.shared.Locators.MEETING_WAKE_BUTTON;
import static bot.shared.Locators.MEETING_WAKE_TOOLTIP;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-29} / {@code BT-30} Meeting Room federation &amp; ops controls:
 * <ul>
 *     <li>Read-only on any instance: bridged channel {@code 🌐} rail badges, remote peer
 *         {@code fed-origin-badge} / {@code fed-wake-btn} / {@code fed-outbox-badge} rendering,
 *         pause-banner resume controls when present, and {@code 🩺} diagnostic status button presence.</li>
 *     <li>Sandbox-only ({@code isSandbox()}): {@code 🩺} zero-secret diagnostic bundle insertion &amp;
 *         archived-room disablement, channel hop-cap settings dialog ({@code edit-channel-hops},
 *         {@code edit-channel-reset-hops}, save live {@code @Push}), manual {@code ⚡ Wake} button &amp;
 *         tooltip formatting (without invoking any real LLM turn), {@code POST /api/v1/rooms/{id}/resume},
 *         and UI archive &rarr; reopen lifecycle with clean cleanup.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class FederationControls extends Leaf {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private boolean attachStatusPresent = false;
    private boolean attachStatusEnabledOnGeneral = false;
    private boolean bridgedBadgesParityOk = true;
    private boolean existingFedBadgesClean = true;

    private boolean sandboxExercised = false;
    private boolean statusBundleInsertedZeroSecret = false;
    private boolean hopCapDialogVerified = false;
    private boolean manualWakeButtonPresent = false;
    private boolean resumeEndpointVerified = false;
    private boolean archiveDisablesStatusBtnAndReopens = false;
    private List<String> listFormattingViolations = List.of();

    private String createdRoomId = "";
    private boolean archivedRoom = false;

    @Override
    public final void action() throws SafeguardException {

        attachStatusPresent = false;
        attachStatusEnabledOnGeneral = false;
        bridgedBadgesParityOk = true;
        existingFedBadgesClean = true;
        sandboxExercised = false;
        statusBundleInsertedZeroSecret = false;
        hopCapDialogVerified = false;
        manualWakeButtonPresent = false;
        resumeEndpointVerified = false;
        archiveDisablesStatusBtnAndReopens = false;
        listFormattingViolations = List.of();
        createdRoomId = "";
        archivedRoom = false;

        UiHelper.dismissOverlays(this);
        ensureGeneralSelected();

        final List<String> violations = new ArrayList<>();

        // 1. Read-only check for BT-30 🩺 button on #general (gracefully optional on pre-BT-30 hosts)
        attachStatusPresent = UiHelper.isPresentFast(MEETING_ATTACH_STATUS_BUTTON);
        if (attachStatusPresent) {
            final WebElement statusBtn = UiHelper.findRaw(this, MEETING_ATTACH_STATUS_BUTTON);
            UiHelper.scrollIntoView(statusBtn);
            attachStatusEnabledOnGeneral = null == statusBtn.getAttribute("disabled");
        }

        // 2. Read-only check for bridged channels & peer badges if any bridges exist on this host
        final TeamApiClient.ApiResult bridgesRes = TeamApiClient.fetchFederationBridgesRaw();
        if (bridgesRes.is2xx()) {
            final Set<String> bridgedRoomIds = new LinkedHashSet<>();
            final JsonNode arr = bridgesRes.json().path("bridges");
            if (arr.isArray()) {
                for (final JsonNode b : arr) {
                    final String rid = b.path("roomId").asText("").trim();
                    if (!rid.isEmpty()) {
                        bridgedRoomIds.add(rid);
                    }
                }
            }
            for (final String rid : bridgedRoomIds) {
                final String itemLoc = descriptor(MEETING_CHANNEL_BY_ID, rid);
                if (UiHelper.isPresentFast(itemLoc)) {
                    final String badgeLoc = descriptor(MEETING_CHANNEL_BRIDGE_BADGE, rid);
                    if (!UiHelper.isPresentFast(badgeLoc)) {
                        bridgedBadgesParityOk = false;
                    }
                }
            }
        }

        // Validate any rendered peer badges or pause banner controls in current feed (read-only)
        existingFedBadgesClean = validateRenderedFederationElements(violations);

        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        if (!health.isSandbox()) {
            listFormattingViolations = List.copyOf(violations);
            return;
        }

        final List<String> allAgentIds = TeamApiClient.fetchWorkspaces().stream()
                .flatMap(w -> w.agents().stream())
                .map(TeamApiClient.AgentSummary::id)
                .toList();
        if (allAgentIds.size() < 2) {
            listFormattingViolations = List.copyOf(violations);
            return;
        }

        sandboxExercised = true;
        final String memberA = allAgentIds.get(0);
        final String memberB = allAgentIds.get(1);

        try {
            final String uniqueSlug = "qa-bt30-" + (System.currentTimeMillis() % 100000);
            final TeamApiClient.ApiResult createRes = TeamApiClient.createOrFindRoomRaw(
                    uniqueSlug, "QA BT-30 Controls", "Federation, Wake & Hop-Cap UI verification",
                    List.of(memberA, memberB), "user", 2);
            assertTrue(createRes.is2xx(),
                    "Failed to create scoped channel for BT-30 QA: HTTP " + createRes.statusCode() + " " + createRes.body());
            createdRoomId = createRes.json().path("room").path("id").asText("");
            assertTrue(!createdRoomId.isBlank(), "Created BT-30 QA room id was blank");

            // Switch to disposable scoped channel via @Push rail item
            final String roomItemLoc = descriptor(MEETING_CHANNEL_BY_ID, createdRoomId);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "BT-30 QA channel to appear via @Push",
                    () -> UiHelper.isPresentFast(roomItemLoc));
            UiHelper.scrollIntoView(UiHelper.findRaw(this, roomItemLoc));
            UiHelper.clickVisible(this, roomItemLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room to switch to BT-30 QA channel",
                    () -> readHeaderText().contains("#" + createdRoomId));
            UiHelper.waitForIdle(this);

            // A. Test 🩺 diagnostic status button inside disposable room (never mutates #general draft)
            if (attachStatusPresent) {
                UiHelper.scrollIntoView(UiHelper.findRaw(this, MEETING_ATTACH_STATUS_BUTTON));
                UiHelper.clickVisible(this, MEETING_ATTACH_STATUS_BUTTON);
                UiHelper.waitUntil(this, Duration.ofSeconds(8), "Diagnostic bundle to populate composer",
                        () -> readComposerValue().contains("bot-team-diagnostics-v1"));
                final String inserted = readComposerValue();
                statusBundleInsertedZeroSecret = verifyInsertedDiagnosticBundle(inserted);
                clearComposerFast();
            } else {
                statusBundleInsertedZeroSecret = true;
            }

            // B. Test Channel Settings dialog hop-cap controls (edit-channel-hops, archive-channel-btn, save)
            UiHelper.scrollIntoView(UiHelper.findRaw(this, MEETING_CHANNEL_SETTINGS_BUTTON));
            UiHelper.clickVisible(this, MEETING_CHANNEL_SETTINGS_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Channel Settings dialog to open",
                    () -> UiHelper.isPresentFast(MEETING_EDIT_CHANNEL_HOPS)
                            && UiHelper.isPresentFast(MEETING_ARCHIVE_CHANNEL_BUTTON)
                            && UiHelper.isPresentFast(MEETING_EDIT_CHANNEL_SAVE_BUTTON));
            final boolean resetHiddenAtZeroHops = !UiHelper.isPresentFast(MEETING_EDIT_CHANNEL_RESET_HOPS);
            final WebElement hopsInput = UiHelper.findRaw(this, MEETING_EDIT_CHANNEL_HOPS);
            UiHelper.clickElement(this, hopsInput);
            UiHelper.clearInput(this, hopsInput);
            hopsInput.sendKeys("4", Keys.TAB);
            UiHelper.waitForIdle(this);
            UiHelper.clickVisible(this, MEETING_EDIT_CHANNEL_SAVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Channel Settings dialog to close and update hop cap to /4",
                    () -> !UiHelper.hasOpenedDialog() && readSettingsButtonText().contains("/4"));
            UiHelper.waitForIdle(this);
            hopCapDialogVerified = resetHiddenAtZeroHops && readSettingsButtonText().contains("/4");

            // C. Post addressed message (dispatch=false) -> verify ⚡ Wake button & tooltip formatting
            final TeamApiClient.ApiResult postRes = TeamApiClient.postRoomMessageWithNotifyNoDispatch(
                    createdRoomId, memberA, "[QA] BT-30 manual wake & hop-cap button check", List.of(memberB));
            assertTrue(postRes.is2xx(), "Failed to post non-dispatching message: HTTP " + postRes.statusCode());
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Addressed message Wake button to render via @Push",
                    () -> !findAll(MEETING_WAKE_BUTTON, Duration.ZERO).isEmpty());
            final List<WebElement> wakeButtons = findAll(MEETING_WAKE_BUTTON, Duration.ZERO);
            manualWakeButtonPresent = !wakeButtons.isEmpty();
            for (final WebElement tt : findAll(MEETING_WAKE_TOOLTIP, Duration.ZERO)) {
                ListFormattingValidator.collectViolations("BT-30 Wake tooltip", readTooltipText(tt), violations);
            }

            // D. Verify POST /api/v1/rooms/{id}/resume (wakePending=false) contract
            final TeamApiClient.ApiResult resumeRes = TeamApiClient.resumeRoomRaw(createdRoomId, false);
            resumeEndpointVerified = resumeRes.is2xx()
                    && !resumeRes.json().path("room").path("dispatchPaused").asBoolean(true)
                    && resumeRes.json().path("room").path("consecutiveAgentHops").asInt(-1) == 0;

            // E. Archive via UI settings dialog -> enable Show Archived -> inspect archived banner & disabled 🩺 -> Reopen
            UiHelper.scrollIntoView(UiHelper.findRaw(this, MEETING_CHANNEL_SETTINGS_BUTTON));
            UiHelper.clickVisible(this, MEETING_CHANNEL_SETTINGS_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Channel Settings dialog to open for Archive",
                    () -> UiHelper.isPresentFast(MEETING_ARCHIVE_CHANNEL_BUTTON));
            UiHelper.clickVisible(this, MEETING_ARCHIVE_CHANNEL_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Archive dialog to close and return to #general",
                    () -> !UiHelper.hasOpenedDialog() && readHeaderText().contains("#general"));
            UiHelper.waitForIdle(this);
            archivedRoom = true;

            setShowArchivedChecked(true);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Archived BT-30 channel to appear in rail",
                    () -> UiHelper.isPresentFast(roomItemLoc));
            UiHelper.scrollIntoView(UiHelper.findRaw(this, roomItemLoc));
            UiHelper.clickVisible(this, roomItemLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Archived banner and Reopen button to appear",
                    () -> readHeaderText().contains("#" + createdRoomId)
                            && UiHelper.isDisplayedFast(MEETING_CHANNEL_ARCHIVED_BANNER)
                            && UiHelper.isPresentFast(MEETING_CHANNEL_REOPEN_BUTTON));
            UiHelper.waitForIdle(this);
            final boolean statusDisabledWhileArchived = !attachStatusPresent
                    || null != UiHelper.findRaw(this, MEETING_ATTACH_STATUS_BUTTON).getAttribute("disabled");

            // Reopen channel via UI Reopen button
            UiHelper.scrollIntoView(UiHelper.findRaw(this, MEETING_CHANNEL_REOPEN_BUTTON));
            UiHelper.clickVisible(this, MEETING_CHANNEL_REOPEN_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Archived banner to disappear after Reopen",
                    () -> !UiHelper.isDisplayedFast(MEETING_CHANNEL_ARCHIVED_BANNER));
            UiHelper.waitForIdle(this);
            archivedRoom = false;
            final boolean statusReenabledAfterReopen = !attachStatusPresent
                    || null == UiHelper.findRaw(this, MEETING_ATTACH_STATUS_BUTTON).getAttribute("disabled");
            archiveDisablesStatusBtnAndReopens = statusDisabledWhileArchived && statusReenabledAfterReopen;

            UiHelper.assertNoHorizontalOverflow("Meeting Room Federation Controls");
        } finally {
            cleanupCreatedRoom();
        }

        listFormattingViolations = List.copyOf(violations);
    }

    @Override
    public final void finals() {

        cleanupCreatedRoom();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(MEETING_CHANNEL_LIST) && UiHelper.isPresentFast(MEETING_CHAT_LOG_TESTID);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        if (attachStatusPresent) {
            assertTrue(attachStatusEnabledOnGeneral,
                    "Meeting Room 🩺 diagnostic status button should be enabled on active #general");
        }
        assertTrue(bridgedBadgesParityOk,
                "Active bridged channel(s) in rail missing 🌐 bt-fed-origin badge");
        assertTrue(existingFedBadgesClean,
                "Rendered federation origin/outbox/wake badges or pause banner controls failed validation");
        if (sandboxExercised) {
            assertTrue(statusBundleInsertedZeroSecret,
                    "Meeting Room 🩺 button did not insert a valid zero-secret bot-team-diagnostics-v1 bundle");
            assertTrue(hopCapDialogVerified,
                    "Channel Settings dialog hop-cap update did not live-update header button to /4");
            assertTrue(manualWakeButtonPresent,
                    "Manual ⚡ Wake button did not render on addressed Meeting Room message");
            assertTrue(resumeEndpointVerified,
                    "POST /api/v1/rooms/{id}/resume did not return clean unpaused room state");
            assertTrue(archiveDisablesStatusBtnAndReopens,
                    "Archiving channel did not disable 🩺 button or Reopen did not restore active state");
        }
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("Meeting Room Federation Controls", listFormattingViolations));
        return true;
    }

    private boolean validateRenderedFederationElements(final List<String> violations) {

        boolean ok = true;
        for (final WebElement badge : findAll(MEETING_FED_ORIGIN_BADGE, Duration.ZERO)) {
            final String txt = badge.getText().trim();
            if (txt.isEmpty()) {
                ok = false;
            }
            ListFormattingValidator.collectViolations("Federation origin badge", txt, violations);
        }
        for (final WebElement badge : findAll(MEETING_FED_OUTBOX_BADGE, Duration.ZERO)) {
            final String txt = badge.getText().trim();
            if (txt.isEmpty()) {
                ok = false;
            }
            ListFormattingValidator.collectViolations("Federation outbox badge", txt, violations);
        }
        for (final WebElement wake : findAll(MEETING_FED_WAKE_BUTTON, Duration.ZERO)) {
            if (!wake.getText().contains("Wake")) {
                ok = false;
            }
        }
        if (UiHelper.isDisplayedFast(MEETING_CHANNEL_PAUSE_BANNER)) {
            if (!UiHelper.isPresentFast(MEETING_CHANNEL_RESUME_WAKE_BUTTON)
                    || !UiHelper.isPresentFast(MEETING_CHANNEL_RESUME_BUTTON)) {
                ok = false;
            }
        }
        return ok;
    }

    private boolean verifyInsertedDiagnosticBundle(final String markdown) {

        if (null == markdown || !markdown.contains("Diagnostic Status Bundle")
                || !markdown.contains("bot-team-diagnostics-v1")) {
            return false;
        }
        final int startFence = markdown.indexOf("```json");
        final int endFence = startFence >= 0 ? markdown.indexOf("```", startFence + 7) : -1;
        if (startFence < 0 || endFence <= startFence) {
            return false;
        }
        final String jsonText = markdown.substring(startFence + 7, endFence).trim();
        try {
            final JsonNode parsed = MAPPER.readTree(jsonText);
            return "bot-team-diagnostics-v1".equals(parsed.path("schema").asText(""))
                    && parsed.path("health").isObject()
                    && parsed.path("configStatus").isObject()
                    && TeamApiClient.findForbiddenDiagnosticKeys(parsed).isEmpty();
        } catch (final Exception ex) {
            return false;
        }
    }

    private void clearComposerFast() {

        if (UiHelper.isPresentFast(MEETING_COMPOSER_INPUT)
                && null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final WebElement textarea = UiHelper.findRaw(this, MEETING_COMPOSER_INPUT);
            js.executeScript(
                    "arguments[0].value = '';"
                            + "arguments[0].dispatchEvent(new Event('input', {bubbles: true}));"
                            + "arguments[0].dispatchEvent(new Event('change', {bubbles: true}));",
                    textarea);
            textarea.sendKeys(Keys.TAB);
            UiHelper.waitForIdle(this);
        }
    }

    private void ensureGeneralSelected() {

        final String generalLoc = descriptor(MEETING_CHANNEL_BY_ID, "general");
        if (UiHelper.isPresentFast(generalLoc)
                && UiHelper.isPresentFast(MEETING_HEADER)
                && !readHeaderText().contains("#general")) {
            UiHelper.scrollIntoView(UiHelper.findRaw(this, generalLoc));
            UiHelper.clickVisible(this, generalLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Meeting Room to select #general",
                    () -> readHeaderText().contains("#general"));
            UiHelper.waitForIdle(this);
        }
    }

    private void setShowArchivedChecked(final boolean target) {

        if (!UiHelper.isPresentFast(MEETING_SHOW_ARCHIVED_CHECKBOX)) {
            return;
        }
        final WebElement cb = UiHelper.findRaw(this, MEETING_SHOW_ARCHIVED_CHECKBOX);
        UiHelper.scrollIntoView(cb);
        final boolean currently = isVaadinCheckboxChecked(cb);
        if (currently != target) {
            UiHelper.clickVisible(this, MEETING_SHOW_ARCHIVED_CHECKBOX);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Show archived checkbox to toggle",
                    () -> isVaadinCheckboxChecked(UiHelper.findRaw(this, MEETING_SHOW_ARCHIVED_CHECKBOX)) == target);
            UiHelper.waitForIdle(this);
        }
    }

    private static boolean isVaadinCheckboxChecked(final WebElement cb) {

        if (null == cb) {
            return false;
        }
        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            return Boolean.TRUE.equals(js.executeScript("return !!arguments[0].checked;", cb));
        }
        return null != cb.getAttribute("checked");
    }

    private void cleanupCreatedRoom() {

        UiHelper.dismissOverlays(this);
        if (!createdRoomId.isBlank() && !archivedRoom) {
            try {
                final TeamApiClient.ApiResult res = TeamApiClient.archiveRoomRaw(createdRoomId, "", "");
                archivedRoom = res.is2xx();
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
        try {
            setShowArchivedChecked(false);
        } catch (final Exception ignored) {
            // Best-effort reset of Show archived checkbox
        }
        try {
            ensureGeneralSelected();
            if (!createdRoomId.isBlank()) {
                final String roomItemLoc = descriptor(MEETING_CHANNEL_BY_ID, createdRoomId);
                UiHelper.waitUntil(this, Duration.ofSeconds(6), "Archived BT-30 room to disappear from active rail",
                        () -> !UiHelper.isDisplayedFast(roomItemLoc));
            }
        } catch (final Exception ignored) {
            // Best-effort navigation back to #general
        }
    }

    private String readComposerValue() {

        if (!UiHelper.isPresentFast(MEETING_COMPOSER_INPUT)) {
            return "";
        }
        final String v = readInput(UiHelper.findRaw(this, MEETING_COMPOSER_INPUT));
        return null == v ? "" : v;
    }

    private String readHeaderText() {

        if (!UiHelper.isPresentFast(MEETING_HEADER)) {
            return "";
        }
        final WebElement el = UiHelper.findRaw(this, MEETING_HEADER);
        UiHelper.scrollIntoView(el);
        return el.getText().trim();
    }

    private String readSettingsButtonText() {

        if (!UiHelper.isPresentFast(MEETING_CHANNEL_SETTINGS_BUTTON)) {
            return "";
        }
        final WebElement el = UiHelper.findRaw(this, MEETING_CHANNEL_SETTINGS_BUTTON);
        UiHelper.scrollIntoView(el);
        return el.getText().trim();
    }

    private static String readTooltipText(final WebElement tooltip) {

        final String domProp = tooltip.getDomProperty("text");
        if (null != domProp && !domProp.isBlank()) {
            return domProp.trim();
        }
        final String attr = tooltip.getAttribute("text");
        return null == attr ? "" : attr.trim();
    }
}
