package bot.tree.meetingRoom;

import bot.shared.View;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import bot.shared.util.ViewportHelper;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;

import static bot.shared.Locators.MEETING_AMBIENT_PILL;
import static bot.shared.Locators.MEETING_ROSTER_ITEM;
import static bot.shared.Locators.MEETING_ROSTER_ITEM_BY_AGENT;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-14} Ambient Meeting Room Catch-Ups UI ({@code data-testid="meeting-ambient-pill"}
 * and participant roster tooltips/unread suffixes) against {@code GET /api/v1/room/checkins}.
 * <p>
 * On isolated DEV sandboxes ({@code isSandbox()}), also exercises live {@code @Push} pill &amp;
 * tooltip updates, per-agent toggle on multi-word role slug {@code multi-role-lab/qa-lead},
 * zero-LLM {@code dryRun=true} unread detection → {@code DRY_RUN} → {@code SKIPPED_NO_UNREAD}
 * watermark &amp; {@code quietStreak} lifecycle, unknown-agent HTTP {@code 400}, and pill click
 * navigation to {@code /settings} — restoring all state cleanly in {@code finals()}.
 */
@SuppressWarnings("unused")
public class AmbientCatchUp extends Leaf {

    private static final String TARGET_WS = "solo-sandbox";
    private static final String TARGET_ROLE = "dev";
    private static final String TARGET_AGENT_ID = TARGET_WS + "/" + TARGET_ROLE;
    private static final String MULTI_WORD_WS = "multi-role-lab";
    private static final String MULTI_WORD_ROLE_SLUG = "qa-lead";
    private static final String MULTI_WORD_AGENT_ID = "multi-role-lab/qa lead";

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.CheckinOverview initialOverview;
    private String initialPillText = "";
    private boolean rosterTooltipsValid = false;

    private boolean sandboxExercised = false;
    private boolean livePushPillUpdated = false;
    private boolean toggleRoundtripOk = false;
    private boolean unreadBadgeAppeared = false;
    private boolean dryRunVerified = false;
    private boolean unreadBadgeCleared = false;
    private boolean secondTriggerSkipped = false;
    private boolean unknownAgentRejected = false;
    private boolean pillNavigationVerified = true;

    private boolean configMutated = false;
    private boolean toggledMultiWord = false;
    private boolean navigatedToSettings = false;

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        initialOverview = TeamApiClient.fetchRoomCheckins();
        sandboxExercised = false;
        livePushPillUpdated = false;
        toggleRoundtripOk = false;
        unreadBadgeAppeared = false;
        dryRunVerified = false;
        unreadBadgeCleared = false;
        secondTriggerSkipped = false;
        unknownAgentRejected = false;
        pillNavigationVerified = true;
        configMutated = false;
        toggledMultiWord = false;
        navigatedToSettings = false;

        initialPillText = readTextSafe(MEETING_AMBIENT_PILL);
        final List<WebElement> rosterItems = findAll(MEETING_ROSTER_ITEM, Duration.ZERO);
        rosterTooltipsValid = !rosterItems.isEmpty() && rosterItems.stream().allMatch(el -> {
            final String title = el.getAttribute("title");
            return null != title
                    && title.contains("Ambient catch-up:")
                    && title.contains("Unread:")
                    && title.contains("Last:")
                    && title.contains("Next check:");
        });

        if (!health.isSandbox()) {
            return;
        }
        sandboxExercised = true;

