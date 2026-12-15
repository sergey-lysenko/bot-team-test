package bot.tree.teamAdmin;

import bot.shared.util.ListFormattingValidator;
import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import com.fasterxml.jackson.databind.JsonNode;
import org.openqa.selenium.WebElement;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static bot.shared.Locators.AGENTS_GRID;
import static bot.shared.Locators.TEAM_FED_CLEAR_FAILED_BUTTON;
import static bot.shared.Locators.TEAM_FED_DELIVERED_PILL;
import static bot.shared.Locators.TEAM_FED_DRAIN_BUTTON;
import static bot.shared.Locators.TEAM_FED_FAILED_PILL;
import static bot.shared.Locators.TEAM_FED_OPS_GRIDS;
import static bot.shared.Locators.TEAM_FED_OPS_SECTION;
import static bot.shared.Locators.TEAM_FED_OUTBOX_ITEM_RETRY_BUTTON;
import static bot.shared.Locators.TEAM_FED_OUTBOX_LIST;
import static bot.shared.Locators.TEAM_FED_OUTBOX_ROW;
import static bot.shared.Locators.TEAM_FED_PEERS_COUNT_PILL;
import static bot.shared.Locators.TEAM_FED_PEERS_EMPTY;
import static bot.shared.Locators.TEAM_FED_PEERS_LIST;
import static bot.shared.Locators.TEAM_FED_PEER_CARD;
import static bot.shared.Locators.TEAM_FED_PEER_STATUS_CHIP;
import static bot.shared.Locators.TEAM_FED_PENDING_PILL;
import static bot.shared.Locators.TEAM_FED_RETRY_FAILED_BUTTON;
import static bot.shared.Locators.TEAM_FED_TEST_ALL_BUTTON;
import static bot.shared.Locators.TEAM_FED_TEST_PEER_BUTTON;
import static bot.shared.Locators.WORKSPACES_GRID;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-30} Federation Peers &amp; Outbox Ops Panel on {@code /team},
 * strictly read-only against {@code GET /api/v1/federation/peers}, {@code /outbox},
 * {@code /bridges}, unsigned {@code /ping} ({@code 401}), and zero-secret
 * {@code GET /api/v1/diagnostics/status}, plus sandbox privacy-wall negative contracts.
 */
@SuppressWarnings("unused")
public class FederationOps extends Leaf {

    private static final int MAX_VISIBLE_OUTBOX_ROWS = 10;

    private boolean featurePresent = false;
    private boolean diagnosticsContractOk = false;
    private boolean unsignedPingRejected401 = false;
    private boolean cardLayoutPreservesGrids = false;
    private int apiPeerCount = 0;
    private long apiPending = 0L;
    private long apiFailed = 0L;
    private long apiDelivered = 0L;
    private String uiPeersPill = "";
    private String uiPendingPill = "";
    private String uiFailedPill = "";
    private String uiDeliveredPill = "";
    private boolean actionButtonsParityOk = false;
    private boolean peerListParityOk = false;
    private boolean outboxRowsParityOk = false;
    private boolean sandboxPrivacyWallVerified = true;
    private List<String> listFormattingViolations = List.of();

    public static String expectedPeersPillText(final int count) {

        return count + " peer" + (count == 1 ? "" : "s");
    }

