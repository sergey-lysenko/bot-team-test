package bot.tree.meetingRoom;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static bot.shared.Locators.MEETING_CHANNEL_BY_ID;
import static bot.shared.Locators.MEETING_CHANNEL_LIST;
import static bot.shared.Locators.MEETING_CHAT_LOG_TESTID;
import static bot.shared.Locators.MEETING_CHAT_MATH_BLOCK;
import static bot.shared.Locators.MEETING_CHAT_MD_TABLE_WRAP;
import static bot.shared.Locators.MEETING_HEADER;
import static bot.shared.Locators.MEETING_VIEW_FULL_BUTTON;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies hardened GFM Markdown table rendering ({@code bot-ui 0.2.0}) in live Vaadin
 * {@code <vaadin-markdown>} and standalone printable HTML ({@code /api/print/room/...}):
 * <ul>
 *     <li>Wide GFM pipe tables containing unescaped pipes inside inline code ({@code `|CTE|`},
 *         multi-backtick {@code `` `a|b` ``}) and inline LaTeX ({@code $|e_y|$}, {@code $\|v\|_2$},
 *         {@code $|e_y| \le 0.5$}), 1-dash column separators ({@code | - | -: | :-: | -: |}),
 *         and currency rates ({@code $5/mo}, {@code $10/mo}) render as semantic {@code <table>}
 *         inside {@code .bot-md-table-wrap} (never degraded raw-pipe paragraphs), preserve
 *         {@code align="left|center|right"} and computed {@code text-align}, hydrate KaTeX
 *         without errors, neutralize inline XSS payloads, and scroll horizontally without page
 *         overflow on both Desktop and Mobile viewports.</li>
 *     <li>Multi-line and single-line display math blocks ({@code $$...$$} and {@code \[...\]})
 *         immediately following a table without a blank line render as {@code .bot-math-block}
 *         with hydrated KaTeX, never swallowed as table rows.</li>
 *     <li>Standalone Print View HTML ({@code /api/print/room/...}) renders aligned {@code <table>}
 *         cells with {@code <code>|CTE|</code>}, unescaped GFM pipes, XSS escaping, and non-swallowed
 *         display math.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class MarkdownTables extends Leaf {

    private static final String TABLE_PAYLOAD = String.join("\n",
            "**1. Consist & Resonance Signature (`0.30 Hz`)**",
            "| Car (Wheelbase) | Max `|CTE|` (RMS) | Price ($/mo) | **$|e_y|$** | Norm & Escape | Wide Telemetry Notes |",
            "| - | -: | :-: | -: | :-: | :--- |",
            "| Car 0 (`14m`) | `0.26 m` | $5/mo | $\\|v\\|_2$ | `` `a|b` `` | Steady-state lateral tracking OK |",
            "| Car 1 (`18m`) | `0.42 m` | $10/mo | $|e_y| \\le 0.5$ | e \\| f | XSS check <img src=x onerror=\"window.btMdTableXss=1\"><script>window.btMdTableXss=2</script> |",
            "$$",
            "\\rho(v) = \\begin{cases} -1.0 & v \\le 8 \\\\ +0.15 & v \\ge 22 \\end{cases}",
            "$$",
            "",
            "| SingleDollar | Formula |",
            "| - | -: |",
            "| Row 1 | $|x| = 1$ |",
            "$$|x| = 1$$",
            "",
            "| MultiBracket | Expr |",
            "| - | :-: |",
            "| Row 1 | $\\alpha$ |",
            "\\[",
            "|y| = 2",
            "\\]",
            "",
            "| SingleBracket | Expr |",
            "| - | -: |",
            "| Row 1 | $\\beta$ |",
            "\\[|z| = 3\\]"
    );

    private boolean sandboxExercised = false;
    private boolean liveTableDomOk = false;
    private String liveTableDiag = "";
    private boolean printRoomHtmlOk = false;
    private String printRoomDiag = "";
    private boolean zeroAgentsWoken = false;

    private String createdRoomId = "";
    private boolean archivedRoom = false;

    @Override
    public final void action() throws SafeguardException {

        sandboxExercised = false;
        liveTableDomOk = false;
        liveTableDiag = "";
        printRoomHtmlOk = false;
        printRoomDiag = "";
        zeroAgentsWoken = false;
        createdRoomId = "";
        archivedRoom = false;

        UiHelper.dismissOverlays(this);
        ensureGeneralSelected();

        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        if (!health.isSandbox()) {
            return;
        }
        final List<TeamApiClient.AgentSummary> allAgents = TeamApiClient.fetchWorkspaces().stream()
                .flatMap(w -> w.agents().stream())
                .toList();
        if (allAgents.size() < 2) {
            return;
        }

        sandboxExercised = true;
        try {
            final String slug = "qa-md-tables-" + (System.currentTimeMillis() % 100000);
            final TeamApiClient.ApiResult createRes = TeamApiClient.createOrFindRoomRaw(
                    slug, "QA Markdown Tables", "bot-ui 0.2.0 GFM tables, KaTeX & print verification",
                    List.of(allAgents.get(0).id(), allAgents.get(1).id()), "user", 2);
            assertTrue(createRes.is2xx(),
                    "Failed to create scoped channel for MarkdownTables QA: HTTP "
                            + createRes.statusCode() + " " + createRes.body());
            createdRoomId = createRes.json().path("room").path("id").asText("");
            assertTrue(!createdRoomId.isBlank(), "Created MarkdownTables QA room id was blank");

            final String roomItemLoc = descriptor(MEETING_CHANNEL_BY_ID, createdRoomId);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "MarkdownTables QA channel to appear via @Push",
                    () -> UiHelper.isPresentFast(roomItemLoc));
            UiHelper.clickVisible(this, roomItemLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room to switch to MarkdownTables QA channel",
                    () -> readHeaderText().contains("#" + createdRoomId));
            UiHelper.waitForIdle(this);
            ensureFullViewMode();

            final TeamApiClient.ApiResult postRes = TeamApiClient.postRoomMessageWithNotifyNoDispatch(
                    createdRoomId, allAgents.get(0).id(), TABLE_PAYLOAD, List.of());
            assertTrue(postRes.is2xx(), "Failed to post MarkdownTables QA payload: HTTP " + postRes.statusCode());

            UiHelper.waitUntil(this, Duration.ofSeconds(12),
                    "4 GFM tables inside .bot-md-table-wrap and 4 hydrated .bot-math-block elements to render",
                    () -> UiHelper.isPresentFast(MEETING_CHAT_MD_TABLE_WRAP)
                            && UiHelper.isPresentFast(MEETING_CHAT_MATH_BLOCK)
                            && isTablesAndKatexReady());
            UiHelper.waitForIdle(this);

            inspectLiveTableDom();
            UiHelper.assertNoHorizontalOverflow("Meeting Room with wide GFM Markdown tables and display math");

            verifyPrintRoomHtml();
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

        if (!sandboxExercised) {
            return true;
        }
        assertTrue(liveTableDomOk, "Live <vaadin-markdown> GFM table/math verification failed: " + liveTableDiag);
        assertTrue(printRoomHtmlOk, "Standalone /api/print/room HTML table verification failed: " + printRoomDiag);
        assertTrue(zeroAgentsWoken, "MarkdownTables zero-dispatch message unexpectedly woke a sandbox agent");
        return true;
    }

    private boolean isTablesAndKatexReady() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return false;
        }
        final Object ready = js.executeScript(
                "const log = document.querySelector('[data-testid=\"meeting-chat-log\"]');"
                        + "if (!log) return false;"
                        + "const wraps = log.querySelectorAll('.bot-md-table-wrap > table');"
                        + "const blocks = log.querySelectorAll('.bot-math-block > bot-math[data-display=\"true\"]');"
                        + "if (wraps.length < 4 || blocks.length < 4) return false;"
                        + "const allMath = Array.from(log.querySelectorAll('bot-math'));"
                        + "return allMath.length >= 10 && allMath.every(m => m.querySelector('.katex') !== null);");
        return Boolean.TRUE.equals(ready);
    }

    @SuppressWarnings("unchecked")
    private void inspectLiveTableDom() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            liveTableDomOk = false;
            liveTableDiag = "WebDriver does not support JavascriptExecutor";
            return;
        }
        final Object raw = js.executeScript(
                "const log = document.querySelector('[data-testid=\"meeting-chat-log\"]');"
                        + "if (!log) return { ok: false, diag: 'missing meeting-chat-log' };"
                        + "const errs = [];"
                        + "if (window.btMdTableXss) errs.push('XSS executed: ' + window.btMdTableXss);"
                        + "const rawPipeParas = Array.from(log.querySelectorAll('p')).filter(p => "
                        + "  (p.textContent || '').includes('| Car (Wheelbase) |') || (p.textContent || '').includes('| - | -: |'));"
                        + "if (rawPipeParas.length > 0) errs.push('raw pipe table degraded to <p>');"
                        + "const wraps = Array.from(log.querySelectorAll('.bot-md-table-wrap'));"
                        + "if (wraps.length !== 4) errs.push('expected 4 .bot-md-table-wrap, got ' + wraps.length);"
                        + "const t0 = wraps[0] ? wraps[0].querySelector('table') : null;"
                        + "if (!t0) { errs.push('missing first table'); }"
                        + "else {"
                        + "  const wCs = getComputedStyle(wraps[0]);"
                        + "  const tCs = getComputedStyle(t0);"
                        + "  if (wCs.overflowX !== 'auto' && wCs.overflowX !== 'scroll') errs.push('wrap overflowX=' + wCs.overflowX);"
                        + "  if (tCs.display !== 'table') errs.push('table display=' + tCs.display);"
                        + "  if (wraps[0].scrollWidth > wraps[0].clientWidth + 1) {"
                        + "    wraps[0].scrollLeft = 40;"
                        + "    if (wraps[0].scrollLeft <= 0) errs.push('wide table wrap failed horizontal scrollLeft');"
                        + "    wraps[0].scrollLeft = 0;"
                        + "  }"
                        + "  const ths = Array.from(t0.querySelectorAll('thead th'));"
                        + "  if (ths.length !== 6) errs.push('expected 6 th, got ' + ths.length);"
                        + "  else {"
                        + "    if ((ths[0].textContent || '').trim() !== 'Car (Wheelbase)') errs.push('th0=' + ths[0].textContent);"
                        + "    const th1Code = ths[1].querySelector('code');"
                        + "    if (!th1Code || th1Code.textContent !== '|CTE|') errs.push('th1 code missing |CTE|');"
                        + "    if (ths[1].getAttribute('align') !== 'right' || getComputedStyle(ths[1]).textAlign !== 'right') errs.push('th1 align');"
                        + "    if ((ths[2].textContent || '').trim() !== 'Price ($/mo)') errs.push('th2=' + ths[2].textContent);"
                        + "    if (ths[2].getAttribute('align') !== 'center' || getComputedStyle(ths[2]).textAlign !== 'center') errs.push('th2 align');"
                        + "    const th3Math = ths[3].querySelector('strong bot-math');"
                        + "    if (!th3Math || th3Math.getAttribute('data-tex') !== '|e_y|' || !th3Math.querySelector('.katex')) errs.push('th3 math');"
                        + "    if (ths[3].getAttribute('align') !== 'right' || getComputedStyle(ths[3]).textAlign !== 'right') errs.push('th3 align');"
                        + "    if (ths[4].getAttribute('align') !== 'center') errs.push('th4 align');"
                        + "    if (ths[5].getAttribute('align') !== 'left' || getComputedStyle(ths[5]).textAlign !== 'left') errs.push('th5 align');"
                        + "  }"
                        + "  const trs = Array.from(t0.querySelectorAll('tbody tr'));"
                        + "  if (trs.length !== 2) errs.push('expected 2 body rows in t0, got ' + trs.length);"
                        + "  else {"
                        + "    const r0 = Array.from(trs[0].querySelectorAll('td'));"
                        + "    if (r0.length !== 6) errs.push('r0 cols=' + r0.length);"
                        + "    else {"
                        + "      if ((r0[2].textContent || '').trim() !== '$5/mo' || r0[2].querySelector('bot-math')) errs.push('r0 currency cell=' + r0[2].innerHTML);"
                        + "      if (r0[2].getAttribute('align') !== 'center') errs.push('r0 col2 align');"
                        + "      const normMath = r0[3].querySelector('bot-math');"
                        + "      if (!normMath || normMath.getAttribute('data-tex') !== '\\\\|v\\\\|_2' || !normMath.querySelector('.katex')) errs.push('r0 norm math=' + r0[3].innerHTML);"
                        + "      const r0Code = r0[4].querySelector('code');"
                        + "      if (!r0Code || r0Code.textContent !== '`a|b`') errs.push('r0 multi-backtick=' + r0[4].innerHTML);"
                        + "    }"
                        + "    const r1 = Array.from(trs[1].querySelectorAll('td'));"
                        + "    if (r1.length !== 6) errs.push('r1 cols=' + r1.length);"
                        + "    else {"
                        + "      if ((r1[2].textContent || '').trim() !== '$10/mo' || r1[2].querySelector('bot-math')) errs.push('r1 currency cell');"
                        + "      const ineqMath = r1[3].querySelector('bot-math');"
                        + "      if (!ineqMath || !ineqMath.querySelector('.katex')) errs.push('r1 ineq math');"
                        + "      if ((r1[4].textContent || '').trim() !== 'e | f') errs.push('r1 escaped pipe=' + r1[4].textContent);"
                        + "      if (r1[5].querySelector('script, img[onerror]')) errs.push('XSS element survived in table cell');"
                        + "    }"
                        + "  }"
                        + "}"
                        + "for (let ti = 1; ti < wraps.length; ti++) {"
                        + "  const rows = wraps[ti].querySelectorAll('tbody tr');"
                        + "  if (rows.length !== 1) errs.push('table ' + ti + ' swallowed trailing math, rows=' + rows.length);"
                        + "}"
                        + "const blocks = Array.from(log.querySelectorAll('.bot-math-block'));"
                        + "if (blocks.length !== 4) errs.push('expected 4 .bot-math-block, got ' + blocks.length);"
                        + "for (let bi = 0; bi < blocks.length; bi++) {"
                        + "  const bm = blocks[bi].querySelector('bot-math[data-display=\"true\"]');"
                        + "  if (!bm || !bm.querySelector('.katex')) errs.push('math block ' + bi + ' not hydrated');"
                        + "}"
                        + "const katexErrors = log.querySelectorAll('.katex-error');"
                        + "if (katexErrors.length > 0) errs.push('katex-error count=' + katexErrors.length);"
                        + "return { ok: errs.length === 0, diag: errs.join('; ') };");
        if (raw instanceof final Map<?, ?> map) {
            liveTableDomOk = Boolean.TRUE.equals(map.get("ok"));
            liveTableDiag = String.valueOf(map.get("diag"));
        } else {
            liveTableDomOk = false;
            liveTableDiag = "Unexpected JS inspection result: " + raw;
        }
    }

    private void verifyPrintRoomHtml() {

        final TeamApiClient.ApiResult res = TeamApiClient.fetchPrintRoomRaw(createdRoomId);
        if (res.statusCode() != 200) {
            printRoomHtmlOk = false;
            printRoomDiag = "HTTP " + res.statusCode();
            return;
        }
        final String html = res.body();
        final StringBuilder issues = new StringBuilder();
        checkContains(html, "<th>Car (Wheelbase)</th>", "missing th0", issues);
        checkContains(html, "<th align=\"right\">Max <code>|CTE|</code> (RMS)</th>", "missing aligned |CTE| header", issues);
        checkContains(html, "<th align=\"center\">Price ($/mo)</th>", "missing aligned currency header", issues);
        checkContains(html, "<th align=\"right\"><strong>$|e_y|$</strong></th>", "missing aligned math header", issues);
        checkContains(html, "<th align=\"left\">Wide Telemetry Notes</th>", "missing left-aligned header", issues);
        checkContains(html, "<td align=\"center\">$5/mo</td>", "missing $5/mo cell", issues);
        checkContains(html, "<td align=\"center\"><code>`a|b`</code></td>", "missing multi-backtick cell", issues);
        checkContains(html, "<td align=\"center\">e | f</td>", "missing unescaped pipe cell", issues);
        checkContains(html, "th[align=\"right\"]", "missing print_base.css align rules", issues);
        checkContains(html, "<p>$$|x| = 1$$</p>", "single-line display math missing after print table", issues);
        if (html.contains("<td>$$|x| = 1$$</td>") || html.contains("<td>\\[|z| = 3\\]</td>")) {
            issues.append("print table swallowed display math; ");
        }
        checkContains(html, "&lt;img src=x onerror=&quot;window.btMdTableXss=1&quot;&gt;&lt;script&gt;window.btMdTableXss=2&lt;/script&gt;",
                "XSS payload not properly HTML-escaped in print view", issues);
        if (html.contains("<script>window.btMdTableXss") || html.contains("<img src=x")) {
            issues.append("unescaped XSS tag leaked in print view; ");
        }
        printRoomHtmlOk = issues.isEmpty();
        printRoomDiag = issues.toString();
    }

    private static void checkContains(final String html, final String expected, final String label, final StringBuilder out) {

        if (!html.contains(expected)) {
            out.append(label).append("; ");
        }
    }

    private void ensureFullViewMode() {

        if (UiHelper.isPresentFast(MEETING_CHAT_LOG_TESTID) && UiHelper.isPresentFast(MEETING_VIEW_FULL_BUTTON)) {
            final String mode = UiHelper.findRaw(this, MEETING_CHAT_LOG_TESTID).getAttribute("data-view-mode");
            if ("subjects".equals(mode)) {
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
            UiHelper.clickVisible(this, generalLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Meeting Room to select #general",
                    () -> readHeaderText().contains("#general"));
            UiHelper.waitForIdle(this);
        }
    }

    private void cleanupCreatedRoom() {

        UiHelper.dismissOverlays(this);
        if (!createdRoomId.isBlank() && !archivedRoom) {
            try {
                archivedRoom = TeamApiClient.archiveRoomRaw(createdRoomId, "", "").is2xx();
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
        try {
            ensureGeneralSelected();
            if (!createdRoomId.isBlank()) {
                final String roomItemLoc = descriptor(MEETING_CHANNEL_BY_ID, createdRoomId);
                UiHelper.waitUntil(this, Duration.ofSeconds(6), "Archived MarkdownTables room to disappear",
                        () -> !UiHelper.isDisplayedFast(roomItemLoc));
            }
        } catch (final Exception ignored) {
            // Best-effort cleanup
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
}
