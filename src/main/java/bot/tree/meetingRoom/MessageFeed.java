package bot.tree.meetingRoom;

import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.TeamDataValidator;
import bot.shared.util.UiHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static bot.shared.Locators.MEETING_CHAT_LOG;
import static bot.shared.Locators.MEETING_CHAT_LOG_TESTID;
import static bot.shared.Locators.MEETING_CLEAR_BUTTON;
import static bot.shared.Locators.MEETING_MESSAGE_CARD;
import static bot.shared.Locators.MEETING_MESSAGE_HEADER;
import static bot.shared.Locators.MEETING_MSG_COUNT_PILL;
import static bot.shared.Locators.MEETING_PUSH_PILL;
import static bot.shared.Locators.MEETING_SEND_BUTTON;
import static bot.shared.Locators.MEETING_SUBJECT_HIT;
import static bot.shared.Locators.MEETING_SUBJECT_ROW;
import static bot.shared.Locators.MEETING_VIEW_FULL_BUTTON;
import static bot.shared.Locators.MEETING_VIEW_MODE_TOGGLE;
import static bot.shared.Locators.MEETING_VIEW_SUBJECTS_BUTTON;
import static bot.shared.Locators.MEETING_WAKE_TOOLTIP;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies Meeting Room {@code @Push} badge, message count pill, rendered cards against
 * {@code /api/v1/room/messages}, human-readable comma-space formatting across recipient
 * headers ({@code · → ...}) and {@code ⚡ Wake} tooltips, and read-only BT-68
 * {@code Full}/{@code Subjects} view-mode toggle &amp; inline expand/collapse when present.
 */
@SuppressWarnings("unused")
public class MessageFeed extends Leaf {

    private int apiMessageCount = 0;
    private int pillMessageCount = -1;
    private int renderedCardCount = 0;
    private boolean chromePresent = false;
    private boolean viewModeTogglePresent = false;
    private boolean subjectsToggleVerified = true;
    private List<String> listFormattingViolations = List.of();

    @Override
    public final void action() throws SafeguardException {

        final TeamApiClient.RoomSnapshot snapshot = TeamApiClient.fetchRoomSnapshot("general");
        apiMessageCount = snapshot.messageCount();
        pillMessageCount = TeamDataValidator.parseMessageCountPill(find(MEETING_MSG_COUNT_PILL).getText());
        renderedCardCount = findAll(MEETING_MESSAGE_CARD, Duration.ZERO).size();
        chromePresent = UiHelper.isPresentFast(MEETING_PUSH_PILL)
                && UiHelper.isPresentFast(MEETING_CHAT_LOG)
                && UiHelper.isPresentFast(MEETING_SEND_BUTTON)
                && UiHelper.isPresentFast(MEETING_CLEAR_BUTTON);

        final List<String> violations = new ArrayList<>();
        for (final WebElement header : findAll(MEETING_MESSAGE_HEADER, Duration.ZERO)) {
            ListFormattingValidator.collectViolations("Meeting message header", header.getText().trim(), violations);
        }
        for (final WebElement tooltip : findAll(MEETING_WAKE_TOOLTIP, Duration.ZERO)) {
            final String text = readTooltipText(tooltip);
            ListFormattingValidator.collectViolations("Meeting Wake tooltip", text, violations);
        }
        listFormattingViolations = List.copyOf(violations);

        viewModeTogglePresent = UiHelper.isPresentFast(MEETING_VIEW_MODE_TOGGLE);
        if (viewModeTogglePresent) {
            subjectsToggleVerified = verifySubjectsToggleReadOnly();
        } else {
            subjectsToggleVerified = true;
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(MEETING_MSG_COUNT_PILL);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(chromePresent, "Meeting Room header/composer controls missing");
        assertTrue(pillMessageCount >= 0, "Failed to parse Meeting Room message count pill");
        assertEquals(pillMessageCount, renderedCardCount,
                "Rendered Meeting Room message cards count disagrees with message count pill");
        assertTrue(renderedCardCount >= apiMessageCount,
                "Rendered Meeting Room cards (" + renderedCardCount
                        + ") fewer than API snapshot (" + apiMessageCount + ")");
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("Meeting Room feed", listFormattingViolations));
        if (viewModeTogglePresent) {
            assertTrue(subjectsToggleVerified,
                    "BT-68 Meeting Room Full/Subjects view-mode toggle or inline expand/collapse failed");
        }
        return true;
    }

