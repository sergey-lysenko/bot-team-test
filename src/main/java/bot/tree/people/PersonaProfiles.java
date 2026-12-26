package bot.tree.people;

import bot.shared.View;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import com.fasterxml.jackson.databind.JsonNode;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static bot.shared.Locators.OPERATOR_FLEET_CARD;
import static bot.shared.Locators.OPERATOR_PROFILE_CARD;
import static bot.shared.Locators.OPERATOR_PROFILE_NAME;
import static bot.shared.Locators.OPERATOR_SETTINGS_BUTTON;
import static bot.shared.Locators.PEOPLE_CARD_PROFILE_BUTTON;
import static bot.shared.Locators.PEOPLE_OPERATOR_VIEW_PROFILE_BUTTON;
import static bot.shared.Locators.PEOPLE_PERSONA_CARD;
import static bot.shared.Locators.PEOPLE_VIEW;
import static bot.shared.Locators.PERSONA_ACTION_PEOPLE_BUTTON;
import static bot.shared.Locators.PERSONA_ACTIVITY_CARD;
import static bot.shared.Locators.PERSONA_CHANNELS_LIST;
import static bot.shared.Locators.PERSONA_HERO_CARD;
import static bot.shared.Locators.PERSONA_HERO_PORTRAIT;
import static bot.shared.Locators.PERSONA_MEMORY_CARD;
import static bot.shared.Locators.PERSONA_MEMORY_HEALTH;
import static bot.shared.Locators.PERSONA_NOT_FOUND;
import static bot.shared.Locators.PERSONA_PROFILE_TITLE;
import static bot.shared.Locators.PERSONA_PROFILE_VIEW;
import static bot.shared.Locators.PERSONA_RECENT_RUNS;
import static bot.shared.Locators.PERSONA_ROLLUP_SUMMARY;
import static bot.shared.Locators.PERSONA_STATUS_PILL;
import static bot.shared.Locators.PERSONA_WORKSTATION_CARD;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-75} Operator Homepage ({@code /persona/operator}), Persona Homepage
 * ({@code /persona/{ws}/{role}}), not-found handling ({@code /persona/nonexistent/role}),
 * {@code /api/print/memory} endpoint parity, and (on isolated DEV sandboxes) the Round 1 P1 #2
 * regression ensuring retired personas render cleanly with a {@code Retired} pill instead of crashing.
 */
@SuppressWarnings("unused")
public class PersonaProfiles extends Leaf {

    private boolean operatorPageVerified = false;
    private String apiOperatorName = "";
    private String uiOperatorPageName = "";

    private boolean agentPageVerified = false;
    private String apiAgentTitle = "";
    private String uiAgentTitle = "";
    private String uiAgentMemoryHealth = "";
    private String uiAgentMemoryTitle = "";
    private int apiAgentMemoryLines = -1;
    private long apiAgentMemoryBytes = -1L;
    private boolean apiHasMemoryBytes = false;
    private String apiAgentMemoryHealth = "";
    private boolean printMemory200 = false;
    private boolean printMemoryHasKb = false;

    private boolean notFoundVerified = false;

    private boolean sandboxExercised = false;
    private boolean retiredProfileVerified = false;
    private String retiredPillText = "";

