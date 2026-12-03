package bot.tree.archive;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;

import static bot.shared.Locators.ARCHIVE_AGENT_FILTER;
import static bot.shared.Locators.ARCHIVE_DOWNLOAD_MD_BUTTON;
import static bot.shared.Locators.ARCHIVE_PRINT_BUTTON;
import static bot.shared.Locators.ARCHIVE_SEARCH_INPUT;
import static bot.shared.Locators.ARCHIVE_SESSION_ITEM;
import static bot.shared.Locators.ARCHIVE_STATUS_FILTER;
import static bot.shared.Locators.ARCHIVE_SUMMARY_PILL;
import static bot.shared.Locators.ARCHIVE_SYNC_BUTTON;
import static bot.shared.Locators.ARCHIVE_TRANSCRIPT_LOG;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of the {@code /archive} Searchable Session Archive view:
 * reconciles session list count and summary pill against {@code GET /api/v1/archives/sessions},
 * verifies transcript rendering and Markdown export HTTP contract ({@code GET .../markdown}),
 * and exercises full-text search filtering with deterministic zero-match &amp; restore cycle.
 */
@SuppressWarnings("unused")
public class SearchAndInspect extends Leaf {

    private static final String NO_MATCH_QUERY = "zzqa_archive_sentinel_no_match_9941";

    private TeamApiClient.ArchiveListSnapshot apiList;
    private String summaryPillText = "";
    private int renderedCount = 0;
    private boolean filtersPresent = false;
    private boolean detailControlsPresent = true;
    private boolean markdownEndpointOk = true;
    private int countAfterNoMatchSearch = -1;
    private int countAfterRestore = -1;

    @Override
    public final void action() throws SafeguardException {

        apiList = TeamApiClient.fetchArchivedSessions("", "ALL", "");
        filtersPresent = UiHelper.isPresentFast(ARCHIVE_AGENT_FILTER)
                && UiHelper.isPresentFast(ARCHIVE_STATUS_FILTER)
                && UiHelper.isPresentFast(ARCHIVE_SEARCH_INPUT)
                && UiHelper.isPresentFast(ARCHIVE_SYNC_BUTTON);
        summaryPillText = find(ARCHIVE_SUMMARY_PILL).getText().trim();
        renderedCount = findAll(ARCHIVE_SESSION_ITEM, Duration.ZERO).size();

        if (!apiList.sessions().isEmpty()) {
            // Select a session with messages if available, else the first item
            final List<WebElement> cards = findAll(ARCHIVE_SESSION_ITEM, Duration.ZERO);
            TeamApiClient.ArchivedSessionItem chosen = apiList.sessions().get(0);
            for (final TeamApiClient.ArchivedSessionItem item : apiList.sessions()) {
                if (item.messageCount() > 0) {
                    chosen = item;
                    break;
                }
            }
            for (final WebElement card : cards) {
                if (chosen.sessionId().equals(card.getAttribute("data-session-id"))) {
                    UiHelper.clickElement(this, card);
                    UiHelper.waitForIdle(this);
                    break;
                }
            }
            detailControlsPresent = UiHelper.isPresentFast(ARCHIVE_TRANSCRIPT_LOG)
                    && UiHelper.isPresentFast(ARCHIVE_DOWNLOAD_MD_BUTTON)
                    && UiHelper.isPresentFast(ARCHIVE_PRINT_BUTTON);

            final TeamApiClient.ApiResult mdRes = TeamApiClient.fetchArchivedSessionMarkdownRaw(chosen.sessionId());
            markdownEndpointOk = mdRes.statusCode() == 200
                    && !mdRes.body().isBlank()
                    && mdRes.body().contains(chosen.agentId());
        } else {
            detailControlsPresent = UiHelper.isPresentFast(ARCHIVE_TRANSCRIPT_LOG);
            markdownEndpointOk = true;
        }

        // Exercise live search filtering: sentinel query yields 0 items, clearing restores full list
        final WebElement searchInput = find(ARCHIVE_SEARCH_INPUT);
        UiHelper.clickElement(this, searchInput);
        UiHelper.clearInput(this, searchInput);
        searchInput.sendKeys(NO_MATCH_QUERY, Keys.TAB);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Archive search to filter to 0 results",
                () -> findAll(ARCHIVE_SESSION_ITEM, Duration.ZERO).isEmpty());
        UiHelper.waitForIdle(this);
        countAfterNoMatchSearch = findAll(ARCHIVE_SESSION_ITEM, Duration.ZERO).size();

        final WebElement clearInput = find(ARCHIVE_SEARCH_INPUT);
        UiHelper.clickElement(this, clearInput);
        UiHelper.clearInput(this, clearInput);
        clearInput.sendKeys(Keys.TAB);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Archive list to restore after clearing search",
                () -> findAll(ARCHIVE_SESSION_ITEM, Duration.ZERO).size() == apiList.count());
        UiHelper.waitForIdle(this);
        countAfterRestore = findAll(ARCHIVE_SESSION_ITEM, Duration.ZERO).size();
    }

    @Override
    public final void finals() {

        if (UiHelper.isPresentFast(ARCHIVE_SEARCH_INPUT)) {
            final WebElement input = find(ARCHIVE_SEARCH_INPUT);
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

        return UiHelper.isPresentFast(ARCHIVE_SUMMARY_PILL) && UiHelper.isPresentFast(ARCHIVE_SEARCH_INPUT);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(filtersPresent, "Session Archive filter/sync controls missing");
        assertTrue(summaryPillText.contains(apiList.count() + " session"),
                "Archive summary pill '" + summaryPillText + "' disagrees with API count " + apiList.count());
        assertEquals(apiList.count(), renderedCount,
                "Rendered Session Archive items disagree with GET /api/v1/archives/sessions");
        assertTrue(detailControlsPresent, "Session Archive transcript / export controls missing");
        assertTrue(markdownEndpointOk, "GET /api/v1/archives/sessions/{id}/markdown did not return valid Markdown");
        assertEquals(0, countAfterNoMatchSearch, "Unmatched archive search query should yield 0 session cards");
        assertEquals(apiList.count(), countAfterRestore, "Clearing archive search did not restore full session list");
        return true;
    }
}
