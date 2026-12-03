package bot.tree.workspace;

import bot.shared.util.UiHelper;
import bot.shared.util.ViewportHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;

import static bot.shared.Locators.AGENT_CHIP;
import static bot.shared.Locators.AGENT_COMPOSER_INPUT;
import static bot.shared.Locators.AGENT_PANEL;
import static bot.shared.Locators.AGENT_REPO_LABEL;
import static bot.shared.Locators.AGENT_SEND_BUTTON;
import static bot.shared.Locators.AGENT_SLEEP_BUTTON;
import static bot.shared.Locators.AGENT_STATUS_PILL;
import static bot.shared.Locators.AGENT_WAKE_FRESH_BUTTON;
import static bot.shared.Locators.JIRA_COLUMN;
import static bot.shared.Locators.WORKSPACE_PANE_AGENT;
import static bot.shared.Locators.WORKSPACE_PANE_ALL;
import static bot.shared.Locators.WORKSPACE_PANE_BAR;
import static bot.shared.Locators.WORKSPACE_PANE_JIRA;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies AgentPanel structure, non-crushed responsive geometry ({@code BT-12}),
 * iOS 16px anti-zoom input font sizing on mobile ({@code <=768px}), mobile pane focus bar
 * switching ({@code workspace-pane-bar}), and read-only quick-prompt chip prefill (without sending).
 */
@SuppressWarnings("unused")
public class AgentPanels extends Leaf {

    private static final int MIN_PANEL_WIDTH_PX = 240;
    private static final int MAX_COMPOSER_HEIGHT_PX = 240;

    private int panelCount = 0;
    private int minPanelWidthPx = 0;
    private boolean controlsPresent = false;
    private boolean chipPrefilled = true;
    private int composerHeightAfterChipPx = 0;
    private double composerFontSizePx = 0.0;
    private boolean mobileFontCheckApplies = false;
    private boolean paneBarExercised = false;
    private boolean paneFocusAgentVerified = false;
    private boolean paneFocusJiraVerified = false;
    private boolean paneRestoreAllVerified = false;