    @Override
    public final void action() throws SafeguardException {

        featurePresent = false;
        diagnosticsContractOk = false;
        unsignedPingRejected401 = false;
        cardLayoutPreservesGrids = false;
        apiPeerCount = 0;
        apiPending = 0L;
        apiFailed = 0L;
        apiDelivered = 0L;
        uiPeersPill = "";
        uiPendingPill = "";
        uiFailedPill = "";
        uiDeliveredPill = "";
        actionButtonsParityOk = false;
        peerListParityOk = false;
        outboxRowsParityOk = false;
        sandboxPrivacyWallVerified = true;
        listFormattingViolations = List.of();

        UiHelper.dismissOverlays(this);

        final TeamApiClient.ApiResult peersRes = TeamApiClient.fetchFederationPeersRaw();
        if (!peersRes.is2xx() || !UiHelper.isPresentFast(TEAM_FED_OPS_SECTION)) {
            // Backward-compatible graceful pass against pre-BT-30 instances
            return;
        }
        featurePresent = true;

        // 1. Verify zero-secret diagnostic bundle contract & unsigned HMAC ping gate
        final TeamApiClient.ApiResult diagRes = TeamApiClient.fetchDiagnosticsStatusRaw();
        final JsonNode diagJson = diagRes.json();
        final List<String> forbiddenDiagKeys = TeamApiClient.findForbiddenDiagnosticKeys(diagJson);
        diagnosticsContractOk = diagRes.statusCode() == 200
                && "bot-team-diagnostics-v1".equals(diagJson.path("schema").asText(""))
                && diagJson.path("health").isObject()
                && diagJson.path("configStatus").isObject()
                && forbiddenDiagKeys.isEmpty();

        unsignedPingRejected401 = TeamApiClient.fetchFederationPingUnsignedRaw().statusCode() == 401;

        // 2. Reconcile REST /peers + /outbox against /team Federation Ops card section
        final TeamApiClient.ApiResult outboxRes = TeamApiClient.fetchFederationOutboxRaw();
        assertTrue(outboxRes.is2xx(),
                "GET /api/v1/federation/outbox failed: HTTP " + outboxRes.statusCode());
        final JsonNode peersArr = peersRes.json().path("peers");
        apiPeerCount = peersArr.isArray() ? peersArr.size() : peersRes.json().path("count").asInt(0);
        final JsonNode summary = outboxRes.json().path("summary");
        apiPending = summary.path("pending").asLong(0L);
        apiFailed = summary.path("failed").asLong(0L);
        apiDelivered = summary.path("delivered").asLong(0L);

        final WebElement section = UiHelper.findRaw(this, TEAM_FED_OPS_SECTION);
        UiHelper.scrollIntoView(section);
        UiHelper.waitForIdle(this);

        cardLayoutPreservesGrids = findAll(TEAM_FED_OPS_GRIDS, Duration.ZERO).isEmpty();

        uiPeersPill = readTextScrolled(TEAM_FED_PEERS_COUNT_PILL);
        uiPendingPill = readTextScrolled(TEAM_FED_PENDING_PILL);
        uiFailedPill = readTextScrolled(TEAM_FED_FAILED_PILL);
        uiDeliveredPill = readTextScrolled(TEAM_FED_DELIVERED_PILL);

        final boolean testAllEnabled = isVaadinButtonEnabled(TEAM_FED_TEST_ALL_BUTTON);
        final boolean drainEnabled = isVaadinButtonEnabled(TEAM_FED_DRAIN_BUTTON);
        final boolean retryEnabled = isVaadinButtonEnabled(TEAM_FED_RETRY_FAILED_BUTTON);
        final boolean clearEnabled = isVaadinButtonEnabled(TEAM_FED_CLEAR_FAILED_BUTTON);
        actionButtonsParityOk = (testAllEnabled == (apiPeerCount > 0))
                && (drainEnabled == (apiPending > 0L))
                && (retryEnabled == (apiFailed > 0L))
                && (clearEnabled == (apiFailed > 0L));

        final List<String> violations = new ArrayList<>();
        if (apiPeerCount == 0) {
            peerListParityOk = UiHelper.isPresentFast(TEAM_FED_PEERS_LIST)
                    && UiHelper.isPresentFast(TEAM_FED_PEERS_EMPTY)
                    && findAll(TEAM_FED_PEER_CARD, Duration.ZERO).isEmpty();
        } else {
            final List<WebElement> cards = findAll(TEAM_FED_PEER_CARD, Duration.ZERO);
            final List<WebElement> chips = findAll(TEAM_FED_PEER_STATUS_CHIP, Duration.ZERO);
            final List<WebElement> testBtns = findAll(TEAM_FED_TEST_PEER_BUTTON, Duration.ZERO);
            boolean cardsValid = cards.size() == apiPeerCount
                    && chips.size() == apiPeerCount
                    && testBtns.size() == apiPeerCount;
            for (final WebElement card : cards) {
                UiHelper.scrollIntoView(card);
                final String pid = card.getAttribute("data-peer-id");
                if (null == pid || pid.isBlank()) {
                    cardsValid = false;
                }
                ListFormattingValidator.collectViolations("Federation peer card", card.getText().trim(), violations);
            }
            peerListParityOk = cardsValid;
        }

        final long activeCount = apiPending + apiFailed;
        if (activeCount == 0L) {
            final boolean listHidden = !UiHelper.isDisplayedFast(TEAM_FED_OUTBOX_LIST);
            outboxRowsParityOk = listHidden;
        } else {
            final int expectedVisible = (int) Math.min(MAX_VISIBLE_OUTBOX_ROWS, activeCount);
            final List<WebElement> rows = findAll(TEAM_FED_OUTBOX_ROW, Duration.ZERO);
            final List<WebElement> retryBtns = findAll(TEAM_FED_OUTBOX_ITEM_RETRY_BUTTON, Duration.ZERO);
            outboxRowsParityOk = rows.size() == expectedVisible && retryBtns.size() == expectedVisible;
            for (final WebElement row : rows) {
                UiHelper.scrollIntoView(row);
                ListFormattingValidator.collectViolations("Federation outbox row", row.getText().trim(), violations);
            }
        }
        listFormattingViolations = List.copyOf(violations);

        UiHelper.assertNoHorizontalOverflow("Team Admin Federation Ops panel");

        // 3. Sandbox-only negative privacy-wall contract (non-mutating 400 rejections)
        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        if (health.isSandbox()) {
            final TeamApiClient.ApiResult generalBridge = TeamApiClient.bindFederationBridgeRaw(
                    "general", "nonexistent-peer", "privacy-probe");
            final TeamApiClient.ApiResult unknownPeer = TeamApiClient.bindFederationBridgeRaw(
                    "nonexistent-room-qa", "nonexistent-peer", "privacy-probe");
            sandboxPrivacyWallVerified = generalBridge.statusCode() == 400
                    && generalBridge.body().toLowerCase().contains("general")
                    && unknownPeer.statusCode() == 400;
        }
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(WORKSPACES_GRID) && UiHelper.isPresentFast(AGENTS_GRID);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        if (!featurePresent) {
            return true;
        }
        assertTrue(diagnosticsContractOk,
                "GET /api/v1/diagnostics/status failed schema or zero-secret forbidden-key contract");
        assertTrue(unsignedPingRejected401,
                "Unsigned GET /api/v1/federation/ping must be rejected with HTTP 401");
        assertTrue(cardLayoutPreservesGrids,
                "Federation Ops section must remain card-based (0 nested vaadin-grid elements)");
        assertEquals(expectedPeersPillText(apiPeerCount), uiPeersPill,
                "Federation peers count pill disagrees with GET /api/v1/federation/peers");
        assertEquals("Pending: " + apiPending, uiPendingPill,
                "Federation Pending pill disagrees with GET /api/v1/federation/outbox summary");
        assertEquals("Failed: " + apiFailed, uiFailedPill,
                "Federation Failed pill disagrees with GET /api/v1/federation/outbox summary");
        assertEquals("Delivered: " + apiDelivered, uiDeliveredPill,
                "Federation Delivered pill disagrees with GET /api/v1/federation/outbox summary");
        assertTrue(actionButtonsParityOk,
                "Federation Ops header buttons enabled/disabled state disagrees with peers/outbox counts");
        assertTrue(peerListParityOk,
                "Federation peers card list or empty-state notice disagrees with /api/v1/federation/peers");
        assertTrue(outboxRowsParityOk,
                "Federation outbox queue visibility/row count disagrees with /api/v1/federation/outbox");
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("Team Admin Federation Ops", listFormattingViolations));
        assertTrue(sandboxPrivacyWallVerified,
                "Federation bridge privacy wall did not reject #general / unknown peer with HTTP 400");
        return true;
    }

    private String readTextScrolled(final String locator) {

        final WebElement el = UiHelper.findRaw(this, locator);
        UiHelper.scrollIntoView(el);
        return el.getText().trim();
    }

    private boolean isVaadinButtonEnabled(final String locator) {

        if (!UiHelper.isPresentFast(locator)) {
            return false;
        }
        final WebElement btn = UiHelper.findRaw(this, locator);
        UiHelper.scrollIntoView(btn);
        return null == btn.getAttribute("disabled");
    }
}
