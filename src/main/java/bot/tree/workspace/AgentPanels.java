package bot.tree.workspace;

import bot.shared.util.TeamApiClient;
import bot.shared.util.TeamDataValidator;
import bot.shared.util.UiHelper;
import bot.shared.util.ViewportHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static bot.shared.Locators.AGENT_AUDIT_DIRTY_BUTTON;
import static bot.shared.Locators.AGENT_AUTOSLEEP_CONTINUE_BADGE;
import static bot.shared.Locators.AGENT_AUTOSLEEP_COUNTDOWN;
import static bot.shared.Locators.AGENT_AUTOSLEEP_FIRST_TURN_BADGE;
import static bot.shared.Locators.AGENT_CHIP;
import static bot.shared.Locators.AGENT_COMPOSER_INPUT;
import static bot.shared.Locators.AGENT_GIT_DRIFT_PILL;
import static bot.shared.Locators.AGENT_GIT_STATUS;
import static bot.shared.Locators.AGENT_HEADER_AVATAR;
import static bot.shared.Locators.AGENT_PANEL;
import static bot.shared.Locators.AGENT_REPO_LABEL;
import static bot.shared.Locators.AGENT_SEND_BUTTON;
import static bot.shared.Locators.AGENT_SLEEPINESS_BADGE;
import static bot.shared.Locators.AGENT_SLEEP_BUTTON;
import static bot.shared.Locators.AGENT_STATUS_PILL;
import static bot.shared.Locators.AGENT_SYSTEM_NOTICE;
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
    private static final Set<String> VALID_SLEEPINESS_LEVELS = Set.of("FRESH", "WARM", "DROWSY", "CRITICAL");

    private int panelCount = 0;
    private int minPanelWidthPx = 0;
    private boolean controlsPresent = false;
    private boolean sleepinessBadgesVerified = false;
    private String sleepinessDiagnostic = "";
    private boolean gitStatusBarsVerified = true;
    private String gitStatusDiagnostic = "";
    private boolean headerAvatarsVerified = true;
    private String headerAvatarDiagnostic = "";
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
        sleepinessBadgesVerified = false;
        sleepinessDiagnostic = "";
        gitStatusBarsVerified = true;
        gitStatusDiagnostic = "";
        headerAvatarsVerified = true;
        headerAvatarDiagnostic = "";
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
                && UiHelper.isPresentFast(AGENT_SLEEPINESS_BADGE)
                && UiHelper.isPresentFast(AGENT_REPO_LABEL)
                && UiHelper.isPresentFast(AGENT_SLEEP_BUTTON)
                && UiHelper.isPresentFast(AGENT_WAKE_FRESH_BUTTON)
                && UiHelper.isPresentFast(AGENT_SEND_BUTTON)
                && UiHelper.isPresentFast(AGENT_COMPOSER_INPUT);

        verifySleepinessBadges();
        verifyGitStatusBars();
        verifyHeaderAvatars();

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
        assertTrue(controlsPresent, "AgentPanel missing expected status/sleepiness/git/Sleep/Wake Fresh/composer controls");
        assertTrue(sleepinessBadgesVerified,
                "BT-37 AgentPanel sleepiness badge check failed: " + sleepinessDiagnostic);
        assertTrue(gitStatusBarsVerified,
                "BT-70 AgentPanel git status / drift guardrail check failed: " + gitStatusDiagnostic);
        assertTrue(headerAvatarsVerified,
                "BT-75 AgentPanel header avatar check failed: " + headerAvatarDiagnostic);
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

    private void verifySleepinessBadges() {

        final List<WebElement> badges = findAll(AGENT_SLEEPINESS_BADGE, Duration.ZERO);
        if (badges.size() != panelCount) {
            sleepinessDiagnostic = "badgeCount=" + badges.size() + " != panelCount=" + panelCount;
            sleepinessBadgesVerified = false;
            return;
        }
        final String currentWsId = TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
        final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
        final TeamApiClient.SleepinessOverview overview = TeamApiClient.fetchSleepinessOverview();
        List<TeamApiClient.AgentSummary> wsAgents = List.of();
        for (final TeamApiClient.WorkspaceSummary ws : workspaces) {
            if (ws.id().equalsIgnoreCase(currentWsId)) {
                wsAgents = ws.agents();
                break;
            }
        }
        final int vw = ViewportHelper.currentInnerWidth();
        final List<String> problems = new ArrayList<>();
        for (int i = 0; i < badges.size(); i++) {
            final WebElement badge = badges.get(i);
            UiHelper.scrollIntoView(badge);
            final String text = null == badge.getText() ? "" : badge.getText().trim();
            final String scoreAttr = null == badge.getAttribute("data-sleepiness-score")
                    ? "" : badge.getAttribute("data-sleepiness-score").trim();
            final String levelAttr = null == badge.getAttribute("data-sleepiness-level")
                    ? "" : badge.getAttribute("data-sleepiness-level").trim();
            final String tooltip = null == badge.getAttribute("title")
                    ? "" : badge.getAttribute("title").trim();

            if (!badge.isDisplayed()) {
                problems.add("badge[" + i + "] not displayed");
            }
            int parsedScore = -1;
            try {
                parsedScore = Integer.parseInt(scoreAttr);
            } catch (final NumberFormatException ignored) {
                // handled below
            }
            if (parsedScore < 0 || parsedScore > 100) {
                problems.add("badge[" + i + "] invalid data-sleepiness-score='" + scoreAttr + "'");
            }
            if (!VALID_SLEEPINESS_LEVELS.contains(levelAttr)) {
                problems.add("badge[" + i + "] invalid data-sleepiness-level='" + levelAttr + "'");
            }
            if (!text.contains(scoreAttr + "%")) {
                problems.add("badge[" + i + "] label '" + text + "' missing '" + scoreAttr + "%'");
            }
            if (!tooltip.contains("Session Sleepiness:")
                    || !tooltip.contains("Context:")
                    || !tooltip.contains("Compactions:")
                    || !tooltip.contains("Load:")
                    || !tooltip.contains("Unconsolidated:")
                    || !tooltip.contains("Recent errors:")
                    || !tooltip.contains("Auto-sleep:")) {
                problems.add("badge[" + i + "] tooltip missing breakdown fields: " + tooltip);
            }
            if (vw > 0) {
                final double rightEdge = readRightEdgePx(badge);
                if (rightEdge > vw + 1.5) {
                    problems.add("badge[" + i + "] overflows viewport right edge (" + rightEdge + " > " + vw + ")");
                }
            }
            if (i < wsAgents.size()) {
                final TeamApiClient.AgentSummary ag = wsAgents.get(i);
                if (ag.sleepinessScore() != parsedScore || !ag.sleepinessLevel().equals(levelAttr)) {
                    problems.add("badge[" + i + "] (" + parsedScore + "/" + levelAttr
                            + ") disagrees with /api/v1/workspaces (" + ag.sleepinessScore() + "/" + ag.sleepinessLevel() + ")");
                }
                final TeamApiClient.AgentSleepinessSnapshot apiSnap = overview.findAgent(ag.id());
                if (null == apiSnap || apiSnap.score() != parsedScore || !apiSnap.level().equals(levelAttr)) {
                    problems.add("badge[" + i + "] disagrees with /api/v1/sleepiness for " + ag.id());
                } else if (overview.supportsGraceSeconds()
                        && apiSnap.autoSleepGraceSeconds() != overview.graceSeconds()) {
                    problems.add("badge[" + i + "] graceSeconds (" + apiSnap.autoSleepGraceSeconds()
                            + ") disagrees with overview (" + overview.graceSeconds() + ") for " + ag.id());
                }
            }
        }
        if (overview.supportsGraceSeconds()
                && overview.pendingAutoSleepCount() == 0
                && UiHelper.isDisplayedFast(AGENT_AUTOSLEEP_COUNTDOWN)) {
            problems.add("idle AgentPanel unexpectedly displayed agent-autosleep-countdown");
        }
        if (overview.supportsMaxAutoContinuations() && overview.pendingAutoSleepCount() == 0) {
            if (UiHelper.isDisplayedFast(AGENT_AUTOSLEEP_FIRST_TURN_BADGE)) {
                problems.add("idle AgentPanel unexpectedly displayed agent-autosleep-first-turn-badge");
            }
            if (UiHelper.isDisplayedFast(AGENT_AUTOSLEEP_CONTINUE_BADGE)) {
                problems.add("idle AgentPanel unexpectedly displayed agent-autosleep-continue-badge");
            }
            final String bt81DomCheck = inspectBt81PanelDomInvariants();
            if (!bt81DomCheck.startsWith("OK:")) {
                problems.add("BT-81 AgentPanel DOM invariant failed: " + bt81DomCheck);
            }
        } else if (UiHelper.isPresentFast(AGENT_SYSTEM_NOTICE)) {
            final String sysNoticeCheck = inspectBt81PanelDomInvariants();
            if (!sysNoticeCheck.startsWith("OK:")) {
                problems.add("BT-81 AgentPanel system notice invariant failed: " + sysNoticeCheck);
            }
        }
        sleepinessDiagnostic = String.join("; ", problems);
        sleepinessBadgesVerified = problems.isEmpty();
    }

    private void verifyGitStatusBars() {

        final List<WebElement> gitLabels = findAll(AGENT_GIT_STATUS, Duration.ZERO);
        if (gitLabels.isEmpty()) {
            // Backward compatibility with pre-BT-70 instances
            gitStatusBarsVerified = true;
            gitStatusDiagnostic = "";
            return;
        }
        final List<String> problems = new ArrayList<>();
        if (gitLabels.size() != panelCount) {
            problems.add("gitStatusCount=" + gitLabels.size() + " != panelCount=" + panelCount);
        }
        final String currentWsId = TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
        final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
        List<TeamApiClient.AgentSummary> wsAgents = List.of();
        for (final TeamApiClient.WorkspaceSummary ws : workspaces) {
            if (ws.id().equalsIgnoreCase(currentWsId)) {
                wsAgents = ws.agents();
                break;
            }
        }
        final int vw = ViewportHelper.currentInnerWidth();
        for (int i = 0; i < gitLabels.size(); i++) {
            final WebElement label = gitLabels.get(i);
            UiHelper.scrollIntoView(label);
            final String gitRepoAttr = label.getAttribute("data-git-repo");
            final String changedAttr = label.getAttribute("data-changed-files");
            final String driftAttr = label.getAttribute("data-drift-warning");
            final String threshAttr = label.getAttribute("data-drift-threshold");
            if (null == gitRepoAttr || null == changedAttr || null == driftAttr || null == threshAttr) {
                problems.add("gitStatus[" + i + "] missing BT-70 data attributes");
                continue;
            }
            if (i < wsAgents.size()) {
                final String aid = wsAgents.get(i).id();
                final int slash = aid.indexOf('/');
                if (slash > 0) {
                    final TeamApiClient.ApiResult res = TeamApiClient.fetchAgentRepoRaw(
                            aid.substring(0, slash), aid.substring(slash + 1));
                    if (res.statusCode() == 200) {
                        final TeamApiClient.AgentRepoSnapshot snap = TeamApiClient.parseAgentRepo(res.json());
                        if (!String.valueOf(snap.gitRepo()).equals(gitRepoAttr)
                                || !String.valueOf(snap.changedFiles()).equals(changedAttr)
                                || !String.valueOf(snap.driftWarning()).equals(driftAttr)
                                || !String.valueOf(snap.driftWarningThreshold()).equals(threshAttr)) {
                            problems.add("gitStatus[" + i + "] DOM(" + gitRepoAttr + "," + changedAttr + ","
                                    + driftAttr + "," + threshAttr + ") disagrees with REST(" + snap + ")");
                        }
                    }
                }
            }
            if (vw > 0 && label.isDisplayed()) {
                final double rightEdge = readRightEdgePx(label);
                if (rightEdge > vw + 1.5) {
                    problems.add("gitStatus[" + i + "] overflows viewport (" + rightEdge + " > " + vw + ")");
                }
            }
        }
        for (final WebElement pill : findAll(AGENT_GIT_DRIFT_PILL, Duration.ZERO)) {
            if (pill.isDisplayed() && vw > 0) {
                UiHelper.scrollIntoView(pill);
                final double rightEdge = readRightEdgePx(pill);
                if (rightEdge > vw + 1.5) {
                    problems.add("driftPill overflows viewport (" + rightEdge + " > " + vw + ")");
                }
            }
        }
        for (final WebElement btn : findAll(AGENT_AUDIT_DIRTY_BUTTON, Duration.ZERO)) {
            if (btn.isDisplayed() && vw > 0) {
                UiHelper.scrollIntoView(btn);
                final double rightEdge = readRightEdgePx(btn);
                if (rightEdge > vw + 1.5) {
                    problems.add("auditDirtyBtn overflows viewport (" + rightEdge + " > " + vw + ")");
                }
            }
        }
        gitStatusDiagnostic = String.join("; ", problems);
        gitStatusBarsVerified = problems.isEmpty();
    }

    private void verifyHeaderAvatars() {

        final List<WebElement> avatars = findAll(AGENT_HEADER_AVATAR, Duration.ZERO);
        if (avatars.isEmpty()) {
            // Backward compatibility with pre-BT-75 instances
            headerAvatarsVerified = true;
            headerAvatarDiagnostic = "";
            return;
        }
        final List<String> problems = new ArrayList<>();
        if (avatars.size() != panelCount) {
            problems.add("headerAvatarCount=" + avatars.size() + " != panelCount=" + panelCount);
        }
        for (int i = 0; i < avatars.size(); i++) {
            final WebElement av = avatars.get(i);
            UiHelper.scrollIntoView(av);
            final String sz = av.getAttribute("data-avatar-size");
            final String target = av.getAttribute("data-avatar-target");
            if (!"lg".equals(sz)) {
                problems.add("avatar[" + i + "] expected size=lg, got '" + sz + "'");
            }
            if (null == target || !target.startsWith("persona/")) {
                problems.add("avatar[" + i + "] missing persona/* target, got '" + target + "'");
            }
        }
        headerAvatarDiagnostic = String.join("; ", problems);
        headerAvatarsVerified = problems.isEmpty();
    }

    private static String inspectBt81PanelDomInvariants() {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object raw = js.executeScript("""
                    const banners = Array.from(document.querySelectorAll('[data-testid="agent-autosleep-countdown"]'));
                    for (const b of banners) {
                      if (b.getAttribute('data-autosleep-state') === 'idle') {
                        if (b.hasAttribute('data-autosleep-first-turn') || b.hasAttribute('data-autosleep-will-continue')) {
                          return 'FAIL:stale-idle-attrs';
                        }
                      }
                    }
                    const notices = Array.from(document.querySelectorAll('[data-testid="agent-system-notice"]'));
                    for (const n of notices) {
                      const kind = n.getAttribute('data-notice-kind') || '';
                      if (!kind || !n.classList.contains('bt-msg') || !n.classList.contains('system')) {
                        return 'FAIL:bad-notice-classes:' + kind;
                      }
                      if (n.querySelector('[data-testid="msg-avatar"]')) {
                        return 'FAIL:notice-has-avatar';
                      }
                      if (n.querySelector('vaadin-button')) {
                        return 'FAIL:notice-has-button';
                      }
                    }
                    return 'OK:banners=' + banners.length + ',notices=' + notices.length;
                    """);
            return raw == null ? "FAIL:null" : String.valueOf(raw);
        }
        return "OK:no-js";
    }

    private static double readRightEdgePx(final WebElement el) {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object val = js.executeScript("return arguments[0] ? arguments[0].getBoundingClientRect().right : 0;", el);
            return val instanceof final Number n ? n.doubleValue() : 0.0;
        }
        return 0.0;
    }

    private static double readComputedFontSizePx(final WebElement el) {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object val = js.executeScript("return parseFloat(getComputedStyle(arguments[0]).fontSize) || 0;", el);
            return val instanceof final Number n ? n.doubleValue() : 0.0;
        }
        return 0.0;
    }
}
