package bot.tree.people;

import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import com.fasterxml.jackson.databind.JsonNode;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static bot.shared.Locators.PEOPLE_CARD_CHAT_BUTTON;
import static bot.shared.Locators.PEOPLE_CARD_PROFILE_BUTTON;
import static bot.shared.Locators.PEOPLE_OPERATOR_SPOTLIGHT_CARD;
import static bot.shared.Locators.PEOPLE_OPERATOR_SPOTLIGHT_NAME;
import static bot.shared.Locators.PEOPLE_OPERATOR_VIEW_PROFILE_BUTTON;
import static bot.shared.Locators.PEOPLE_PERSONA_CARD;
import static bot.shared.Locators.PEOPLE_VIEW;
import static bot.shared.Locators.PEOPLE_WORKSPACE_GROUP;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of {@code BT-75} People Directory ({@code /people}):
 * reconciles Operator spotlight card, workspace groups, enabled persona cards, portrait decoding,
 * avatar REST {@code ETag}/{@code 304}/{@code nosniff} contracts, responsive zero-overflow layout,
 * and list formatting against {@code /api/v1/personas/operator} and {@code /api/v1/personas}.
 */
@SuppressWarnings("unused")
public class Directory extends Leaf {

    private boolean operatorApiOk = false;
    private String apiOperatorName = "";
    private String uiOperatorName = "";
    private boolean spotlightControlsPresent = false;
    private int apiEnabledAgentCount = 0;
    private int uiCardCount = 0;
    private boolean allApiAgentIdsRendered = false;
    private boolean workspaceGroupsPresent = false;
    private boolean portraitsDecodedCleanly = false;
    private String portraitDiagnostic = "";
    private boolean avatarEndpointsValid = false;
    private String avatarDiagnostic = "";
    private List<String> listFormattingViolations = List.of();

