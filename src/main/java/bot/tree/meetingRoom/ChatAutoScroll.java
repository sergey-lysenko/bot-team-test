package bot.tree.meetingRoom;

import bot.shared.util.ChatScrollValidator;
import bot.shared.util.UiHelper;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import static bot.shared.Locators.MEETING_CHAT_LOG;
import static bot.shared.Locators.MEETING_CHAT_LOG_TESTID;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of {@code ChatScrollHelper} auto-scroll-to-bottom on Meeting Room
 * ({@code data-testid="meeting-chat-log"}): verifies initial bottom pinning after Markdown render,
 * user scroll-up disengagement ({@code data-stick-to-bottom="false"}), re-engagement on return
 * to bottom, and clean bottom restoration in {@code finals()}.
 */
@SuppressWarnings("unused")
public class ChatAutoScroll extends Leaf {

    private boolean testIdPresent = false;
    private ChatScrollValidator.ScrollMetrics initial;
    private boolean exercisedScrollUp = false;
    private ChatScrollValidator.ScrollMetrics afterScrollUp;
    private ChatScrollValidator.ScrollMetrics afterReengage;

    @Override
    public final void action() throws SafeguardException {

        testIdPresent = false;
        initial = null;
        exercisedScrollUp = false;
        afterScrollUp = null;
        afterReengage = null;

        testIdPresent = UiHelper.isPresentFast(MEETING_CHAT_LOG_TESTID);
        assertTrue(testIdPresent, "Meeting Room chatLog missing data-testid='meeting-chat-log'");

        final WebElement chatLog = find(MEETING_CHAT_LOG_TESTID);
        initial = ChatScrollValidator.waitForPinnedAtBottom(this, chatLog);

        if (initial.isScrollablePastThreshold()) {
            exercisedScrollUp = true;
            afterScrollUp = ChatScrollValidator.scrollUpToTopAndWaitDisengage(this, chatLog);
            afterReengage = ChatScrollValidator.scrollBackToBottomAndWaitReengage(this, chatLog);
        }
    }

    @Override
    public final void finals() {

        if (UiHelper.isPresentFast(MEETING_CHAT_LOG_TESTID)) {
            ChatScrollValidator.restoreBottomScroll(this, find(MEETING_CHAT_LOG_TESTID));
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(MEETING_CHAT_LOG);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(testIdPresent, "Meeting Room chatLog missing data-testid='meeting-chat-log'");
        assertTrue(null != initial && initial.isStickTrue(),
                "Expected Meeting Room chatLog data-stick-to-bottom='true' on load, got: " + initial);
        assertTrue(initial.isAtBottom(),
                "Expected Meeting Room chatLog pinned at bottom (dist <= " + ChatScrollValidator.BOTTOM_TOLERANCE_PX
                        + "px), got dist=" + initial.distanceFromBottom() + "px (" + initial + ")");
        if (exercisedScrollUp) {
            assertTrue(null != afterScrollUp && afterScrollUp.isStickFalse(),
                    "Expected Meeting Room chatLog to set data-stick-to-bottom='false' after user scroll-up, got: " + afterScrollUp);
            assertTrue(null != afterReengage && afterReengage.isStickTrue() && afterReengage.isAtBottom(),
                    "Expected Meeting Room chatLog to re-engage stick-to-bottom on return to bottom, got: " + afterReengage);
        }
        return true;
    }
}
