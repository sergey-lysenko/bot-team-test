package bot.tree.meetingRoom;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static bot.shared.Locators.FILE_PREVIEW_CLOSE_BUTTON;
import static bot.shared.Locators.FILE_PREVIEW_CODE;
import static bot.shared.Locators.FILE_PREVIEW_ERROR;
import static bot.shared.Locators.FILE_PREVIEW_HIGHLIGHTED_LINE;
import static bot.shared.Locators.FILE_PREVIEW_LIGHTBOX;
import static bot.shared.Locators.FILE_PREVIEW_META;
import static bot.shared.Locators.MEETING_CHANNEL_BY_ID;
import static bot.shared.Locators.MEETING_CHANNEL_LIST;
import static bot.shared.Locators.MEETING_CHAT_LOG_TESTID;
import static bot.shared.Locators.MEETING_CHAT_PREVIEW_LINK;
import static bot.shared.Locators.MEETING_CHAT_TOOL_PREVIEW_LINK;
import static bot.shared.Locators.MEETING_CHAT_TOOL_QUOTE;
import static bot.shared.Locators.MEETING_HEADER;
import static bot.shared.Locators.MEETING_VIEW_FULL_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-72} local/repo file quick previews and full-width single-line tool-call rows:
 * <ul>
 *     <li>Read-only on any BT-72 host: {@code GET /api/v1/files/preview} text contract + security
 *         headers ({@code X-Content-Type-Options: nosniff}, {@code Cache-Control: no-store}),
 *         strict {@code 403} boundary denials ({@code .env}, {@code etc/env}, {@code etc/j},
 *         {@code .git/config}, traversal, non-media {@code /raw}), and {@code 400} on compacted
 *         ellipsis paths.</li>
 *     <li>Sandbox-only ({@code isSandbox()}): creates a disposable scoped channel, posts a
 *         zero-dispatch message with {@code file://...#L1-L2}, inline-code label
 *         <code>[`README.md`](file://...)</code>, forbidden {@code .git/config} link, untouched
 *         inline code, a {@code read_file} tool-call row, and a long single-line {@code run_command}
 *         tool-call row; verifies {@code .bt-tool-quote} single-line {@code nowrap}/{@code ellipsis}
 *         + full-text tooltip, opens &amp; closes {@code file-preview-lightbox} from both Markdown
 *         and tool-call links with line-range highlighting, verifies clean {@code HTTP 403} error
 *         rendering, zero horizontal overflow on Desktop &amp; Mobile, and archives cleanly.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class FilePreviewAndToolRows extends Leaf {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String LONG_CMD_SENTINEL =
            "BT72_SINGLE_LINE_FULL_WIDTH_ELLIPSIS_QA_SENTINEL_1234567890_ABCDEFGHIJKLMNOPQRSTUVWXYZ_0123456789";

    private boolean previewApiSupported = false;
    private boolean previewTextApiOk = false;
    private boolean previewSecurityDenialsOk = false;

    private boolean sandboxExercised = false;
    private boolean toolQuoteSingleLineOk = false;
    private boolean inlineCodeUntouchedOk = false;
    private boolean markdownFileLinkLightboxOk = false;
    private boolean toolCallFileLinkLightboxOk = false;
    private boolean forbiddenLinkErrorOk = false;
    private boolean zeroAgentsWoken = false;

    private String createdRoomId = "";
    private boolean archivedRoom = false;

    @Override
    public final void action() throws SafeguardException {

        previewApiSupported = false;
        previewTextApiOk = false;
        previewSecurityDenialsOk = false;
        sandboxExercised = false;
        toolQuoteSingleLineOk = false;
        inlineCodeUntouchedOk = false;
        markdownFileLinkLightboxOk = false;
        toolCallFileLinkLightboxOk = false;
        forbiddenLinkErrorOk = false;
        zeroAgentsWoken = false;
        createdRoomId = "";
        archivedRoom = false;

        UiHelper.dismissOverlays(this);
        ensureGeneralSelected();

        // 1. Read-only API contract & security boundary verification (safe on both :8090 and :8091)
        final TeamApiClient.BinaryApiResult readmeRes =
                TeamApiClient.fetchFilePreviewRaw("README.md", null, null, 1, 2, false);
        final String contentType = readmeRes.headerFirst("content-type").toLowerCase();
        previewApiSupported = readmeRes.statusCode() == 200 && contentType.contains("application/json");
        if (!previewApiSupported) {
            return;
        }

        try {
            final JsonNode readmeJson = MAPPER.readTree(new String(readmeRes.body(), StandardCharsets.UTF_8));
            final boolean headersOk = "nosniff".equalsIgnoreCase(readmeRes.headerFirst("x-content-type-options"))
                    && readmeRes.headerFirst("cache-control").toLowerCase().contains("no-store");
            previewTextApiOk = headersOk
                    && "text".equals(readmeJson.path("kind").asText(""))
                    && readmeJson.path("totalLines").asInt(0) > 0
                    && readmeJson.path("highlightStart").asInt(0) == 1
                    && !readmeJson.path("content").asText("").isBlank();
        } catch (final Exception ex) {
            previewTextApiOk = false;
        }

        final int stDotEnv = TeamApiClient.fetchFilePreviewRaw(".env", null, null, null, null, false).statusCode();
        final int stEtcEnv = TeamApiClient.fetchFilePreviewRaw("etc/env", null, null, null, null, false).statusCode();
        final int stEtcJ = TeamApiClient.fetchFilePreviewRaw("etc/j", null, null, null, null, false).statusCode();
        final int stGitCfg = TeamApiClient.fetchFilePreviewRaw(".git/config", null, null, null, null, false).statusCode();
        final int stTrav = TeamApiClient.fetchFilePreviewRaw("../../etc/passwd", null, null, null, null, false).statusCode();
        final int stRawText = TeamApiClient.fetchFilePreviewRawMedia("README.md", null, null).statusCode();
        final int stEllipsis = TeamApiClient.fetchFilePreviewRaw("\u2026/README.md", null, null, null, null, false).statusCode();
        previewSecurityDenialsOk = stDotEnv == 403
                && stEtcEnv == 403
                && stEtcJ == 403
                && stGitCfg == 403
                && stTrav == 403
                && stRawText == 403
                && stEllipsis == 400;

        // 2. Sandbox-only interactive UI verification (zero LLM runs, disposable scoped channel)
        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        if (!health.isSandbox()) {
            return;
        }

        final List<TeamApiClient.WorkspaceSummary> workspaces = TeamApiClient.fetchWorkspaces();
        final List<TeamApiClient.AgentSummary> allAgents = workspaces.stream()
                .flatMap(w -> w.agents().stream())
                .toList();
        if (allAgents.size() < 2) {
            return;
        }
        final TeamApiClient.AgentSummary senderAgent = allAgents.get(0);
        final TeamApiClient.AgentSummary peerAgent = allAgents.get(1);
        final String dataDir = TeamApiClient.fetchStorageOverview().dataDir();
        if (null == dataDir || dataDir.isBlank()) {
            return;
        }

        // Resolve absolute sandbox repo README.md & .git/config dynamically (no hardcoded host paths)
        final String repoLeaf = extractRepoLeaf(senderAgent.cwd());
        final String readmeAbs = Path.of(dataDir, "sandbox-repos", repoLeaf, "README.md").normalize().toString();
        final String gitCfgAbs = Path.of(dataDir, "sandbox-repos", repoLeaf, ".git", "config").normalize().toString();

        sandboxExercised = true;
        try {
            final String uniqueSlug = "qa-bt72-" + (System.currentTimeMillis() % 100000);
            final TeamApiClient.ApiResult createRes = TeamApiClient.createOrFindRoomRaw(
                    uniqueSlug, "QA BT-72 File Preview", "File quick preview & single-line tool-call rows",
                    List.of(senderAgent.id(), peerAgent.id()), "user", 2);
            assertTrue(createRes.is2xx(),
                    "Failed to create scoped channel for BT-72 QA: HTTP " + createRes.statusCode() + " " + createRes.body());
            createdRoomId = createRes.json().path("room").path("id").asText("");
            assertTrue(!createdRoomId.isBlank(), "Created BT-72 QA room id was blank");

            final String roomItemLoc = descriptor(MEETING_CHANNEL_BY_ID, createdRoomId);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "BT-72 QA channel to appear via @Push",
                    () -> UiHelper.isPresentFast(roomItemLoc));
            UiHelper.scrollIntoView(UiHelper.findRaw(this, roomItemLoc));
            UiHelper.clickVisible(this, roomItemLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room to switch to BT-72 QA channel",
                    () -> readHeaderText().contains("#" + createdRoomId));
            UiHelper.waitForIdle(this);
            ensureFullViewMode();

            final String msg = String.join("\n",
                    "> \uD83D\uDEE0 `read_file` \u00B7 `README.md:1-2`",
                    "",
                    "> \uD83D\uDEE0 `run_command` \u00B7 Verify BT-72 single-line row \u2014 `git status -s && echo " + LONG_CMD_SENTINEL + "`",
                    "",
                    "Preview [README.md](file://" + readmeAbs + "#L1-L2), inline label [`README.md`](file://" + readmeAbs + "#L1), and [git config](file://" + gitCfgAbs + ").",
                    "Untouched inline code: `[NotALink.md](file://" + readmeAbs + "#L1)`."
            );
            final TeamApiClient.ApiResult postRes = TeamApiClient.postRoomMessageWithNotifyNoDispatch(
                    createdRoomId, senderAgent.id(), msg, List.of());
            assertTrue(postRes.is2xx(), "Failed to post BT-72 QA message: HTTP " + postRes.statusCode());

            UiHelper.waitUntil(this, Duration.ofSeconds(10), "BT-72 tool quotes and preview links to render via @Push",
                    () -> findAll(MEETING_CHAT_TOOL_QUOTE, Duration.ZERO).size() >= 2
                            && findAll(MEETING_CHAT_PREVIEW_LINK, Duration.ZERO).size() >= 4
                            && !findAll(MEETING_CHAT_TOOL_PREVIEW_LINK, Duration.ZERO).isEmpty());
            UiHelper.waitForIdle(this);

            // A. Verify .bt-tool-quote CSS single-line nowrap/ellipsis + full tooltip + single-line height
            toolQuoteSingleLineOk = verifyToolQuoteSingleLineMetrics();
            inlineCodeUntouchedOk = verifyInlineCodeUntouched();
            UiHelper.assertNoHorizontalOverflow("Meeting Room with BT-72 tool-call rows");

            final String urlBefore = UiHelper.currentUrl();

            // B. Click Markdown [README.md](file://...#L1-L2) -> opens lightbox with 2 highlighted lines
            final WebElement mdReadmeLink = findPreviewLink(readmeAbs, "startLine=1", "endLine=2");
            assertTrue(null != mdReadmeLink, "Missing rewritten README.md#L1-L2 link in Meeting Room");
            UiHelper.scrollIntoView(mdReadmeLink);
            UiHelper.clickElement(this, mdReadmeLink);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "File preview lightbox to load README.md lines 1-2",
                    () -> UiHelper.isDisplayedFast(FILE_PREVIEW_LIGHTBOX)
                            && UiHelper.isDisplayedFast(FILE_PREVIEW_CODE)
                            && findAll(FILE_PREVIEW_HIGHLIGHTED_LINE, Duration.ZERO).size() == 2);
            UiHelper.assertNoHorizontalOverflow("BT-72 File Preview Lightbox");
            final String codeText = UiHelper.findRaw(this, FILE_PREVIEW_CODE).getText();
            final boolean mdOpenedOk = codeText.contains("Alpha Lab")
                    && urlBefore.equals(UiHelper.currentUrl());

            UiHelper.clickVisible(this, FILE_PREVIEW_CLOSE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "File preview lightbox to close on Close click",
                    () -> !UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX));
            markdownFileLinkLightboxOk = mdOpenedOk && !UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX);

            // C. Click read_file tool-call link -> opens lightbox with highlighted lines 1-2 -> Escape closes
            final WebElement toolLink = findAll(MEETING_CHAT_TOOL_PREVIEW_LINK, Duration.ZERO).get(0);
            UiHelper.scrollIntoView(toolLink);
            UiHelper.clickElement(this, toolLink);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Tool-call file preview lightbox to open",
                    () -> UiHelper.isDisplayedFast(FILE_PREVIEW_LIGHTBOX)
                            && findAll(FILE_PREVIEW_HIGHLIGHTED_LINE, Duration.ZERO).size() == 2);
            final WebElement closeBtn = UiHelper.findRaw(this, FILE_PREVIEW_CLOSE_BUTTON);
            focusElement(closeBtn);
            closeBtn.sendKeys(Keys.ESCAPE);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Tool-call file preview lightbox to close on Escape", () -> {
                if (!UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX)) {
                    return true;
                }
                if (UiHelper.isPresentFast(FILE_PREVIEW_CLOSE_BUTTON)) {
                    final WebElement btn = UiHelper.findRaw(this, FILE_PREVIEW_CLOSE_BUTTON);
                    focusElement(btn);
                    btn.sendKeys(Keys.ESCAPE);
                }
                return !UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX);
            });
            toolCallFileLinkLightboxOk = !UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX)
                    && urlBefore.equals(UiHelper.currentUrl());

            // D. Click forbidden .git/config link -> opens lightbox and displays clean HTTP 403 error card
            final WebElement forbiddenLink = findPreviewLink(".git", "", "");
            assertTrue(null != forbiddenLink, "Missing rewritten .git/config link in Meeting Room");
            UiHelper.scrollIntoView(forbiddenLink);
            UiHelper.clickElement(this, forbiddenLink);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Forbidden file preview lightbox to display HTTP 403 error",
                    () -> UiHelper.isDisplayedFast(FILE_PREVIEW_LIGHTBOX)
                            && UiHelper.isDisplayedFast(FILE_PREVIEW_ERROR)
                            && UiHelper.findRaw(this, FILE_PREVIEW_META).getText().contains("403"));
            UiHelper.clickVisible(this, FILE_PREVIEW_CLOSE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Forbidden error lightbox to close",
                    () -> !UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX));
            forbiddenLinkErrorOk = !UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX);

            zeroAgentsWoken = TeamApiClient.fetchHealth().runningAgents() == 0;
        } finally {
            cleanupCreatedRoom();
        }
    }

    @Override
    public final void finals() {

        cleanupCreatedRoom();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(MEETING_CHANNEL_LIST) && UiHelper.isPresentFast(MEETING_CHAT_LOG_TESTID);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        if (!previewApiSupported) {
            return true;
        }
        assertTrue(previewTextApiOk,
                "GET /api/v1/files/preview?path=README.md failed text contract or nosniff/no-store headers");
        assertTrue(previewSecurityDenialsOk,
                "BT-72 security boundary failed: expected 403 on .env/etc/env/etc/j/.git/config/traversal/raw-text and 400 on ellipsis");
        if (sandboxExercised) {
            assertTrue(toolQuoteSingleLineOk,
                    "BT-72 .bt-tool-quote rows failed single-line nowrap/ellipsis CSS, height <= 36px, or full-text title tooltip");
            assertTrue(inlineCodeUntouchedOk,
                    "BT-72 rewriter must never rewrite file:// links inside inline code spans");
            assertTrue(markdownFileLinkLightboxOk,
                    "Clicking Markdown file:// link did not open/highlight/close file-preview-lightbox cleanly");
            assertTrue(toolCallFileLinkLightboxOk,
                    "Clicking read_file tool-call link did not open/highlight/Escape-close file-preview-lightbox cleanly");
            assertTrue(forbiddenLinkErrorOk,
                    "Clicking forbidden .git/config link did not render HTTP 403 error state in file-preview-lightbox");
            assertTrue(zeroAgentsWoken,
                    "BT-72 zero-dispatch Meeting Room message unexpectedly woke a sandbox agent");
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private boolean verifyToolQuoteSingleLineMetrics() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return false;
        }
        final Object raw = js.executeScript(
                "const quotes = Array.from(document.querySelectorAll('[data-testid=\"meeting-chat-log\"] blockquote.bt-tool-quote'));"
                        + "let sawLong = false;"
                        + "let allOk = quotes.length >= 2;"
                        + "for (const bq of quotes) {"
                        + "  const p = bq.querySelector('p');"
                        + "  if (!p) { allOk = false; continue; }"
                        + "  const cs = getComputedStyle(p);"
                        + "  const h = p.getBoundingClientRect().height;"
                        + "  const title = p.getAttribute('title') || '';"
                        + "  if (cs.whiteSpace !== 'nowrap' || cs.overflow !== 'hidden' || cs.textOverflow !== 'ellipsis' || h <= 0 || h > 36) {"
                        + "    allOk = false;"
                        + "  }"
                        + "  if (title.includes(arguments[0])) { sawLong = true; }"
                        + "}"
                        + "return { allOk: allOk, sawLong: sawLong, count: quotes.length };",
                LONG_CMD_SENTINEL);
        if (raw instanceof final Map<?, ?> m) {
            return Boolean.TRUE.equals(m.get("allOk")) && Boolean.TRUE.equals(m.get("sawLong"));
        }
        return false;
    }

    private boolean verifyInlineCodeUntouched() {

        for (final WebElement link : findAll(MEETING_CHAT_PREVIEW_LINK, Duration.ZERO)) {
            final String txt = link.getText();
            if (null != txt && txt.contains("NotALink.md")) {
                return false;
            }
        }
        return true;
    }

    private WebElement findPreviewLink(final String pathContains, final String q1, final String q2) {

        for (final WebElement link : findAll(MEETING_CHAT_PREVIEW_LINK, Duration.ZERO)) {
            final String href = link.getAttribute("href");
            if (null == href) {
                continue;
            }
            if ((pathContains.isEmpty() || href.contains(pathContains) || href.contains(pathContains.replace("/", "%2F")))
                    && (q1.isEmpty() || href.contains(q1))
                    && (q2.isEmpty() || href.contains(q2))) {
                return link;
            }
        }
        return null;
    }

    private void ensureFullViewMode() {

        if (UiHelper.isPresentFast(MEETING_CHAT_LOG_TESTID) && UiHelper.isPresentFast(MEETING_VIEW_FULL_BUTTON)) {
            final String mode = UiHelper.findRaw(this, MEETING_CHAT_LOG_TESTID).getAttribute("data-view-mode");
            if ("subjects".equals(mode)) {
                UiHelper.scrollIntoView(UiHelper.findRaw(this, MEETING_VIEW_FULL_BUTTON));
                UiHelper.clickVisible(this, MEETING_VIEW_FULL_BUTTON);
                UiHelper.waitUntil(this, Duration.ofSeconds(6), "Meeting Room to switch to Full mode",
                        () -> "full".equals(UiHelper.findRaw(this, MEETING_CHAT_LOG_TESTID).getAttribute("data-view-mode")));
                UiHelper.waitForIdle(this);
            }
        }
    }

    private void ensureGeneralSelected() {

        final String generalLoc = descriptor(MEETING_CHANNEL_BY_ID, "general");
        if (UiHelper.isPresentFast(generalLoc)
                && UiHelper.isPresentFast(MEETING_HEADER)
                && !readHeaderText().contains("#general")) {
            UiHelper.scrollIntoView(UiHelper.findRaw(this, generalLoc));
            UiHelper.clickVisible(this, generalLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Meeting Room to select #general",
                    () -> readHeaderText().contains("#general"));
            UiHelper.waitForIdle(this);
        }
    }

    private void cleanupCreatedRoom() {

        if (UiHelper.isDisplayedFast(FILE_PREVIEW_CLOSE_BUTTON)) {
            try {
                UiHelper.clickVisible(this, FILE_PREVIEW_CLOSE_BUTTON);
                UiHelper.waitUntil(this, Duration.ofSeconds(3), () -> !UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX));
            } catch (final Exception ignored) {
                // Best-effort lightbox dismissal
            }
        }
        if (UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX)) {
            sendKeys(Keys.ESCAPE);
            try {
                UiHelper.waitUntil(this, Duration.ofSeconds(3), () -> !UiHelper.isPresentFast(FILE_PREVIEW_LIGHTBOX));
            } catch (final Exception ignored) {
                // Best-effort Escape dismissal
            }
        }
        UiHelper.dismissOverlays(this);
        if (!createdRoomId.isBlank() && !archivedRoom) {
            try {
                final TeamApiClient.ApiResult res = TeamApiClient.archiveRoomRaw(createdRoomId, "", "");
                archivedRoom = res.is2xx();
            } catch (final Exception ignored) {
                // Best-effort room archive cleanup
            }
        }
        try {
            ensureGeneralSelected();
            if (!createdRoomId.isBlank()) {
                final String roomItemLoc = descriptor(MEETING_CHANNEL_BY_ID, createdRoomId);
                UiHelper.waitUntil(this, Duration.ofSeconds(6), "Archived BT-72 room to disappear from active rail",
                        () -> !UiHelper.isDisplayedFast(roomItemLoc));
            }
        } catch (final Exception ignored) {
            // Best-effort navigation back to #general
        }
    }

    private String readHeaderText() {

        if (!UiHelper.isPresentFast(MEETING_HEADER)) {
            return "";
        }
        final WebElement el = UiHelper.findRaw(this, MEETING_HEADER);
        UiHelper.scrollIntoView(el);
        return el.getText().trim();
    }

    private static void focusElement(final WebElement el) {

        if (null != el && null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            js.executeScript("arguments[0].focus();", el);
        }
    }

    private static String extractRepoLeaf(final String cwd) {

        if (null == cwd || cwd.isBlank()) {
            return "alpha-lab";
        }
        final String norm = cwd.replace('\\', '/').replaceAll("/+$", "");
        final int slash = norm.lastIndexOf('/');
        return slash >= 0 && slash < norm.length() - 1 ? norm.substring(slash + 1) : norm;
    }
}