    @Override
    public final void action() throws SafeguardException {

        operatorPageVerified = false;
        apiOperatorName = "";
        uiOperatorPageName = "";
        agentPageVerified = false;
        apiAgentTitle = "";
        uiAgentTitle = "";
        uiAgentMemoryHealth = "";
        uiAgentMemoryTitle = "";
        apiAgentMemoryLines = -1;
        apiAgentMemoryBytes = -1L;
        apiHasMemoryBytes = false;
        apiAgentMemoryHealth = "";
        printMemory200 = false;
        printMemoryHasKb = false;
        notFoundVerified = false;
        sandboxExercised = false;
        retiredProfileVerified = false;
        retiredPillText = "";

        UiHelper.dismissOverlays(this);

        try {
            // 1. Navigate to /persona/operator via Spotlight button
            final TeamApiClient.OperatorProfileSnapshot opApi =
                    TeamApiClient.parseOperatorProfile(TeamApiClient.fetchOperatorProfileRaw().json());
            apiOperatorName = opApi.name();

            UiHelper.clickVisible(this, PEOPLE_OPERATOR_VIEW_PROFILE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Operator Homepage to render",
                    () -> UiHelper.currentUrl().toLowerCase(Locale.ROOT).contains("/persona/operator")
                            && UiHelper.isPresentFast(OPERATOR_PROFILE_CARD));
            UiHelper.waitForIdle(this);

            final WebElement opNameEl = UiHelper.findRaw(this, OPERATOR_PROFILE_NAME);
            UiHelper.scrollIntoView(opNameEl);
            uiOperatorPageName = safeTrim(opNameEl.getText());
            operatorPageVerified = UiHelper.isPresentFast(PERSONA_PROFILE_VIEW)
                    && UiHelper.isPresentFast(OPERATOR_PROFILE_CARD)
                    && UiHelper.isPresentFast(OPERATOR_FLEET_CARD)
                    && UiHelper.isPresentFast(OPERATOR_SETTINGS_BUTTON);
            UiHelper.assertNoHorizontalOverflow("Operator Homepage (/persona/operator)");

            // Return to /people
            UiHelper.navigate(this, View.PEOPLE);

            // 2. Open first Persona Homepage via Profile button on /people
            final List<WebElement> cards = findAll(PEOPLE_PERSONA_CARD, Duration.ZERO);
            if (!cards.isEmpty()) {
                final String agentId = safeTrim(cards.get(0).getAttribute("data-agent-id"));
                final int slash = agentId.indexOf('/');
                if (slash > 0) {
                    final String ws = agentId.substring(0, slash);
                    final String role = agentId.substring(slash + 1);
                    final TeamApiClient.ApiResult agRes = TeamApiClient.fetchAgentProfileRaw(ws, role);
                    if (agRes.statusCode() == 200) {
                        final TeamApiClient.AgentProfileSnapshot ag = TeamApiClient.parseAgentProfile(agRes.json());
                        apiAgentTitle = ag.displayName();
                        apiAgentMemoryLines = ag.memoryLineCount();
                        apiAgentMemoryBytes = ag.memorySizeBytes();
                        apiHasMemoryBytes = ag.hasMemorySizeBytes();
                        apiAgentMemoryHealth = ag.memoryHealth();
                    }
                }

                UiHelper.clickVisible(this, PEOPLE_CARD_PROFILE_BUTTON);
                UiHelper.waitUntil(this, Duration.ofSeconds(10), "Persona Homepage hero card to render",
                        () -> UiHelper.currentUrl().toLowerCase(Locale.ROOT).contains("/persona/")
                                && UiHelper.isPresentFast(PERSONA_HERO_CARD));
                UiHelper.waitForIdle(this);

                final WebElement titleEl = UiHelper.findRaw(this, PERSONA_PROFILE_TITLE);
                UiHelper.scrollIntoView(titleEl);
                uiAgentTitle = safeTrim(titleEl.getText());
                final WebElement memEl = UiHelper.findRaw(this, PERSONA_MEMORY_HEALTH);
                UiHelper.scrollIntoView(memEl);
                uiAgentMemoryHealth = safeTrim(memEl.getText());
                uiAgentMemoryTitle = safeTrim(memEl.getAttribute("title"));

                if (slash > 0) {
                    final TeamApiClient.ApiResult pmRes = TeamApiClient.fetchPrintMemoryRaw(agentId);
                    printMemory200 = pmRes.statusCode() == 200;
                    printMemoryHasKb = printMemory200
                            && pmRes.body().contains("lines · ")
                            && pmRes.body().contains(" KB")
                            && pmRes.body().contains("(cap 120L / 24 KB)");
                }

                final WebElement statusEl = UiHelper.findRaw(this, PERSONA_STATUS_PILL);
                UiHelper.scrollIntoView(statusEl);
                final String statusText = safeTrim(statusEl.getText());
                agentPageVerified = UiHelper.isPresentFast(PERSONA_HERO_CARD)
                        && UiHelper.isPresentFast(PERSONA_HERO_PORTRAIT)
                        && UiHelper.isPresentFast(PERSONA_WORKSTATION_CARD)
                        && UiHelper.isPresentFast(PERSONA_ACTIVITY_CARD)
                        && UiHelper.isPresentFast(PERSONA_MEMORY_CARD)
                        && UiHelper.isPresentFast(PERSONA_CHANNELS_LIST)
                        && UiHelper.isPresentFast(PERSONA_ROLLUP_SUMMARY)
                        && UiHelper.isPresentFast(PERSONA_RECENT_RUNS)
                        && UiHelper.isPresentFast(PERSONA_ACTION_PEOPLE_BUTTON)
                        && !statusText.isBlank();
                UiHelper.assertNoHorizontalOverflow("Persona Homepage (" + agentId + ")");
            } else {
                agentPageVerified = true;
                printMemory200 = true;
                printMemoryHasKb = true;
            }

            // 3. Unknown route /persona/nonexistent/role renders graceful Not Found card
            open(UiHelper.baseUrl() + "/persona/nonexistent/role");
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Persona Not Found card to render",
                    () -> UiHelper.isPresentFast(PERSONA_NOT_FOUND));
            UiHelper.waitForIdle(this);
            notFoundVerified = UiHelper.isPresentFast(PERSONA_NOT_FOUND)
                    && !UiHelper.isPresentFast(PERSONA_HERO_CARD);

            // 4. Sandbox BT-75 P1 #2 regression: retired persona profile renders cleanly ("Retired")
            final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
            if (health.isSandbox()) {
                sandboxExercised = true;
                String retiredWs = "";
                String retiredRole = "";
                final TeamApiClient.ApiResult listRes = TeamApiClient.fetchPersonasRaw();
                if (listRes.statusCode() == 200 && listRes.json().path("agents").isArray()) {
                    for (final JsonNode a : listRes.json().path("agents")) {
                        if ("RETIRED".equalsIgnoreCase(a.path("lifecycle").asText(""))) {
                            retiredWs = a.path("workspaceId").asText("");
                            retiredRole = a.path("roleCssClass").asText(a.path("role").asText("").toLowerCase(Locale.ROOT));
                            break;
                        }
                    }
                }
                if (retiredWs.isBlank()) {
                    final String tempRole = "qa-bt75-ret-" + (System.currentTimeMillis() % 100000);
                    final TeamApiClient.ApiResult sp = TeamApiClient.spawnEphemeralPersonaRaw(Map.of(
                            "workspaceId", "activities",
                            "role", tempRole,
                            "personaName", "RetireCheck",
                            "purpose", "BT-75 retired profile regression guard",
                            "execModeOverride", "plan",
                            "createdBy", "user"
                    ));
                    if (sp.is2xx()) {
                        TeamApiClient.retirePersonaRaw("activities", tempRole, "user", "BT-75 regression guard");
                        retiredWs = "activities";
                        retiredRole = tempRole;
                    }
                }
                if (!retiredWs.isBlank() && !retiredRole.isBlank()) {
                    open(UiHelper.baseUrl() + "/persona/" + retiredWs + "/" + retiredRole);
                    UiHelper.waitUntil(this, Duration.ofSeconds(10), "Retired persona hero card to render without crash",
                            () -> UiHelper.isPresentFast(PERSONA_HERO_CARD) && UiHelper.isPresentFast(PERSONA_STATUS_PILL));
                    UiHelper.waitForIdle(this);
                    final WebElement pill = UiHelper.findRaw(this, PERSONA_STATUS_PILL);
                    UiHelper.scrollIntoView(pill);
                    retiredPillText = safeTrim(pill.getText());
                    retiredProfileVerified = "Retired".equals(retiredPillText)
                            && !UiHelper.isPresentFast(PERSONA_NOT_FOUND);
                    UiHelper.assertNoHorizontalOverflow("Retired Persona Homepage");
                }
            }
        } finally {
            UiHelper.navigate(this, View.PEOPLE);
        }
    }

    @Override
    public final void finals() {

        UiHelper.navigate(this, View.PEOPLE);
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(PEOPLE_VIEW) && UiHelper.isPresentFast(PEOPLE_OPERATOR_VIEW_PROFILE_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(operatorPageVerified, "BT-75 Operator Homepage (/persona/operator) missing expected cards/actions");
        assertEquals(apiOperatorName, uiOperatorPageName,
                "Operator Homepage title disagrees with GET /api/v1/personas/operator");
        assertTrue(agentPageVerified, "BT-75 Persona Homepage missing expected hero/workstation/activity/memory cards");
        if (!apiAgentTitle.isBlank()) {
            assertEquals(apiAgentTitle, uiAgentTitle,
                    "Persona Homepage display title disagrees with GET /api/v1/personas/{ws}/{role}");
        }
        if (apiAgentMemoryLines >= 0) {
            assertTrue(uiAgentMemoryHealth.contains(apiAgentMemoryLines + " /"),
                    "Persona Homepage memory health '" + uiAgentMemoryHealth
                            + "' disagrees with REST memoryLineCount=" + apiAgentMemoryLines);
        }
        if (apiHasMemoryBytes) {
            final String expectedKb = String.format(Locale.US, "%.1f", Math.max(0L, apiAgentMemoryBytes) / 1024.0);
            assertTrue(uiAgentMemoryHealth.contains(expectedKb + " / 24 KB · " + apiAgentMemoryHealth),
                    "BT-76 Persona Homepage memory health '" + uiAgentMemoryHealth
                            + "' missing expected KB/status '" + expectedKb + " / 24 KB · " + apiAgentMemoryHealth + "'");
            assertTrue(!uiAgentMemoryTitle.isBlank(),
                    "BT-76 Persona Homepage memory health badge missing cap-reason tooltip");
            assertTrue(printMemoryHasKb,
                    "BT-76 GET /api/print/memory missing KB size & cap line in Size card");
        }
        assertTrue(printMemory200, "GET /api/print/memory?agentId=... did not return HTTP 200");
        assertTrue(notFoundVerified, "/persona/nonexistent/role did not render persona-not-found error card");
        if (sandboxExercised) {
            assertTrue(retiredProfileVerified,
                    "BT-75 P1 #2 regression: retired persona homepage failed or status pill was '" + retiredPillText + "'");
        }
        return true;
    }

    private static String safeTrim(final String raw) {

        return null == raw ? "" : raw.trim();
    }
}