    @Override
    public final void action() throws SafeguardException {

        operatorApiOk = false;
        apiOperatorName = "";
        uiOperatorName = "";
        spotlightControlsPresent = false;
        apiEnabledAgentCount = 0;
        uiCardCount = 0;
        allApiAgentIdsRendered = false;
        workspaceGroupsPresent = false;
        portraitsDecodedCleanly = false;
        portraitDiagnostic = "";
        avatarEndpointsValid = false;
        avatarDiagnostic = "";
        listFormattingViolations = List.of();

        UiHelper.dismissOverlays(this);
        UiHelper.waitForIdle(this);

        // 1. Reconcile Operator spotlight against GET /api/v1/personas/operator
        final TeamApiClient.ApiResult opRes = TeamApiClient.fetchOperatorProfileRaw();
        TeamApiClient.OperatorProfileSnapshot opSnap = null;
        if (opRes.statusCode() == 200) {
            opSnap = TeamApiClient.parseOperatorProfile(opRes.json());
            operatorApiOk = !opSnap.name().isBlank();
            apiOperatorName = opSnap.name();
        }

        final WebElement opCard = UiHelper.findRaw(this, PEOPLE_OPERATOR_SPOTLIGHT_CARD);
        UiHelper.scrollIntoView(opCard);
        final WebElement opNameEl = UiHelper.findRaw(this, PEOPLE_OPERATOR_SPOTLIGHT_NAME);
        UiHelper.scrollIntoView(opNameEl);
        uiOperatorName = safeTrim(opNameEl.getText());
        spotlightControlsPresent = UiHelper.isPresentFast(PEOPLE_OPERATOR_VIEW_PROFILE_BUTTON);

        // 2. Reconcile workspace groups & persona cards against GET /api/v1/personas
        final Set<String> expectedIds = new LinkedHashSet<>();
        final TeamApiClient.ApiResult personasRes = TeamApiClient.fetchPersonasRaw();
        if (personasRes.statusCode() == 200 && personasRes.json().path("agents").isArray()) {
            for (final JsonNode ag : personasRes.json().path("agents")) {
                if (ag.path("enabled").asBoolean(false)) {
                    expectedIds.add(ag.path("id").asText("").toLowerCase(Locale.ROOT));
                }
            }
        }
        apiEnabledAgentCount = expectedIds.size();

        final List<WebElement> groups = findAll(PEOPLE_WORKSPACE_GROUP, Duration.ZERO);
        final List<WebElement> cards = findAll(PEOPLE_PERSONA_CARD, Duration.ZERO);
        final List<WebElement> profileBtns = findAll(PEOPLE_CARD_PROFILE_BUTTON, Duration.ZERO);
        final List<WebElement> chatBtns = findAll(PEOPLE_CARD_CHAT_BUTTON, Duration.ZERO);

        uiCardCount = cards.size();
        workspaceGroupsPresent = (apiEnabledAgentCount == 0) || (!groups.isEmpty()
                && profileBtns.size() == cards.size()
                && chatBtns.size() == cards.size());

        final Set<String> uiIds = new LinkedHashSet<>();
        final List<String> violations = new ArrayList<>();
        ListFormattingValidator.collectViolations("Operator spotlight", safeTrim(opCard.getText()), violations);
        for (final WebElement card : cards) {
            UiHelper.scrollIntoView(card);
            final String aid = safeTrim(card.getAttribute("data-agent-id")).toLowerCase(Locale.ROOT);
            if (!aid.isBlank()) {
                uiIds.add(aid);
            }
            ListFormattingValidator.collectViolations("People persona card", safeTrim(card.getText()), violations);
        }
        allApiAgentIdsRendered = uiIds.equals(expectedIds);
        listFormattingViolations = List.copyOf(violations);

        // 3. Verify every rendered .bt-portrait-img decodes cleanly (when portraits are configured)
        verifyPortraitsDecoded();

        // 4. Verify Avatar REST contract (ETag/304/nosniff when portrait active, or 404 when monogram)
        verifyAvatarEndpoints(opSnap, expectedIds);

        UiHelper.assertNoHorizontalOverflow("People Directory");
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(PEOPLE_VIEW) && UiHelper.isPresentFast(PEOPLE_OPERATOR_SPOTLIGHT_CARD);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(operatorApiOk, "GET /api/v1/personas/operator did not return a valid Operator profile");
        assertEquals(apiOperatorName, uiOperatorName,
                "Operator spotlight name disagrees with GET /api/v1/personas/operator");
        assertTrue(spotlightControlsPresent, "Operator spotlight missing View Profile button");
        assertEquals(apiEnabledAgentCount, uiCardCount,
                "People Directory card count disagrees with enabled agents in GET /api/v1/personas");
        assertTrue(allApiAgentIdsRendered,
                "People Directory rendered data-agent-id set disagrees with enabled agents in GET /api/v1/personas");
        assertTrue(workspaceGroupsPresent,
                "People Directory missing workspace groups or card Profile/Chat buttons");
        assertTrue(portraitsDecodedCleanly,
                "BT-75 portrait image decode check failed: " + portraitDiagnostic);
        assertTrue(avatarEndpointsValid,
                "BT-75 avatar REST endpoint contract failed: " + avatarDiagnostic);
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("People Directory", listFormattingViolations));
        return true;
    }

    private void verifyPortraitsDecoded() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            portraitsDecodedCleanly = true;
            return;
        }
        // Trigger eager loading for any lazy-loaded portrait images on /people so decode check is deterministic
        js.executeScript(
                "document.querySelectorAll('.bt-portrait-img').forEach(img => { img.loading = 'eager'; });");
        UiHelper.waitUntil(this, Duration.ofSeconds(10), "People portrait images to finish loading", () -> {
            final Object done = js.executeScript(
                    "const imgs = Array.from(document.querySelectorAll('.bt-portrait-img'));"
                            + "return imgs.every(i => i.complete);");
            return Boolean.TRUE.equals(done);
        });
        final Object raw = js.executeScript(
                "const imgs = Array.from(document.querySelectorAll('.bt-portrait-img'));"
                        + "const broken = imgs.filter(i => !i.complete || i.naturalWidth <= 0).map(i => i.getAttribute('src') || '(no-src)');"
                        + "return broken;");
        if (raw instanceof final List<?> broken && !broken.isEmpty()) {
            portraitsDecodedCleanly = false;
            portraitDiagnostic = "broken portraits=" + broken;
        } else {
            portraitsDecodedCleanly = true;
        }
    }

    private void verifyAvatarEndpoints(
            final TeamApiClient.OperatorProfileSnapshot opSnap,
            final Set<String> enabledAgentIds) {

        final List<String> problems = new ArrayList<>();
        if (null != opSnap) {
            final TeamApiClient.BinaryApiResult thumb = TeamApiClient.fetchOperatorAvatarRaw("thumb", null);
            if (opSnap.avatar().hasAvatar()) {
                verifyActiveAvatarResponse("operator/thumb", thumb, true, problems);
                final String etag = thumb.headerFirst("ETag");
                if (!etag.isBlank()) {
                    final TeamApiClient.BinaryApiResult notMod = TeamApiClient.fetchOperatorAvatarRaw("thumb", etag);
                    if (notMod.statusCode() != 304) {
                        problems.add("operator/thumb If-None-Match expected 304, got " + notMod.statusCode());
                    }
                }
            } else if (thumb.statusCode() != 404) {
                problems.add("operator/thumb without avatar expected 404, got " + thumb.statusCode());
            }
        }

        if (!enabledAgentIds.isEmpty()) {
            final String firstId = enabledAgentIds.iterator().next();
            final int slash = firstId.indexOf('/');
            if (slash > 0) {
                final String ws = firstId.substring(0, slash);
                final String role = firstId.substring(slash + 1);
                final TeamApiClient.ApiResult profRes = TeamApiClient.fetchAgentProfileRaw(ws, role);
                if (profRes.statusCode() != 200) {
                    problems.add("GET /api/v1/personas/" + firstId + " expected 200, got " + profRes.statusCode());
                } else {
                    final TeamApiClient.AgentProfileSnapshot ag = TeamApiClient.parseAgentProfile(profRes.json());
                    final TeamApiClient.BinaryApiResult thumb = TeamApiClient.fetchAgentAvatarRaw(ws, role, "thumb", null);
                    if (ag.avatar().hasAvatar()) {
                        verifyActiveAvatarResponse(firstId + "/thumb", thumb, true, problems);
                    } else if (thumb.statusCode() != 404) {
                        problems.add(firstId + "/thumb without avatar expected 404, got " + thumb.statusCode());
                    }
                }
            }
        }
        avatarDiagnostic = String.join("; ", problems);
        avatarEndpointsValid = problems.isEmpty();
    }

    private static void verifyActiveAvatarResponse(
            final String label,
            final TeamApiClient.BinaryApiResult res,
            final boolean isThumb,
            final List<String> problems) {

        if (res.statusCode() != 200 || res.body().length < 100) {
            problems.add(label + " expected 200 with image bytes, got HTTP " + res.statusCode() + " len=" + res.body().length);
            return;
        }
        final String ct = res.headerFirst("Content-Type").toLowerCase(Locale.ROOT);
        if (isThumb && !ct.startsWith("image/jpeg")) {
            problems.add(label + " expected image/jpeg, got " + ct);
        }
        final String nosniff = res.headerFirst("X-Content-Type-Options").toLowerCase(Locale.ROOT);
        if (!"nosniff".equals(nosniff)) {
            problems.add(label + " missing X-Content-Type-Options: nosniff (got '" + nosniff + "')");
        }
        if (res.headerFirst("ETag").isBlank()) {
            problems.add(label + " missing ETag header");
        }
    }

    private static String safeTrim(final String raw) {

        return null == raw ? "" : raw.trim();
    }
}
