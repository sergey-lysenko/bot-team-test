package bot.tree.meetingRoom;

import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import bot.shared.util.ViewportHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static bot.shared.Locators.MEETING_CHANNEL_BY_ID;
import static bot.shared.Locators.MEETING_CHAT_COL;
import static bot.shared.Locators.MEETING_NOTIFY_BAR;
import static bot.shared.Locators.MEETING_PANE_ALL;
import static bot.shared.Locators.MEETING_PANE_BAR;
import static bot.shared.Locators.MEETING_PANE_CHAT;
import static bot.shared.Locators.MEETING_PANE_SIDEBAR;
import static bot.shared.Locators.MEETING_ROSTER_ITEM;
import static bot.shared.Locators.MEETING_ROSTER_SELECTED;
import static bot.shared.Locators.MEETING_SELECT_ALL_BUTTON;
import static bot.shared.Locators.MEETING_SELECT_NONE_BUTTON;
import static bot.shared.Locators.MEETING_SIDEBAR;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies Meeting Room participant roster parity against {@code /api/v1/room/messages},
 * exercises {@code All} / {@code None} / single-participant selection toggles without sending,
 * and on narrow/mobile viewports verifies the {@code meeting-pane-bar} focus switcher
 * (including auto-switch to chat on channel tap).
 */
@SuppressWarnings("unused")
public class RosterSelection extends Leaf {

    private int expectedAgents = 0;
    private int renderedRoster = 0;
    private int selectedAfterAll = 0;
    private String notifyAfterAll = "";
    private int selectedAfterNone = -1;
    private int selectedAfterSingle = 0;
    private boolean mobilePaneBarExercised = false;
    private boolean mobileChatFocusOk = false;
    private boolean mobileSidebarAndChannelTapOk = false;
    private boolean mobileAllRestoredOk = false;