        try {
            // 1. Enable ambient catch-ups via API and verify live @Push update on meeting-ambient-pill (BT-14 + BT-59 modes)
            configMutated = true;
            if (initialOverview.supportsModes()) {
                final TeamApiClient.CheckinOverview piggybackCfg =
                        TeamApiClient.updateRoomCheckinsConfig(true, 30, 120, 300, "low", 1, "piggyback");
                final String expectedPiggybackPill = expectedPillText(piggybackCfg);
                UiHelper.waitUntil(this, Duration.ofSeconds(10), "meeting-ambient-pill to show piggyback via @Push",
                        () -> expectedPiggybackPill.equals(readTextSafe(MEETING_AMBIENT_PILL)));
                final boolean piggybackPillOk = expectedPiggybackPill.equals(readTextSafe(MEETING_AMBIENT_PILL));

                final TeamApiClient.CheckinOverview triageCfg =
                        TeamApiClient.updateRoomCheckinsConfig(true, 30, 120, 300, "low", 1, "triage");
                final String expectedTriagePill = expectedPillText(triageCfg);
                UiHelper.waitUntil(this, Duration.ofSeconds(10), "meeting-ambient-pill to show triage via @Push",
                        () -> expectedTriagePill.equals(readTextSafe(MEETING_AMBIENT_PILL)));
                livePushPillUpdated = piggybackPillOk && expectedTriagePill.equals(readTextSafe(MEETING_AMBIENT_PILL));

                // Restore piggyback mode before dry-run/watermark verification
                TeamApiClient.updateRoomCheckinsConfig(true, 30, 120, 300, "low", 1, "piggyback");
            } else {
                TeamApiClient.updateRoomCheckinsConfig(true, 30, 120, 300, "low", 1);
                final String expectedActivePill = "👀 Ambient: 30\u2013120m";
                UiHelper.waitUntil(this, Duration.ofSeconds(10), "meeting-ambient-pill to update live via @Push",
                        () -> expectedActivePill.equals(readTextSafe(MEETING_AMBIENT_PILL)));
                livePushPillUpdated = expectedActivePill.equals(readTextSafe(MEETING_AMBIENT_PILL));
            }

            // 2. Per-agent toggle roundtrip exercising multi-word role slug resolution (multi-role-lab/qa-lead)
            final String turingLoc = descriptor(MEETING_ROSTER_ITEM_BY_AGENT, MULTI_WORD_AGENT_ID);
            toggledMultiWord = true;
            final TeamApiClient.AgentCheckinSnapshot disabledTuring =
                    TeamApiClient.toggleAgentCheckin(MULTI_WORD_WS, MULTI_WORD_ROLE_SLUG, false);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Turing roster tooltip to show Ambient catch-up: off",
                    () -> readTitleSafe(turingLoc).contains("Ambient catch-up: off"));
            final TeamApiClient.AgentCheckinSnapshot enabledTuring =
                    TeamApiClient.toggleAgentCheckin(MULTI_WORD_WS, MULTI_WORD_ROLE_SLUG, true);
            toggledMultiWord = false;
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Turing roster tooltip to show Ambient catch-up: on",
                    () -> readTitleSafe(turingLoc).contains("Ambient catch-up: on"));
            toggleRoundtripOk = MULTI_WORD_AGENT_ID.equals(disabledTuring.agentId())
                    && !disabledTuring.enabled()
                    && MULTI_WORD_AGENT_ID.equals(enabledTuring.agentId())
                    && enabledTuring.enabled();

            // 3. Deterministic zero-LLM unread watermark -> DRY_RUN -> SKIPPED_NO_UNREAD + quietStreak lifecycle
            final TeamApiClient.AgentCheckinSnapshot baselineAgent =
                    TeamApiClient.fetchRoomCheckins().findAgent(TARGET_AGENT_ID);
            if (null != baselineAgent && baselineAgent.unreadCount() > 0) {
                TeamApiClient.triggerAgentCheckinRaw(TARGET_WS, TARGET_ROLE, true);
            }

            final String nikolaLoc = descriptor(MEETING_ROSTER_ITEM_BY_AGENT, TARGET_AGENT_ID);
            final String probeMarker = "BT-14 ambient unread watermark verification probe";
            final TeamApiClient.ApiResult postRes = TeamApiClient.postRoomMessageNoDispatch(
                    "general", "[QA] " + probeMarker + " (dispatch=false).");
            assertTrue(postRes.is2xx(), "Failed to post sandbox unread probe message: HTTP " + postRes.statusCode());

            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Nikola roster item to show unread suffix via @Push",
                    () -> readTextSafe(nikolaLoc).contains("unread")
                            && !readTitleSafe(nikolaLoc).contains("Unread: 0"));
            unreadBadgeAppeared = readTextSafe(nikolaLoc).contains("unread");

            final TeamApiClient.ApiResult dryRunRes = TeamApiClient.triggerAgentCheckinRaw(TARGET_WS, TARGET_ROLE, true);
            final TeamApiClient.TriggerSnapshot dryRun = TeamApiClient.parseTriggerSnapshot(dryRunRes.json());
            final boolean previewValid = initialOverview.supportsModes()
                    ? (dryRun.promptPreview().startsWith("[AMBIENT ROOM CATCH-UP")
                            && (dryRun.promptPreview().contains("cockpit-room show")
                                    || dryRun.promptPreview().contains("NO_ACTION")))
                    : (dryRun.promptPreview().startsWith("[AMBIENT ROOM CATCH-UP #general]")
                            && dryRun.promptPreview().contains("NO_ACTION"));
            dryRunVerified = dryRunRes.statusCode() == 200
                    && dryRun.dryRun()
                    && TARGET_AGENT_ID.equals(dryRun.agentId())
                    && "DRY_RUN".equals(dryRun.outcome())
                    && dryRun.unreadCount() >= 1
                    && dryRun.runId().isBlank()
                    && previewValid
                    && dryRun.promptPreview().contains(probeMarker)
                    && !dryRun.nextCheckAt().isBlank();

            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Nikola unread badge to clear after dryRun=true",
                    () -> !readTextSafe(nikolaLoc).contains("unread")
                            && readTitleSafe(nikolaLoc).contains("Unread: 0")
                            && readTitleSafe(nikolaLoc).contains("Last: DRY_RUN"));
            unreadBadgeCleared = !readTextSafe(nikolaLoc).contains("unread")
                    && readTitleSafe(nikolaLoc).contains("Unread: 0");

            final TeamApiClient.ApiResult secondRes = TeamApiClient.triggerAgentCheckinRaw(TARGET_WS, TARGET_ROLE, true);
            final TeamApiClient.TriggerSnapshot second = TeamApiClient.parseTriggerSnapshot(secondRes.json());
            final TeamApiClient.AgentCheckinSnapshot afterSecond =
                    TeamApiClient.fetchRoomCheckins().findAgent(TARGET_AGENT_ID);
            secondTriggerSkipped = secondRes.statusCode() == 200
                    && "SKIPPED_NO_UNREAD".equals(second.outcome())
                    && second.unreadCount() == 0
                    && second.promptPreview().isBlank()
                    && null != afterSecond
                    && afterSecond.quietStreak() >= 1
                    && "SKIPPED_NO_UNREAD".equals(afterSecond.lastOutcome());

            final TeamApiClient.ApiResult ghostRes = TeamApiClient.triggerAgentCheckinRaw("alpha-lab", "ghost", true);
            unknownAgentRejected = ghostRes.statusCode() == 400;

            // 4. Clicking meeting-ambient-pill navigates to /settings (desktop viewport)
            if (!ViewportHelper.isNarrow() && UiHelper.isDisplayedFast(MEETING_AMBIENT_PILL)) {
                UiHelper.clickVisible(this, MEETING_AMBIENT_PILL);
                UiHelper.waitUntil(this, Duration.ofSeconds(10), "Ambient pill click to navigate to /settings",
                        () -> View.SETTINGS.matchesUrl(UiHelper.currentUrl()));
                UiHelper.waitForIdle(this);
                navigatedToSettings = true;
                pillNavigationVerified = View.SETTINGS.matchesUrl(UiHelper.currentUrl());
            }
        } finally {
            restoreSandboxConfig();
        }
    }

    @Override
    public final void finals() {

        restoreSandboxConfig();
        if (navigatedToSettings) {
            UiHelper.navigate(this, View.MEETING_ROOM);
            navigatedToSettings = false;
        }
        if (null != initialOverview && UiHelper.isPresentFast(MEETING_AMBIENT_PILL)) {
            final String restoredPill = expectedPillText(initialOverview);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "meeting-ambient-pill to restore in finals",
                    () -> restoredPill.equals(readTextSafe(MEETING_AMBIENT_PILL)));
            UiHelper.waitForIdle(this);
        }
    }

    private void restoreSandboxConfig() {

        if (toggledMultiWord) {
            try {
                TeamApiClient.toggleAgentCheckin(MULTI_WORD_WS, MULTI_WORD_ROLE_SLUG, true);
            } catch (final Exception ignored) {
                // Best-effort restore
            }
            toggledMultiWord = false;
        }
        if (configMutated && null != initialOverview) {
            try {
                TeamApiClient.updateRoomCheckinsConfig(
                        initialOverview.enabled(),
                        initialOverview.minMinutes(),
                        initialOverview.maxMinutes(),
                        initialOverview.maxQuietMinutes(),
                        initialOverview.effort(),
                        initialOverview.maxConcurrent(),
                        initialOverview.mode());
            } catch (final Exception ignored) {
                // Best-effort restore
            }
            configMutated = false;
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(MEETING_AMBIENT_PILL);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertEquals(expectedPillText(initialOverview), initialPillText,
                "Meeting Room ambient status pill disagrees with /api/v1/room/checkins");
        assertTrue(rosterTooltipsValid,
                "One or more Meeting Room roster items missing BT-14 Ambient catch-up/Unread/Last/Next check tooltip");
        if (sandboxExercised) {
            assertTrue(livePushPillUpdated, "meeting-ambient-pill did not update live via @Push after config change");
            assertTrue(toggleRoundtripOk,
                    "Per-agent toggle roundtrip failed for multi-word role slug " + MULTI_WORD_WS + "/" + MULTI_WORD_ROLE_SLUG);
            assertTrue(unreadBadgeAppeared, "Nikola roster item did not display unread suffix after untagged room post");
            assertTrue(dryRunVerified,
                    "POST .../trigger?dryRun=true did not return DRY_RUN with valid [AMBIENT ROOM CATCH-UP #general] / NO_ACTION prompt preview and zero LLM runId");
            assertTrue(unreadBadgeCleared, "Nikola unread badge did not clear via @Push after dryRun=true");
            assertTrue(secondTriggerSkipped,
                    "Second dryRun=true trigger with 0 unread did not return SKIPPED_NO_UNREAD and increment quietStreak");
            assertTrue(unknownAgentRejected, "Expected HTTP 400 for unknown agent trigger (alpha-lab/ghost)");
            assertTrue(pillNavigationVerified, "Clicking meeting-ambient-pill did not navigate to /settings");
        }
        return true;
    }

    public static String expectedPillText(final TeamApiClient.CheckinOverview overview) {

        if (null == overview || !overview.enabled()) {
            return "👀 Ambient: off";
        }
        if ("piggyback".equalsIgnoreCase(overview.mode())) {
            return "👀 Ambient: piggyback";
        }
        if ("triage".equalsIgnoreCase(overview.mode())) {
            return "👀 Ambient: triage " + overview.minMinutes() + "\u2013" + overview.maxMinutes() + "m";
        }
        return "👀 Ambient: " + overview.minMinutes() + "\u2013" + overview.maxMinutes() + "m";
    }

    private String readTextSafe(final String locator) {

        if (!UiHelper.isPresentFast(locator)) {
            return "";
        }
        final WebElement el = UiHelper.findRaw(this, locator);
        final String visible = el.getText();
        if (null != visible && !visible.isBlank()) {
            return visible.trim();
        }
        final String raw = el.getDomProperty("textContent");
        return null == raw ? "" : raw.trim();
    }

    private String readTitleSafe(final String locator) {

        if (!UiHelper.isPresentFast(locator)) {
            return "";
        }
        final String title = UiHelper.findRaw(this, locator).getAttribute("title");
        return null == title ? "" : title.trim();
    }
}
