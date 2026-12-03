package bot.tree.meetingRoom;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;

import static bot.shared.Locators.DIALOG_BUTTON;
import static bot.shared.Locators.MEETING_CHANNEL_BY_ID;
import static bot.shared.Locators.MEETING_CHANNEL_ITEM;
import static bot.shared.Locators.MEETING_CHANNEL_LIST;
import static bot.shared.Locators.MEETING_CHANNEL_SETTINGS_BUTTON;
import static bot.shared.Locators.MEETING_HEADER;
import static bot.shared.Locators.MEETING_NEW_CHANNEL_BUTTON;
import static bot.shared.Locators.MEETING_NEW_CHANNEL_HOPS;
import static bot.shared.Locators.MEETING_NEW_CHANNEL_MEMBERS;
import static bot.shared.Locators.MEETING_NEW_CHANNEL_SLUG;
import static bot.shared.Locators.MEETING_ROSTER_ITEM;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-15} Dynamic Scoped Channels (Synapses) in Meeting Room:
 * reconciles the channel rail against {@code GET /api/v1/rooms}, verifies the {@code + New}
 * channel modal, and — on isolated DEV sandboxes ({@code isSandbox()}) — exercises channel creation,
 * canonical member-set deduplication (no parallel edges), HTTP {@code 403} isolation for non-members,
 * live {@code @Push} channel switching &amp; roster scoping, hop-cap updates, and archiving cleanup.
 */
@SuppressWarnings("unused")
public class ScopedChannels extends Leaf {

    private int apiActiveRooms = 0;
    private int uiChannelItems = 0;
    private boolean generalChannelPresent = false;
    private boolean newChannelDialogVerified = false;

    private boolean sandboxExercised = false;
    private boolean createdChannelOk = false;
    private boolean deduplicationVerified = false;
    private boolean outsiderReadBlocked403 = false;
    private boolean outsiderPostBlocked403 = false;
    private boolean memberAccessAllowed200 = false;
    private boolean liveChannelSwitchVerified = false;
    private boolean hopCapUpdateVerified = false;
    private boolean archiveCleanupVerified = false;

    private String createdRoomId = "";
    private boolean archivedRoom = false;