    @Override
    public final void action() throws SafeguardException {

        panelCount = 0;
        minPanelWidthPx = 0;
        controlsPresent = false;
        chipPrefilled = true;
        composerHeightAfterChipPx = 0;
        composerFontSizePx = 0.0;
        mobileFontCheckApplies = false;
        paneBarExercised = false;
        paneFocusAgentVerified = false;
        paneFocusJiraVerified = false;
        paneRestoreAllVerified = false;

        final List<WebElement> panels = findAll(AGENT_PANEL, Duration.ZERO);
        panelCount = panels.size();
        minPanelWidthPx = panels.stream()
                .mapToInt(p -> p.getRect().getWidth())
                .min()
                .orElse(0);
        controlsPresent = UiHelper.isPresentFast(AGENT_STATUS_PILL)
                && UiHelper.isPresentFast(AGENT_REPO_LABEL)
                && UiHelper.isPresentFast(AGENT_SLEEP_BUTTON)
                && UiHelper.isPresentFast(AGENT_WAKE_FRESH_BUTTON)
                && UiHelper.isPresentFast(AGENT_SEND_BUTTON)
                && UiHelper.isPresentFast(AGENT_COMPOSER_INPUT);

        if (UiHelper.isPresentFast(AGENT_CHIP)) {
            UiHelper.clickVisible(this, AGENT_CHIP);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Quick-prompt chip to prefill composer", () -> {
                final String val = readInput(find(AGENT_COMPOSER_INPUT));
                return null != val && !val.isBlank();
            });
            final WebElement textarea = find(AGENT_COMPOSER_INPUT);
            final String filled = readInput(textarea);
            chipPrefilled = null != filled && !filled.isBlank();
            composerHeightAfterChipPx = textarea.getRect().getHeight();
        } else {
            chipPrefilled = true;
            composerHeightAfterChipPx = find(AGENT_COMPOSER_INPUT).getRect().getHeight();
        }

        final int viewportWidth = ViewportHelper.currentInnerWidth();
        if (viewportWidth > 0 && viewportWidth <= 768) {
            mobileFontCheckApplies = true;
            composerFontSizePx = readComputedFontSizePx(find(AGENT_COMPOSER_INPUT));
        }

        if (ViewportHelper.isNarrow() && UiHelper.isDisplayedFast(WORKSPACE_PANE_BAR)) {
            paneBarExercised = true;
            if (UiHelper.isDisplayedFast(WORKSPACE_PANE_AGENT)) {
                UiHelper.clickVisible(this, WORKSPACE_PANE_AGENT);
                UiHelper.waitUntil(this, Duration.ofSeconds(5), "Agent focus pane to hide Jira column",
                        () -> !UiHelper.isDisplayedFast(JIRA_COLUMN) && UiHelper.isDisplayedFast(AGENT_PANEL));
                UiHelper.waitForIdle(this);
                final int focusedHeight = findAll(AGENT_PANEL, Duration.ZERO).stream()
                        .filter(WebElement::isDisplayed)
                        .mapToInt(p -> p.getRect().getHeight())
                        .max()
                        .orElse(0);
                paneFocusAgentVerified = !UiHelper.isDisplayedFast(JIRA_COLUMN) && focusedHeight >= 400;
            } else {
                paneFocusAgentVerified = true;
            }

            if (UiHelper.isDisplayedFast(WORKSPACE_PANE_JIRA)) {
                UiHelper.clickVisible(this, WORKSPACE_PANE_JIRA);
                UiHelper.waitUntil(this, Duration.ofSeconds(5), "Jira focus pane to hide agent panels",
                        () -> UiHelper.isDisplayedFast(JIRA_COLUMN) && !UiHelper.isDisplayedFast(AGENT_PANEL));
                UiHelper.waitForIdle(this);
                paneFocusJiraVerified = UiHelper.isDisplayedFast(JIRA_COLUMN) && !UiHelper.isDisplayedFast(AGENT_PANEL);
            } else {
                paneFocusJiraVerified = true;
            }

            UiHelper.clickVisible(this, WORKSPACE_PANE_ALL);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "All pane pill to restore stacked workspace panes",
                    () -> UiHelper.isDisplayedFast(AGENT_PANEL)
                            && (!UiHelper.isPresentFast(WORKSPACE_PANE_JIRA) || UiHelper.isDisplayedFast(JIRA_COLUMN)));
            UiHelper.waitForIdle(this);
            paneRestoreAllVerified = UiHelper.isDisplayedFast(AGENT_PANEL)
                    && (!UiHelper.isPresentFast(WORKSPACE_PANE_JIRA) || UiHelper.isDisplayedFast(JIRA_COLUMN));
        }
    }

    @Override
    public final void finals() {

        if (UiHelper.isDisplayedFast(WORKSPACE_PANE_ALL)
                && !UiHelper.isDisplayedFast(AGENT_PANEL)) {
            UiHelper.clickVisible(this, WORKSPACE_PANE_ALL);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Workspace All pane to restore in finals",
                    () -> UiHelper.isDisplayedFast(AGENT_PANEL));
            UiHelper.waitForIdle(this);
        }
        if (UiHelper.isPresentFast(AGENT_COMPOSER_INPUT)) {
            final WebElement textarea = find(AGENT_COMPOSER_INPUT);
            final String current = readInput(textarea);
            if (null != current && !current.isEmpty()) {
                UiHelper.clickElement(this, textarea);
                UiHelper.clearInput(this, textarea);
                UiHelper.waitForIdle(this);
            }
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(AGENT_PANEL);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(panelCount > 0, "Expected at least one AgentPanel column in active workspace");
        assertTrue(minPanelWidthPx >= MIN_PANEL_WIDTH_PX,
                "BT-12 regression: AgentPanel width crushed to " + minPanelWidthPx + "px (expected >= " + MIN_PANEL_WIDTH_PX + "px)");
        assertTrue(controlsPresent, "AgentPanel missing expected status/git/Sleep/Wake Fresh/composer controls");
        assertTrue(chipPrefilled, "Clicking quick-prompt chip did not prefill agent composer textarea");
        assertTrue(composerHeightAfterChipPx > 0 && composerHeightAfterChipPx <= MAX_COMPOSER_HEIGHT_PX,
                "BT-12 regression: Agent composer textarea stretched to " + composerHeightAfterChipPx + "px after chip click");
        if (mobileFontCheckApplies) {
            assertTrue(composerFontSizePx >= 15.9,
                    "BT-12 iOS anti-zoom guard: expected >= 16px composer font-size on <=768px viewport, got " + composerFontSizePx + "px");
        }
        if (paneBarExercised) {
            assertTrue(paneFocusAgentVerified, "BT-12 mobile Workspace pane switcher did not focus agent pane full-height");
            assertTrue(paneFocusJiraVerified, "BT-12 mobile Workspace pane switcher did not focus Jira pane cleanly");
            assertTrue(paneRestoreAllVerified, "BT-12 mobile Workspace pane switcher did not restore 'All' stacked mode");
        }
        return true;
    }

    private static double readComputedFontSizePx(final WebElement el) {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object val = js.executeScript("return parseFloat(getComputedStyle(arguments[0]).fontSize) || 0;", el);
            return val instanceof final Number n ? n.doubleValue() : 0.0;
        }
        return 0.0;
    }
}
