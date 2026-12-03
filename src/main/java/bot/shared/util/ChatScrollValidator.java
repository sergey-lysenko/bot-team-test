package bot.shared.util;

import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.Core;

import java.time.Duration;
import java.util.List;

/**
 * Read-only verification helpers for {@code ChatScrollHelper}-managed chat logs
 * ({@code data-testid="agent-chat-log"} and {@code data-testid="meeting-chat-log"}).
 * <p>
 * Verifies post-Markdown auto-scroll pinning ({@code data-stick-to-bottom="true"} and
 * {@code scrollHeight - scrollTop - clientHeight <= 2.5}), user scroll-up disengagement
 * ({@code data-stick-to-bottom="false"} when scrolled up more than {@code 60px}),
 * re-engagement on return to bottom, and clean bottom restoration in {@code finals()}.
 * Strictly deterministic ({@code WebDriverWait}) — zero {@code sleep()}.
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record ChatScrollValidator() {

    /** Matches {@code ChatScrollHelper}'s 60px stickiness band plus a small buffer so scrollTop=0 disengages cleanly. */
    public static final double MIN_SCROLLABLE_DELTA_PX = 65.0;

    /** Allowed bottom tolerance in CSS pixels (2px spec + 0.5px HiDPI subpixel rounding). */
    public static final double BOTTOM_TOLERANCE_PX = 2.5;

    private static final Duration SCROLL_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration RESTORE_TIMEOUT = Duration.ofSeconds(5);

    public record ScrollMetrics(
            double scrollTop,
            double scrollHeight,
            double clientHeight,
            String stickToBottom,
            boolean programmatic) {

        public double maxScroll() {

            return Math.max(0.0, scrollHeight - clientHeight);
        }

        public double distanceFromBottom() {

            return Math.max(0.0, scrollHeight - scrollTop - clientHeight);
        }

        public boolean isScrollablePastThreshold() {

            return ChatScrollValidator.isScrollablePastThreshold(scrollHeight, clientHeight);
        }

        public boolean isAtBottom() {

            return ChatScrollValidator.isAtBottom(scrollTop, scrollHeight, clientHeight);
        }

        public boolean isStickTrue() {

            return "true".equalsIgnoreCase(stickToBottom);
        }

        public boolean isStickFalse() {

            return "false".equalsIgnoreCase(stickToBottom);
        }
    }

    public static boolean isAtBottom(final double scrollTop, final double scrollHeight, final double clientHeight) {

        final double dist = Math.max(0.0, scrollHeight - scrollTop - clientHeight);
        return dist <= BOTTOM_TOLERANCE_PX;
    }

    public static boolean isScrollablePastThreshold(final double scrollHeight, final double clientHeight) {

        return (scrollHeight - clientHeight) > MIN_SCROLLABLE_DELTA_PX;
    }

    public static ScrollMetrics readMetrics(final WebElement chatLog) {

        if (null == chatLog || null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return new ScrollMetrics(0.0, 0.0, 0.0, "", false);
        }
        final Object raw = js.executeScript(
                "const el = arguments[0];"
                        + "const ctrl = el._botUiScrollCtrl || el._btScrollCtrl;"
                        + "return [el.scrollTop || 0, el.scrollHeight || 0, el.clientHeight || 0,"
                        + " el.getAttribute('data-stick-to-bottom') || '',"
                        + " !!(ctrl && ctrl.programmatic)];",
                chatLog);
        if (raw instanceof final List<?> list && list.size() >= 5) {
            final double top = list.get(0) instanceof final Number n ? n.doubleValue() : 0.0;
            final double height = list.get(1) instanceof final Number n ? n.doubleValue() : 0.0;
            final double client = list.get(2) instanceof final Number n ? n.doubleValue() : 0.0;
            final String stick = null == list.get(3) ? "" : list.get(3).toString().trim();
            final boolean prog = Boolean.TRUE.equals(list.get(4));
            return new ScrollMetrics(top, height, client, stick, prog);
        }
        return new ScrollMetrics(0.0, 0.0, 0.0, "", false);
    }

    public static String readAncestorAgentId(final WebElement chatLog) {

        if (null == chatLog || null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return "";
        }
        final Object val = js.executeScript(
                "const host = arguments[0] && arguments[0].closest ? arguments[0].closest('[data-agent-id]') : null;"
                        + "return host ? (host.getAttribute('data-agent-id') || '') : '';",
                chatLog);
        return null == val ? "" : val.toString().trim();
    }

    public static ScrollMetrics waitForPinnedAtBottom(final Core scenario, final WebElement chatLog) {

        UiHelper.waitUntil(scenario, SCROLL_TIMEOUT,
                "Chat log to settle pinned at bottom with data-stick-to-bottom='true'",
                () -> {
                    final ScrollMetrics m = readMetrics(chatLog);
                    return m.isStickTrue() && m.isAtBottom() && !m.programmatic();
                });
        return readMetrics(chatLog);
    }

    public static ScrollMetrics scrollUpToTopAndWaitDisengage(final Core scenario, final WebElement chatLog) {

        setScrollTopAndDispatch(chatLog, 0.0);
        UiHelper.waitUntil(scenario, SCROLL_TIMEOUT,
                "Chat log to disengage stick-to-bottom after user scroll-up",
                () -> {
                    final ScrollMetrics m = readMetrics(chatLog);
                    return m.isStickFalse() && m.scrollTop() <= BOTTOM_TOLERANCE_PX;
                });
        return readMetrics(chatLog);
    }

    public static ScrollMetrics scrollBackToBottomAndWaitReengage(final Core scenario, final WebElement chatLog) {

        scrollToMaxAndDispatch(chatLog);
        UiHelper.waitUntil(scenario, SCROLL_TIMEOUT,
                "Chat log to re-engage stick-to-bottom after scrolling back to bottom",
                () -> {
                    final ScrollMetrics m = readMetrics(chatLog);
                    return m.isStickTrue() && m.isAtBottom();
                });
        return readMetrics(chatLog);
    }

    public static void restoreBottomScroll(final Core scenario, final WebElement chatLog) {

        if (null == chatLog) {
            return;
        }
        scrollToMaxAndDispatch(chatLog);
        UiHelper.waitUntil(scenario, RESTORE_TIMEOUT,
                "Chat log to restore bottom scroll in finals",
                () -> {
                    final ScrollMetrics m = readMetrics(chatLog);
                    final boolean stickOk = m.stickToBottom().isEmpty() || m.isStickTrue();
                    return stickOk && m.isAtBottom();
                });
    }

    private static void setScrollTopAndDispatch(final WebElement chatLog, final double targetTop) {

        if (null != chatLog && null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            js.executeScript(
                    "const el = arguments[0];"
                            + "const ctrl = el._botUiScrollCtrl || el._btScrollCtrl;"
                            + "if (ctrl) ctrl.programmatic = false;"
                            + "el.scrollTop = arguments[1];"
                            + "el.dispatchEvent(new Event('scroll'));",
                    chatLog, targetTop);
        }
    }

    private static void scrollToMaxAndDispatch(final WebElement chatLog) {

        if (null != chatLog && null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            js.executeScript(
                    "const el = arguments[0];"
                            + "const ctrl = el._botUiScrollCtrl || el._btScrollCtrl;"
                            + "if (ctrl) ctrl.programmatic = false;"
                            + "el.scrollTop = el.scrollHeight;"
                            + "el.dispatchEvent(new Event('scroll'));",
                    chatLog);
        }
    }
}
