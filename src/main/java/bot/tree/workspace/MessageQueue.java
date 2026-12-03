package bot.tree.workspace;

import bot.shared.util.TeamApiClient;
import bot.shared.util.TeamDataValidator;
import bot.shared.util.UiHelper;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;

import static bot.shared.Locators.AGENT_ARCHIVE_BUTTON;
import static bot.shared.Locators.AGENT_COMPOSER_INPUT;
import static bot.shared.Locators.AGENT_PANEL;
import static bot.shared.Locators.AGENT_QUEUE_BUTTON;
import static bot.shared.Locators.AGENT_QUEUE_PANEL;
import static bot.shared.Locators.QUEUE_CLEAR_BUTTON;
import static bot.shared.Locators.QUEUE_ITEM;
import static bot.shared.Locators.QUEUE_ITEM_DOWN_BUTTON;
import static bot.shared.Locators.QUEUE_ITEM_EDIT_BUTTON;
import static bot.shared.Locators.QUEUE_PAUSED_BADGE;
import static bot.shared.Locators.QUEUE_RUN_NEXT_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code Shift+Enter} newline composer behavior, {@code session-archive-btn} and {@code + Queue}
 * button presence, and — on isolated DEV sandboxes ({@code isSandbox()}) — the full zero-LLM
 * persistent per-agent message queue lifecycle: blank-prompt HTTP {@code 400}, UI {@code + Queue}
 * staging, live {@code @Push} REST append, UI move-down reorder, pause/unpause badge, edit-back-to-composer,
 * and UI {@code Clear} with guaranteed cleanup in {@code finals()}.
 */
@SuppressWarnings("unused")
public class MessageQueue extends Leaf {

    private static final String PROMPT_ALPHA = "QA queue item alpha (zero-LLM)";
    private static final String PROMPT_BETA = "QA queue item beta (zero-LLM)";

    private boolean controlsPresent = false;
    private boolean shiftEnterInsertedNewline = false;
    private boolean sandboxExercised = false;
    private boolean blankPromptRejected = false;
    private boolean uiEnqueueVerified = false;
    private boolean pushAppendVerified = false;
    private boolean reorderVerified = false;
    private boolean pauseBadgeVerified = false;
    private boolean editBackVerified = false;
    private boolean clearVerified = false;

    private String targetWs = "";
    private String targetRole = "";

    @Override
    public final void action() throws SafeguardException {

        controlsPresent = false;
        shiftEnterInsertedNewline = false;
        sandboxExercised = false;
        blankPromptRejected = false;
        uiEnqueueVerified = false;
        pushAppendVerified = false;
        reorderVerified = false;
        pauseBadgeVerified = false;
        editBackVerified = false;
        clearVerified = false;
        targetWs = "";
        targetRole = "";

        controlsPresent = UiHelper.isPresentFast(AGENT_ARCHIVE_BUTTON)
                && UiHelper.isPresentFast(AGENT_QUEUE_BUTTON)
                && UiHelper.isPresentFast(AGENT_COMPOSER_INPUT);

        // 1. Verify Shift+Enter inserts a newline without sending or clearing composer
        final WebElement composer = find(AGENT_COMPOSER_INPUT);
        UiHelper.clickElement(this, composer);
        UiHelper.clearInput(this, composer);
        composer.sendKeys("line1", Keys.chord(Keys.SHIFT, Keys.ENTER), "line2");
        final String multiLineVal = readInput(find(AGENT_COMPOSER_INPUT));
        shiftEnterInsertedNewline = null != multiLineVal
                && multiLineVal.contains("line1")
                && multiLineVal.contains("line2")
                && multiLineVal.contains("\n");
        clearComposer();

        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        if (!health.isSandbox()) {
            return;
        }

        // Resolve first idle agent in the currently opened workspace
        final String currentWsId = TeamDataValidator.extractWorkspaceIdFromUrl(UiHelper.currentUrl());
        final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
        TeamApiClient.AgentSummary firstAgent = null;
        for (final TeamApiClient.WorkspaceSummary ws : workspaces) {
            if (ws.id().equalsIgnoreCase(currentWsId) && !ws.agents().isEmpty()) {
                firstAgent = ws.agents().get(0);
                break;
            }
        }
        if (null == firstAgent || firstAgent.running()) {
            return;
        }
        final int slash = firstAgent.id().indexOf('/');
        if (slash <= 0) {
            return;
        }
        targetWs = firstAgent.id().substring(0, slash);
        targetRole = firstAgent.id().substring(slash + 1);
        sandboxExercised = true;

        // Start from a clean empty queue
        TeamApiClient.clearAgentQueue(targetWs, targetRole);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Agent queue panel to start hidden",
                () -> !UiHelper.isDisplayedFast(AGENT_QUEUE_PANEL));

        // 2. Negative contract: blank prompt rejected with HTTP 400
        final TeamApiClient.ApiResult blankRes = TeamApiClient.enqueueAgentMessageRaw(targetWs, targetRole, "   ", "PROMPT");
        blankPromptRejected = blankRes.statusCode() == 400;

        // 3. Stage item #1 via UI (+ Queue button, zero LLM run)
        final WebElement input = find(AGENT_COMPOSER_INPUT);
        UiHelper.clickElement(this, input);
        UiHelper.clearInput(this, input);
        input.sendKeys(PROMPT_ALPHA, Keys.TAB);
        UiHelper.waitForIdle(this);
        UiHelper.clickVisible(this, AGENT_QUEUE_BUTTON);
        UiHelper.waitUntil(this, Duration.ofSeconds(10), "Queue panel to display 1 staged item",
                () -> UiHelper.isDisplayedFast(AGENT_QUEUE_PANEL)
                        && findAll(QUEUE_ITEM, Duration.ZERO).size() == 1
                        && UiHelper.isDisplayedFast(QUEUE_RUN_NEXT_BUTTON));
        final String afterEnqueueText = readInput(find(AGENT_COMPOSER_INPUT));
        uiEnqueueVerified = (null == afterEnqueueText || afterEnqueueText.isBlank())
                && findAll(QUEUE_ITEM, Duration.ZERO).size() == 1;

