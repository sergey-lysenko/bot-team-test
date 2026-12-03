package bot.tree.workspace;

import bot.shared.util.ChatScrollValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.TeamDataValidator;
import bot.shared.util.UiHelper;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static bot.shared.Locators.AGENT_CHAT_LOG;
import static bot.shared.Locators.AGENT_PANEL;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of {@code ChatScrollHelper} auto-scroll-to-bottom across workspace
 * {@code AgentPanel} chat logs ({@code data-testid="agent-chat-log"}, ancestor {@code data-agent-id}):
 * verifies bottom pinning on load and after workspace switching, user scroll-up disengagement
 * ({@code data-stick-to-bottom="false"}), re-engagement on return to bottom, and clean bottom restoration.
 */
@SuppressWarnings("unused")
public class ChatAutoScroll extends Leaf {

    private static final List<String> PREFERRED_HISTORY_WORKSPACES = List.of(
            "alpha-lab", "bot-team", "bot-analytics", "rozkladach", "bot-projects");

    private String originalWorkspaceId = "";
    private boolean switchedWorkspace = false;
    private int verifiedLogCount = 0;
    private boolean allAgentIdsPresent = false;
    private boolean allInitialPinned = false;
    private boolean exercisedScrollUp = false;
    private ChatScrollValidator.ScrollMetrics afterScrollUp;
    private ChatScrollValidator.ScrollMetrics afterReengage;
    private boolean exercisedWorkspaceSwitch = false;
    private ChatScrollValidator.ScrollMetrics afterSwitchReturn;

    @Override
    public final void action() throws SafeguardException {

        originalWorkspaceId = TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
        switchedWorkspace = false;
        verifiedLogCount = 0;
        allAgentIdsPresent = true;
        allInitialPinned = true;
        exercisedScrollUp = false;
        afterScrollUp = null;
        afterReengage = null;
        exercisedWorkspaceSwitch = false;
        afterSwitchReturn = null;

        final List<TeamApiClient.WorkspaceSummary> allWorkspaces = TeamApiClient.fetchWorkspaces();
        final String targetWorkspaceId = findWorkspaceWithScrollableHistory(originalWorkspaceId, allWorkspaces);

        final List<WebElement> chatLogs = findAll(AGENT_CHAT_LOG, Duration.ZERO);
        assertTrue(!chatLogs.isEmpty(),
                "No data-testid='agent-chat-log' containers found in workspace '" + targetWorkspaceId + "'");

        WebElement scrollableLog = null;
        String scrollableAgentId = "";
        for (final WebElement logEl : chatLogs) {
            final String agentId = ChatScrollValidator.readAncestorAgentId(logEl);
            if (agentId.isBlank()) {
                allAgentIdsPresent = false;
            }
            final ChatScrollValidator.ScrollMetrics initial = ChatScrollValidator.waitForPinnedAtBottom(this, logEl);
            if (!initial.isStickTrue() || !initial.isAtBottom()) {
                allInitialPinned = false;
            }
            if (null == scrollableLog && initial.isScrollablePastThreshold()) {
                scrollableLog = logEl;
                scrollableAgentId = agentId;
            }
            verifiedLogCount++;
        }

        if (null != scrollableLog) {
            exercisedScrollUp = true;
            afterScrollUp = ChatScrollValidator.scrollUpToTopAndWaitDisengage(this, scrollableLog);
            afterReengage = ChatScrollValidator.scrollBackToBottomAndWaitReengage(this, scrollableLog);

            final String detourWorkspace = allWorkspaces.stream()
                    .map(TeamApiClient.WorkspaceSummary::id)
                    .filter(id -> !id.equals(targetWorkspaceId))
                    .findFirst()
                    .orElse("");
            if (!detourWorkspace.isBlank() && !scrollableAgentId.isBlank()) {
                exercisedWorkspaceSwitch = true;
                switchedWorkspace = true;
                UiHelper.navigateToWorkspace(this, detourWorkspace);
                UiHelper.navigateToWorkspace(this, targetWorkspaceId);
                final WebElement reloadedLog = findAgentChatLogById(scrollableAgentId);
                assertTrue(null != reloadedLog,
                        "Could not re-locate agent-chat-log for '" + scrollableAgentId + "' after workspace switch");
                afterSwitchReturn = ChatScrollValidator.waitForPinnedAtBottom(this, reloadedLog);
            }
        }
    }

    @Override
    public final void finals() {

        for (final WebElement logEl : findAll(AGENT_CHAT_LOG, Duration.ZERO)) {
            ChatScrollValidator.restoreBottomScroll(this, logEl);
        }
        if (switchedWorkspace && !originalWorkspaceId.isBlank()) {
            UiHelper.navigateToWorkspace(this, originalWorkspaceId);
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(AGENT_PANEL);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(verifiedLogCount > 0, "Expected at least one data-testid='agent-chat-log' to verify");
        assertTrue(allAgentIdsPresent, "One or more agent-chat-log containers lacked ancestor data-agent-id attribute");
        assertTrue(allInitialPinned, "One or more agent-chat-log containers failed to land pinned at bottom");
        if (exercisedScrollUp) {
            assertTrue(null != afterScrollUp && afterScrollUp.isStickFalse(),
                    "Expected agent-chat-log data-stick-to-bottom='false' after user scroll-up, got: " + afterScrollUp);
            assertTrue(null != afterReengage && afterReengage.isStickTrue() && afterReengage.isAtBottom(),
                    "Expected agent-chat-log to re-engage stick-to-bottom on return to bottom, got: " + afterReengage);
        }
        if (exercisedWorkspaceSwitch) {
            assertTrue(null != afterSwitchReturn && afterSwitchReturn.isStickTrue() && afterSwitchReturn.isAtBottom(),
                    "Expected agent-chat-log to auto-scroll to bottom after workspace switch roundtrip, got: " + afterSwitchReturn);
        }
        return true;
    }

    private String findWorkspaceWithScrollableHistory(
            final String currentId, final List<TeamApiClient.WorkspaceSummary> all) {

        if (hasScrollableAgentLog()) {
            return currentId;
        }
        final List<String> candidates = new ArrayList<>();
        for (final String preferred : PREFERRED_HISTORY_WORKSPACES) {
            if (!preferred.equals(currentId) && all.stream().anyMatch(w -> preferred.equals(w.id()) && !w.agents().isEmpty())) {
                candidates.add(preferred);
            }
        }
        for (final TeamApiClient.WorkspaceSummary ws : all) {
            if (!ws.id().equals(currentId) && !ws.agents().isEmpty() && !candidates.contains(ws.id())) {
                candidates.add(ws.id());
            }
        }
        for (final String candidate : candidates) {
            UiHelper.navigateToWorkspace(this, candidate);
            switchedWorkspace = true;
            if (hasScrollableAgentLog()) {
                return candidate;
            }
        }
        return TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
    }

    private boolean hasScrollableAgentLog() {

        for (final WebElement logEl : findAll(AGENT_CHAT_LOG, Duration.ZERO)) {
            final ChatScrollValidator.ScrollMetrics m = ChatScrollValidator.waitForPinnedAtBottom(this, logEl);
            if (m.isScrollablePastThreshold()) {
                return true;
            }
        }
        return false;
    }

    private WebElement findAgentChatLogById(final String agentId) {

        for (final WebElement logEl : findAll(AGENT_CHAT_LOG, Duration.ZERO)) {
            if (agentId.equals(ChatScrollValidator.readAncestorAgentId(logEl))) {
                return logEl;
            }
        }
        return null;
    }
}