    @Override
    public final void action() throws SafeguardException {

        apiActiveRooms = 0;
        uiChannelItems = 0;
        generalChannelPresent = false;
        newChannelDialogVerified = false;
        sandboxExercised = false;
        createdChannelOk = false;
        deduplicationVerified = false;
        outsiderReadBlocked403 = false;
        outsiderPostBlocked403 = false;
        memberAccessAllowed200 = false;
        liveChannelSwitchVerified = false;
        hopCapUpdateVerified = false;
        archiveCleanupVerified = false;
        createdRoomId = "";
        archivedRoom = false;

        UiHelper.dismissOverlays(this);
        final List<TeamApiClient.RoomSummarySnapshot> activeRooms = TeamApiClient.fetchRooms("", false);
        apiActiveRooms = activeRooms.size();
        uiChannelItems = findAll(MEETING_CHANNEL_ITEM, Duration.ZERO).size();
        generalChannelPresent = UiHelper.isPresentFast(descriptor(MEETING_CHANNEL_BY_ID, "general"));

        // Verify + New channel creation dialog opens and cancels cleanly
        UiHelper.clickVisible(this, MEETING_NEW_CHANNEL_BUTTON);
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Create Scoped Channel dialog to open",
                () -> UiHelper.isPresentFast(MEETING_NEW_CHANNEL_MEMBERS)
                        && UiHelper.isPresentFast(MEETING_NEW_CHANNEL_SLUG)
                        && UiHelper.isPresentFast(MEETING_NEW_CHANNEL_HOPS));
        newChannelDialogVerified = UiHelper.isPresentFast(MEETING_NEW_CHANNEL_MEMBERS)
                && UiHelper.isPresentFast(MEETING_NEW_CHANNEL_SLUG)
                && UiHelper.isPresentFast(MEETING_NEW_CHANNEL_HOPS);
        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Cancel"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Create Scoped Channel dialog to close",
                () -> !UiHelper.hasOpenedDialog());
        UiHelper.waitForIdle(this);

        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        if (!health.isSandbox()) {
            return;
        }

        // Gather 3 distinct enabled agents from sandbox (2 members + 1 outsider)
        final List<String> allAgentIds = TeamApiClient.fetchWorkspaces().stream()
                .flatMap(w -> w.agents().stream())
                .map(TeamApiClient.AgentSummary::id)
                .toList();
        if (allAgentIds.size() < 3) {
            return;
        }
        final String memberA = allAgentIds.get(0);
        final String memberB = allAgentIds.get(1);
        final String outsider = allAgentIds.get(2);
        sandboxExercised = true;

        final String uniqueSlug = "qa-bt15-" + (System.currentTimeMillis() % 100000);
        final TeamApiClient.ApiResult createRes = TeamApiClient.createOrFindRoomRaw(
                uniqueSlug, "QA Scoped Sync", "BT-15 E2E isolation verification",
                List.of(memberA, memberB), "user", 3);
        assertTrue(createRes.is2xx(), "Failed to create scoped channel: HTTP " + createRes.statusCode() + " " + createRes.body());
        final boolean createdFirst = createRes.json().path("created").asBoolean(false);
        final TeamApiClient.RoomSummarySnapshot room = TeamApiClient.parseRoomSummary(createRes.json().path("room"));
        createdRoomId = room.id();
        createdChannelOk = !createdRoomId.isBlank() && room.members().size() == 2 && room.maxAutoHops() == 3;

        // Deduplication (no parallel edges): reversed member list with different slug reuses active channel
        final TeamApiClient.ApiResult dupRes = TeamApiClient.createOrFindRoomRaw(
                uniqueSlug + "-dup", "Duplicate Attempt", "Should reuse",
                List.of(memberB, memberA), "user", 5);
        deduplicationVerified = dupRes.is2xx()
                && !dupRes.json().path("created").asBoolean(true)
                && createdRoomId.equals(dupRes.json().path("room").path("id").asText(""));

        // Scoped member isolation: outsider gets HTTP 403 on read & post; member gets HTTP 200
        outsiderReadBlocked403 = TeamApiClient.fetchRoomMessagesRaw(createdRoomId, outsider).statusCode() == 403;
        outsiderPostBlocked403 = TeamApiClient.postRoomMessageAsAgentRaw(
                createdRoomId, outsider, "Unauthorized probe").statusCode() == 403;
        final TeamApiClient.ApiResult memberRead = TeamApiClient.fetchRoomMessagesRaw(createdRoomId, memberA);
        final TeamApiClient.ApiResult memberPost = TeamApiClient.postRoomMessageAsAgentRaw(
                createdRoomId, memberA, "[QA] BT-15 scoped channel member check (dispatch=false).");
        memberAccessAllowed200 = memberRead.statusCode() == 200 && memberPost.statusCode() == 200;

        // Live @Push appearance in UI channel rail + click to switch room & verify scoped roster
        final String roomItemLoc = descriptor(MEETING_CHANNEL_BY_ID, createdRoomId);
        UiHelper.waitUntil(this, Duration.ofSeconds(10), "Scoped channel to appear in rail via @Push",
                () -> UiHelper.isDisplayedFast(roomItemLoc));
        UiHelper.clickVisible(this, roomItemLoc);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room header to switch to scoped channel",
                () -> find(MEETING_HEADER).getText().contains("#" + createdRoomId)
                        && findAll(MEETING_ROSTER_ITEM, Duration.ZERO).size() == 2);
        final String headerText = find(MEETING_HEADER).getText().trim();
        final String hopsTextBefore = find(MEETING_CHANNEL_SETTINGS_BUTTON).getText().trim();
        liveChannelSwitchVerified = headerText.contains("#" + createdRoomId)
                && findAll(MEETING_ROSTER_ITEM, Duration.ZERO).size() == 2
                && hopsTextBefore.contains("/3");

        // Update hop cap to unlimited (0) -> verify live @Push updates settings button to ∞
        TeamApiClient.updateRoomConfig(createdRoomId, "", null, null, 0);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Channel hop cap button to update to unlimited via @Push",
                () -> find(MEETING_CHANNEL_SETTINGS_BUTTON).getText().contains("\u221E"));
        hopCapUpdateVerified = find(MEETING_CHANNEL_SETTINGS_BUTTON).getText().contains("\u221E");

        // Archive channel cleanly and switch back to #general
        final TeamApiClient.ApiResult archiveRes = TeamApiClient.archiveRoomRaw(createdRoomId, "", "");
        archivedRoom = archiveRes.is2xx();
        final String generalLoc = descriptor(MEETING_CHANNEL_BY_ID, "general");
        UiHelper.clickVisible(this, generalLoc);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room to switch back to #general and hide archived channel",
                () -> find(MEETING_HEADER).getText().contains("#general")
                        && !UiHelper.isDisplayedFast(roomItemLoc));
        archiveCleanupVerified = archivedRoom
                && find(MEETING_HEADER).getText().contains("#general")
                && !UiHelper.isDisplayedFast(roomItemLoc);

        // Keep createdFirst referenced for strict check when channel did not pre-exist
        if (!createdFirst && !deduplicationVerified) {
            createdChannelOk = false;
        }
    }

    @Override
    public final void finals() {

        UiHelper.dismissOverlays(this);
        if (!createdRoomId.isBlank() && !archivedRoom) {
            try {
                TeamApiClient.archiveRoomRaw(createdRoomId, "", "");
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
        final String generalLoc = descriptor(MEETING_CHANNEL_BY_ID, "general");
        if (UiHelper.isDisplayedFast(generalLoc)
                && UiHelper.isPresentFast(MEETING_HEADER)
                && !find(MEETING_HEADER).getText().contains("#general")) {
            UiHelper.clickVisible(this, generalLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Meeting Room to return to #general in finals",
                    () -> find(MEETING_HEADER).getText().contains("#general"));
            UiHelper.waitForIdle(this);
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(MEETING_CHANNEL_LIST) && UiHelper.isPresentFast(MEETING_NEW_CHANNEL_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(generalChannelPresent, "Meeting Room channel rail missing #general item");
        assertEquals(apiActiveRooms, uiChannelItems,
                "Rendered active channels in rail disagree with GET /api/v1/rooms");
        assertTrue(newChannelDialogVerified, "Create Scoped Channel (+ New) dialog missing expected controls");
        if (sandboxExercised) {
            assertTrue(createdChannelOk, "Failed to create scoped 2-persona channel with configured hop cap");
            assertTrue(deduplicationVerified, "Canonical member-set deduplication did not reuse existing active channel");
            assertTrue(outsiderReadBlocked403, "Non-member GET /api/v1/room/messages was not blocked with HTTP 403");
            assertTrue(outsiderPostBlocked403, "Non-member POST /api/v1/room/messages was not blocked with HTTP 403");
            assertTrue(memberAccessAllowed200, "Channel member read/post did not succeed with HTTP 200");
            assertTrue(liveChannelSwitchVerified, "Scoped channel did not appear via @Push or scope roster to 2 members");
            assertTrue(hopCapUpdateVerified, "Updating channel hop cap to 0 did not update UI button to ∞");
            assertTrue(archiveCleanupVerified, "Archiving scoped channel did not hide it from active rail");
        }
        return true;
    }
}