    private boolean verifySubjectsToggleReadOnly() {

        try {
            final boolean defaultFull = "full".equals(readAttr(MEETING_CHAT_LOG_TESTID, "data-view-mode"))
                    && "true".equals(readAttr(MEETING_VIEW_FULL_BUTTON, "aria-pressed"));
            UiHelper.scrollIntoView(UiHelper.findRaw(this, MEETING_VIEW_SUBJECTS_BUTTON));
            UiHelper.clickVisible(this, MEETING_VIEW_SUBJECTS_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room to switch to Subjects mode",
                    () -> "subjects".equals(readAttr(MEETING_CHAT_LOG_TESTID, "data-view-mode"))
                            && "true".equals(readAttr(MEETING_VIEW_SUBJECTS_BUTTON, "aria-pressed")));
            UiHelper.waitForIdle(this);
            UiHelper.assertNoHorizontalOverflow("Meeting Room Subjects mode");

            final int compactRows = findAll(MEETING_SUBJECT_ROW, Duration.ZERO).size();
            boolean rowCountOk = (renderedCardCount == 0) || (compactRows >= renderedCardCount);
            boolean inlineToggleOk = true;
            if (compactRows > 0) {
                final List<WebElement> hits = findAll(MEETING_SUBJECT_HIT, Duration.ZERO);
                final WebElement lastHit = hits.get(hits.size() - 1);
                final List<WebElement> cards = findAll(MEETING_MESSAGE_CARD, Duration.ZERO);
                final WebElement lastCard = cards.get(cards.size() - 1);
                final String msgId = lastCard.getAttribute("data-message-id");
                UiHelper.scrollIntoView(lastHit);
                UiHelper.clickElement(this, lastHit);
                UiHelper.waitUntil(this, Duration.ofSeconds(6), "Compact subject card to expand inline",
                        () -> isCardCollapsedState(msgId, "false"));
                final List<WebElement> hitsAfter = findAll(MEETING_SUBJECT_HIT, Duration.ZERO);
                final WebElement hitToCollapse = hitsAfter.get(hitsAfter.size() - 1);
                UiHelper.scrollIntoView(hitToCollapse);
                UiHelper.clickElement(this, hitToCollapse);
                UiHelper.waitUntil(this, Duration.ofSeconds(6), "Compact subject card to collapse inline",
                        () -> isCardCollapsedState(msgId, "true"));
                inlineToggleOk = isCardCollapsedState(msgId, "true");
            }
            return defaultFull && rowCountOk && inlineToggleOk;
        } finally {
            restoreFullViewMode();
        }
    }

    private void restoreFullViewMode() {

        try {
            if (UiHelper.isPresentFast(MEETING_VIEW_FULL_BUTTON)) {
                UiHelper.scrollIntoView(UiHelper.findRaw(this, MEETING_VIEW_FULL_BUTTON));
                UiHelper.clickVisible(this, MEETING_VIEW_FULL_BUTTON);
                UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room to restore Full mode",
                        () -> "full".equals(readAttr(MEETING_CHAT_LOG_TESTID, "data-view-mode")));
                UiHelper.waitForIdle(this);
            }
        } catch (final Exception ignored) {
            // Best-effort restore
        }
        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            try {
                js.executeScript("try { window.localStorage.removeItem('bot_team_meeting_view_mode'); } catch (_e) {}");
            } catch (final Exception ignored) {
                // Best-effort localStorage cleanup
            }
        }
    }

    private String readAttr(final String locator, final String attr) {

        if (!UiHelper.isPresentFast(locator)) {
            return "";
        }
        final String v = UiHelper.findRaw(this, locator).getAttribute(attr);
        return null == v ? "" : v.trim();
    }

    private boolean isCardCollapsedState(final String msgId, final String expected) {

        if (null == msgId || msgId.isBlank()) {
            return false;
        }
        for (final WebElement card : findAll(MEETING_MESSAGE_CARD, Duration.ZERO)) {
            if (msgId.equals(card.getAttribute("data-message-id"))) {
                return expected.equals(card.getAttribute("data-collapsed"));
            }
        }
        return false;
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