    @Override
    public final void action() throws SafeguardException {

        mobilePaneBarExercised = false;
        mobileChatFocusOk = false;
        mobileSidebarAndChannelTapOk = false;
        mobileAllRestoredOk = false;

        final TeamApiClient.RoomSnapshot snapshot = TeamApiClient.fetchRoomSnapshot("general");
        expectedAgents = snapshot.agentCount();
        renderedRoster = findAll(MEETING_ROSTER_ITEM, Duration.ZERO).size();

        UiHelper.clickVisible(this, MEETING_SELECT_ALL_BUTTON);
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "All roster participants to be selected",
                () -> findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).size() == renderedRoster);
        UiHelper.waitForIdle(this);
        selectedAfterAll = findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).size();
        notifyAfterAll = find(MEETING_NOTIFY_BAR).getText().trim();

        UiHelper.clickVisible(this, MEETING_SELECT_NONE_BUTTON);
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Roster selection to clear",
                () -> findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).isEmpty());
        UiHelper.waitForIdle(this);
        selectedAfterNone = findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).size();

        if (renderedRoster > 0) {
            UiHelper.clickVisible(this, MEETING_ROSTER_ITEM);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Single roster item to toggle selected",
                    () -> findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).size() == 1);
            selectedAfterSingle = findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).size();
            UiHelper.clickVisible(this, MEETING_SELECT_NONE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Roster selection to clear before mobile pane test",
                    () -> findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).isEmpty());
            UiHelper.waitForIdle(this);
        }

        if (ViewportHelper.isNarrow() && UiHelper.isDisplayedFast(MEETING_PANE_BAR)) {
            mobilePaneBarExercised = true;

            UiHelper.clickVisible(this, MEETING_PANE_CHAT);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Meeting Room chat focus mode to hide sidebar",
                    () -> UiHelper.isDisplayedFast(MEETING_CHAT_COL) && !UiHelper.isDisplayedFast(MEETING_SIDEBAR));
            mobileChatFocusOk = UiHelper.isDisplayedFast(MEETING_CHAT_COL) && !UiHelper.isDisplayedFast(MEETING_SIDEBAR);

            UiHelper.clickVisible(this, MEETING_PANE_SIDEBAR);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Meeting Room sidebar focus mode to hide chat",
                    () -> UiHelper.isDisplayedFast(MEETING_SIDEBAR) && !UiHelper.isDisplayedFast(MEETING_CHAT_COL));
            final boolean sidebarFocused = UiHelper.isDisplayedFast(MEETING_SIDEBAR)
                    && !UiHelper.isDisplayedFast(MEETING_CHAT_COL);

            final String generalChannelLoc = descriptor(MEETING_CHANNEL_BY_ID, "general");
            UiHelper.clickVisible(this, generalChannelLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Tapping channel in sidebar focus to auto-switch back to chat",
                    () -> UiHelper.isDisplayedFast(MEETING_CHAT_COL) && !UiHelper.isDisplayedFast(MEETING_SIDEBAR));
            mobileSidebarAndChannelTapOk = sidebarFocused
                    && UiHelper.isDisplayedFast(MEETING_CHAT_COL)
                    && !UiHelper.isDisplayedFast(MEETING_SIDEBAR);

            UiHelper.clickVisible(this, MEETING_PANE_ALL);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Meeting Room All pill to restore stacked panes",
                    () -> UiHelper.isDisplayedFast(MEETING_CHAT_COL) && UiHelper.isDisplayedFast(MEETING_SIDEBAR));
            UiHelper.waitForIdle(this);
            mobileAllRestoredOk = UiHelper.isDisplayedFast(MEETING_CHAT_COL) && UiHelper.isDisplayedFast(MEETING_SIDEBAR);
        }
    }

    @Override
    public final void finals() {

        if (UiHelper.isDisplayedFast(MEETING_PANE_ALL)
                && (!UiHelper.isDisplayedFast(MEETING_SIDEBAR) || !UiHelper.isDisplayedFast(MEETING_CHAT_COL))) {
            UiHelper.clickVisible(this, MEETING_PANE_ALL);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Meeting Room All pane to restore in finals",
                    () -> UiHelper.isDisplayedFast(MEETING_CHAT_COL) && UiHelper.isDisplayedFast(MEETING_SIDEBAR));
            UiHelper.waitForIdle(this);
        }
        if (!findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).isEmpty()
                && UiHelper.isPresentFast(MEETING_SELECT_NONE_BUTTON)) {
            UiHelper.clickVisible(this, MEETING_SELECT_NONE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Roster selection to clear in finals",
                    () -> findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).isEmpty());
            UiHelper.waitForIdle(this);
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(MEETING_SELECT_ALL_BUTTON)
                && UiHelper.isPresentFast(MEETING_SELECT_NONE_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertEquals(expectedAgents, renderedRoster,
                "Meeting Room participant count mismatch against /api/v1/room/messages");
        assertEquals(renderedRoster, selectedAfterAll, "Clicking 'All' did not select all participants");
        if (renderedRoster > 0) {
            assertTrue(notifyAfterAll.startsWith("Will wake in #"),
                    "Notify bar did not reflect selected participants: " + notifyAfterAll);
            final List<String> violations = new ArrayList<>();
            ListFormattingValidator.collectViolations("Meeting notify bar", notifyAfterAll, violations);
            assertTrue(violations.isEmpty(),
                    ListFormattingValidator.formatFailureMessage("Meeting Room notify bar", violations));
            assertEquals(1, selectedAfterSingle, "Clicking first participant did not select 1 item");
        }
        assertEquals(0, selectedAfterNone, "Clicking 'None' did not clear selected participants");
        if (mobilePaneBarExercised) {
            assertTrue(mobileChatFocusOk, "BT-12 Meeting Room mobile pane bar did not focus chat cleanly");
            assertTrue(mobileSidebarAndChannelTapOk,
                    "BT-12 Meeting Room sidebar focus or channel-tap auto-switch to chat failed");
            assertTrue(mobileAllRestoredOk, "BT-12 Meeting Room 'All' pill did not restore both chat and sidebar");
        }
        return true;
    }
}