        // 4. Append item #2 via REST and verify live @Push UI update
        final TeamApiClient.ApiResult betaRes = TeamApiClient.enqueueAgentMessageRaw(targetWs, targetRole, PROMPT_BETA, "PROMPT");
        assertTrue(betaRes.is2xx(), "Failed to enqueue beta queue item: HTTP " + betaRes.statusCode());
        UiHelper.waitUntil(this, Duration.ofSeconds(10), "Queue panel to update to 2 items via @Push",
                () -> findAll(QUEUE_ITEM, Duration.ZERO).size() == 2);
        final TeamApiClient.QueueSnapshot snapBefore = TeamApiClient.fetchAgentQueue(targetWs, targetRole);
        pushAppendVerified = snapBefore.count() == 2
                && PROMPT_ALPHA.equals(snapBefore.items().get(0).prompt())
                && PROMPT_BETA.equals(snapBefore.items().get(1).prompt());

        // 5. Reorder via UI down button on first item (alpha -> position 1, beta -> position 0)
        final String alphaId = snapBefore.items().get(0).id();
        final String betaId = snapBefore.items().get(1).id();
        UiHelper.clickVisible(this, descriptor(QUEUE_ITEM_DOWN_BUTTON, alphaId));
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Queue order to swap after clicking move-down", () -> {
            final TeamApiClient.QueueSnapshot s = TeamApiClient.fetchAgentQueue(targetWs, targetRole);
            return s.count() == 2 && betaId.equals(s.items().get(0).id());
        });
        reorderVerified = betaId.equals(TeamApiClient.fetchAgentQueue(targetWs, targetRole).items().get(0).id());

        // 6. Pause & unpause queue via REST -> verify live @Push paused badge
        TeamApiClient.pauseAgentQueue(targetWs, targetRole, true);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Paused badge to appear via @Push",
                () -> UiHelper.isDisplayedFast(QUEUE_PAUSED_BADGE));
        final boolean pausedShown = UiHelper.isDisplayedFast(QUEUE_PAUSED_BADGE);
        TeamApiClient.pauseAgentQueue(targetWs, targetRole, false);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Paused badge to hide via @Push",
                () -> !UiHelper.isDisplayedFast(QUEUE_PAUSED_BADGE));
        pauseBadgeVerified = pausedShown && !UiHelper.isDisplayedFast(QUEUE_PAUSED_BADGE);

        // 7. Click Edit on head item (beta) -> moves text back to composer and shrinks queue to 1
        UiHelper.clickVisible(this, descriptor(QUEUE_ITEM_EDIT_BUTTON, betaId));
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Edited queue item to move back into composer", () -> {
            final String cur = readInput(find(AGENT_COMPOSER_INPUT));
            return null != cur && cur.contains(PROMPT_BETA) && findAll(QUEUE_ITEM, Duration.ZERO).size() == 1;
        });
        editBackVerified = readInput(find(AGENT_COMPOSER_INPUT)).contains(PROMPT_BETA)
                && findAll(QUEUE_ITEM, Duration.ZERO).size() == 1;
        clearComposer();

        // 8. Click Clear in UI -> queue empties and panel hides
        UiHelper.clickVisible(this, QUEUE_CLEAR_BUTTON);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Queue panel to hide after clicking Clear",
                () -> !UiHelper.isDisplayedFast(AGENT_QUEUE_PANEL));
        clearVerified = !UiHelper.isDisplayedFast(AGENT_QUEUE_PANEL)
                && TeamApiClient.fetchAgentQueue(targetWs, targetRole).count() == 0;
    }

    @Override
    public final void finals() {

        clearComposer();
        if (!targetWs.isBlank() && !targetRole.isBlank()) {
            try {
                TeamApiClient.clearAgentQueue(targetWs, targetRole);
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(AGENT_PANEL) && UiHelper.isPresentFast(AGENT_QUEUE_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(controlsPresent, "AgentPanel missing session-archive-btn or + Queue button");
        assertTrue(shiftEnterInsertedNewline, "Shift+Enter did not insert a newline in AgentPanel composer");
        if (sandboxExercised) {
            assertTrue(blankPromptRejected, "Blank queue prompt was not rejected with HTTP 400");
            assertTrue(uiEnqueueVerified, "Clicking + Queue did not stage message and clear composer");
            assertTrue(pushAppendVerified, "REST queue append did not update UI via @Push");
            assertTrue(reorderVerified, "Clicking queue move-down button did not reorder queued items");
            assertTrue(pauseBadgeVerified, "Queue pause/unpause did not toggle live Paused badge");
            assertTrue(editBackVerified, "Clicking queue Edit button did not move prompt back to composer");
            assertTrue(clearVerified, "Clicking queue Clear button did not empty queue and hide panel");
        }
        return true;
    }

    private void clearComposer() {

        if (UiHelper.isPresentFast(AGENT_COMPOSER_INPUT)) {
            final WebElement input = find(AGENT_COMPOSER_INPUT);
            final String current = readInput(input);
            if (null != current && !current.isEmpty()) {
                UiHelper.clickElement(this, input);
                UiHelper.clearInput(this, input);
                input.sendKeys(Keys.TAB);
                UiHelper.waitForIdle(this);
            }
        }
    }
}
