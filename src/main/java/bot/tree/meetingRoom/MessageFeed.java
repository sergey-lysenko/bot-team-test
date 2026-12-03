package bot.tree.meetingRoom;

import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.TeamDataValidator;
import bot.shared.util.UiHelper;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static bot.shared.Locators.MEETING_CHAT_LOG;
import static bot.shared.Locators.MEETING_CLEAR_BUTTON;
import static bot.shared.Locators.MEETING_MESSAGE_CARD;
import static bot.shared.Locators.MEETING_MESSAGE_HEADER;
import static bot.shared.Locators.MEETING_MSG_COUNT_PILL;
import static bot.shared.Locators.MEETING_PUSH_PILL;
import static bot.shared.Locators.MEETING_SEND_BUTTON;
import static bot.shared.Locators.MEETING_WAKE_TOOLTIP;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies Meeting Room {@code @Push} badge, message count pill, rendered cards against
 * {@code /api/v1/room/messages}, and human-readable comma-space formatting across recipient
 * headers ({@code · → ...}) and {@code ⚡ Wake} tooltips.
 */
@SuppressWarnings("unused")
public class MessageFeed extends Leaf {

    private int apiMessageCount = 0;
    private int pillMessageCount = -1;
    private int renderedCardCount = 0;
    private boolean chromePresent = false;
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
        return true;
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
