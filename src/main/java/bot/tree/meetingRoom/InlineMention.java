package bot.tree.meetingRoom;

import bot.shared.util.UiHelper;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;

import static bot.shared.Locators.MEETING_COMPOSER_INPUT;
import static bot.shared.Locators.MEETING_NOTIFY_BAR;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies live {@code @mention} parsing in the Meeting Room composer without sending a message.
 */
@SuppressWarnings("unused")
public class InlineMention extends Leaf {

    private String notifyAfterMention = "";
    private String notifyAfterClear = "";

    @Override
    public final void action() throws SafeguardException {

        notifyAfterMention = "";
        notifyAfterClear = "";

        final WebElement input = find(MEETING_COMPOSER_INPUT);
        UiHelper.clickElement(this, input);
        UiHelper.clearInput(this, input);
        input.sendKeys("@pm standup check", Keys.TAB);

        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Notify bar to parse inline @pm mention",
                () -> find(MEETING_NOTIFY_BAR).getText().trim().startsWith("Will wake in #"));
        UiHelper.waitForIdle(this);
        notifyAfterMention = find(MEETING_NOTIFY_BAR).getText().trim();

        final WebElement clearTarget = find(MEETING_COMPOSER_INPUT);
        UiHelper.clickElement(this, clearTarget);
        UiHelper.clearInput(this, clearTarget);
        clearTarget.sendKeys(Keys.TAB);
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Notify bar to reset after clearing mention",
                () -> find(MEETING_NOTIFY_BAR).getText().trim().startsWith("Will post to #general only"));
        UiHelper.waitForIdle(this);
        notifyAfterClear = find(MEETING_NOTIFY_BAR).getText().trim();
    }

    @Override
    public final void finals() {

        if (UiHelper.isPresentFast(MEETING_COMPOSER_INPUT)) {
            final WebElement input = find(MEETING_COMPOSER_INPUT);
            final String cur = readInput(input);
            if (null != cur && !cur.isEmpty()) {
                UiHelper.clickElement(this, input);
                UiHelper.clearInput(this, input);
                input.sendKeys(Keys.TAB);
                UiHelper.waitForIdle(this);
            }
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(MEETING_COMPOSER_INPUT) && UiHelper.isPresentFast(MEETING_NOTIFY_BAR);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(notifyAfterMention.startsWith("Will wake in #"),
                "Inline @pm mention was not parsed into notify bar: " + notifyAfterMention);
        assertTrue(notifyAfterClear.startsWith("Will post to #general only"),
                "Notify bar did not reset after clearing composer: " + notifyAfterClear);
        return true;
    }
}
