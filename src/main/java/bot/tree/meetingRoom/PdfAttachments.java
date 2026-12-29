package bot.tree.meetingRoom;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static bot.shared.Locators.IMAGE_LIGHTBOX;
import static bot.shared.Locators.IMAGE_LIGHTBOX_CLOSE_BUTTON;
import static bot.shared.Locators.MARKDOWN_LIGHTBOX;
import static bot.shared.Locators.MARKDOWN_LIGHTBOX_CLOSE_BUTTON;
import static bot.shared.Locators.MARKDOWN_LIGHTBOX_CODE;
import static bot.shared.Locators.MARKDOWN_LIGHTBOX_COPY_BUTTON;
import static bot.shared.Locators.MARKDOWN_LIGHTBOX_DOWNLOAD_LINK;
import static bot.shared.Locators.MARKDOWN_LIGHTBOX_META;
import static bot.shared.Locators.MEETING_ATTACH_BUTTON;
import static bot.shared.Locators.MEETING_ATTACH_CHIP;
import static bot.shared.Locators.MEETING_ATTACH_FILE_INPUT;
import static bot.shared.Locators.MEETING_ATTACH_IMAGE_THUMB;
import static bot.shared.Locators.MEETING_ATTACH_MD_BADGE;
import static bot.shared.Locators.MEETING_ATTACH_PDF_BADGE;
import static bot.shared.Locators.MEETING_ATTACH_ZIP_BADGE;
import static bot.shared.Locators.MEETING_CHANNEL_BY_ID;
import static bot.shared.Locators.MEETING_CHAT_ATTACHMENT_IMAGE;
import static bot.shared.Locators.MEETING_CHAT_ATTACHMENT_LINK;
import static bot.shared.Locators.MEETING_COMPOSER_INPUT;
import static bot.shared.Locators.MEETING_HEADER;
import static bot.shared.Locators.MEETING_ROSTER_SELECTED;
import static bot.shared.Locators.MEETING_SELECT_NONE_BUTTON;
import static bot.shared.Locators.MEETING_SEND_BUTTON;
import static bot.shared.Locators.PDF_LIGHTBOX;
import static bot.shared.Locators.PDF_LIGHTBOX_CLOSE_BUTTON;
import static bot.shared.Locators.PDF_LIGHTBOX_DOWNLOAD_LINK;
import static bot.shared.Locators.PDF_LIGHTBOX_IFRAME;
import static bot.shared.Locators.PDF_LIGHTBOX_OPEN_LINK;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-36} PDF &amp; mixed image attachments, {@code BT-80} ZIP archive attachments, and
 * {@code BT-83} Markdown ({@code .md}) attachments in Meeting Room: checks attach controls read-only
 * everywhere, and — on isolated DEV sandboxes ({@code isSandbox()}) — creates a temporary scoped channel,
 * attaches a structurally valid 1-page PDF, a PNG, a multi-entry ZIP, and a UTF-8 Markdown file with XSS
 * sentinel via file picker, verifies cross-channel room-switch pending-attachment isolation (no leak into
 * {@code #general}, full restore of all 4 chips on return), sends a zero-wake message, verifies rendered
 * Markdown pills (no broken {@code <img>} for PDF, ZIP, or MD, valid {@code <img>} for PNG), verifies
 * clicking the rendered ZIP pill triggers direct download without opening a lightbox or hijacking Vaadin
 * Router, opens and closes {@code markdown-lightbox} (zero-XSS), {@code pdf-lightbox}, and
 * {@code image-lightbox}, and verifies standalone Print View HTML parity for PDF, ZIP, Markdown, and PNG.
 */
@SuppressWarnings("unused")
public class PdfAttachments extends Leaf {

    private static final byte[] VALID_PDF = bot.tree.workspace.PdfAttachments.buildValidPdf(
            "QA BT-36 Meeting Room PDF Verification");
    private static final byte[] VALID_ZIP = bot.tree.workspace.PdfAttachments.buildValidZip(Map.of(
            "README.md", "# QA BT-80 Meeting Room ZIP Verification\n".getBytes(StandardCharsets.UTF_8),
            "logs/room.log", "INFO room bundle ok\n".getBytes(StandardCharsets.UTF_8)));
    private static final byte[] VALID_MARKDOWN = bot.tree.workspace.PdfAttachments.VALID_MARKDOWN;
    private static final byte[] VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4, (byte) 0x89,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x44, 0x41, 0x54,
            0x78, (byte) 0x9C, 0x63, 0x60, 0x00, 0x00, 0x00, 0x02, 0x00, 0x01,
            0x48, (byte) 0xAF, (byte) 0xA4, 0x71,
            0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE, 0x42, 0x60, (byte) 0x82
    };

    private boolean attachControlsPresent = false;
    private boolean fileInputAcceptsPdf = false;
    private boolean fileInputAcceptsZip = false;
    private boolean fileInputAcceptsMd = false;

    private boolean sandboxExercised = false;
    private boolean trayBadgesVerified = false;
    private boolean roomSwitchIsolationVerified = false;
    private boolean renderedAttachmentsVerified = false;
    private boolean zipLinkDownloadVerified = false;
    private boolean mdLightboxVerified = false;
    private boolean pdfLightboxVerified = false;
    private boolean imageLightboxVerified = false;
    private boolean printViewVerified = false;
    private boolean zeroAgentsWoken = false;

    private String createdRoomId = "";
    private boolean archivedRoom = false;
    private final List<String> attachmentIdsToClean = new ArrayList<>();
    private Path tempPdfFile = null;
    private Path tempPngFile = null;
    private Path tempZipFile = null;
    private Path tempMdFile = null;

    @Override
    public final void action() throws SafeguardException {

        attachControlsPresent = false;
        fileInputAcceptsPdf = false;
        fileInputAcceptsZip = false;
        fileInputAcceptsMd = false;
        sandboxExercised = false;
        trayBadgesVerified = false;
        roomSwitchIsolationVerified = false;
        renderedAttachmentsVerified = false;
        zipLinkDownloadVerified = false;
        mdLightboxVerified = false;
        pdfLightboxVerified = false;
        imageLightboxVerified = false;
        printViewVerified = false;
        zeroAgentsWoken = false;
        createdRoomId = "";
        archivedRoom = false;
        attachmentIdsToClean.clear();
        tempPdfFile = null;
        tempPngFile = null;
        tempZipFile = null;
        tempMdFile = null;

        UiHelper.dismissOverlays(this);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room attach controls to initialize",
                () -> UiHelper.isDisplayedFast(MEETING_ATTACH_BUTTON) && UiHelper.isPresentFast(MEETING_ATTACH_FILE_INPUT));

        attachControlsPresent = UiHelper.isDisplayedFast(MEETING_ATTACH_BUTTON)
                && UiHelper.isPresentFast(MEETING_ATTACH_FILE_INPUT);
        final String accept = UiHelper.findRaw(this, MEETING_ATTACH_FILE_INPUT).getAttribute("accept");
        final String acceptLower = null == accept ? "" : accept.toLowerCase(Locale.ROOT);
        fileInputAcceptsPdf = acceptLower.contains("application/pdf") && acceptLower.contains(".pdf");
        fileInputAcceptsZip = acceptLower.contains("application/zip") && acceptLower.contains(".zip");
        fileInputAcceptsMd = acceptLower.contains("text/markdown")
                && acceptLower.contains(".md")
                && acceptLower.contains(".markdown");

        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        if (!health.isSandbox()) {
            return;
        }
        final List<String> allAgentIds = TeamApiClient.fetchWorkspaces().stream()
                .flatMap(w -> w.agents().stream())
                .map(TeamApiClient.AgentSummary::id)
                .toList();
        if (allAgentIds.size() < 2) {
            return;
        }
        sandboxExercised = true;

        try {
            // 1. Create isolated scoped channel and switch to it
            final String slug = "qa-bt36-" + (System.currentTimeMillis() % 100000);
            final TeamApiClient.ApiResult createRes = TeamApiClient.createOrFindRoomRaw(
                    slug, "QA BT-36/BT-80 Attachments", "BT-36 PDF/PNG & BT-80 ZIP verification",
                    List.of(allAgentIds.get(0), allAgentIds.get(1)), "user", 1);
            assertTrue(createRes.is2xx(),
                    "Failed to create scoped channel for BT-36/BT-80: HTTP " + createRes.statusCode() + " " + createRes.body());
            createdRoomId = TeamApiClient.parseRoomSummary(createRes.json().path("room")).id();

            final String roomLoc = descriptor(MEETING_CHANNEL_BY_ID, createdRoomId);
            final String generalLoc = descriptor(MEETING_CHANNEL_BY_ID, "general");
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "BT-36/BT-80 scoped channel to appear via @Push",
                    () -> UiHelper.isDisplayedFast(roomLoc));
            UiHelper.clickVisible(this, roomLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room header to switch to BT-36/BT-80 scoped channel",
                    () -> find(MEETING_HEADER).getText().contains("#" + createdRoomId));
            UiHelper.waitForIdle(this);

            // 2. Attach PDF, PNG, ZIP, and Markdown via Meeting Room file input
            tempPdfFile = writeTempFile("qa-room-spec-", ".pdf", VALID_PDF);
            tempPngFile = writeTempFile("qa-room-shot-", ".png", VALID_PNG);
            tempZipFile = writeTempFile("qa-room-bundle-", ".zip", VALID_ZIP);
            tempMdFile = writeTempFile("qa-room-notes-", ".md", VALID_MARKDOWN);

            UiHelper.findRaw(this, MEETING_ATTACH_FILE_INPUT).sendKeys(tempPdfFile.toAbsolutePath().toString());
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Meeting Room PDF badge chip to appear",
                    () -> UiHelper.isDisplayedFast(MEETING_ATTACH_PDF_BADGE));

            UiHelper.findRaw(this, MEETING_ATTACH_FILE_INPUT).sendKeys(tempPngFile.toAbsolutePath().toString());
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Meeting Room PNG thumbnail chip to appear",
                    () -> UiHelper.isDisplayedFast(MEETING_ATTACH_IMAGE_THUMB)
                            && findAll(MEETING_ATTACH_CHIP, Duration.ZERO).size() == 2);

            UiHelper.findRaw(this, MEETING_ATTACH_FILE_INPUT).sendKeys(tempZipFile.toAbsolutePath().toString());
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Meeting Room ZIP badge chip to appear",
                    () -> UiHelper.isDisplayedFast(MEETING_ATTACH_ZIP_BADGE)
                            && findAll(MEETING_ATTACH_CHIP, Duration.ZERO).size() == 3);

            UiHelper.findRaw(this, MEETING_ATTACH_FILE_INPUT).sendKeys(tempMdFile.toAbsolutePath().toString());
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Meeting Room MD badge chip to appear",
                    () -> UiHelper.isDisplayedFast(MEETING_ATTACH_MD_BADGE)
                            && findAll(MEETING_ATTACH_CHIP, Duration.ZERO).size() == 4);

            final String pdfUrl = attrOrEmpty(UiHelper.findRaw(this, MEETING_ATTACH_PDF_BADGE), "data-pdf-url");
            final String pngSrc = attrOrEmpty(UiHelper.findRaw(this, MEETING_ATTACH_IMAGE_THUMB), "src");
            final String zipUrl = attrOrEmpty(UiHelper.findRaw(this, MEETING_ATTACH_ZIP_BADGE), "data-zip-url");
            final String zipName = attrOrEmpty(UiHelper.findRaw(this, MEETING_ATTACH_ZIP_BADGE), "data-zip-name");
            final String mdUrl = attrOrEmpty(UiHelper.findRaw(this, MEETING_ATTACH_MD_BADGE), "data-md-url");
            final String pdfId = extractUuid(pdfUrl);
            final String pngId = extractUuid(pngSrc);
            final String zipId = extractUuid(zipUrl);
            final String mdId = extractUuid(mdUrl);
            if (!pdfId.isBlank()) {
                attachmentIdsToClean.add(pdfId);
            }
            if (!pngId.isBlank()) {
                attachmentIdsToClean.add(pngId);
            }
            if (!zipId.isBlank()) {
                attachmentIdsToClean.add(zipId);
            }
            if (!mdId.isBlank()) {
                attachmentIdsToClean.add(mdId);
            }
            final String pngPath = "/api/v1/attachments/" + pngId;
            trayBadgesVerified = !pdfId.isBlank() && !pngId.isBlank() && !zipId.isBlank() && !mdId.isBlank()
                    && "ZIP".equalsIgnoreCase(UiHelper.findRaw(this, MEETING_ATTACH_ZIP_BADGE).getText().trim())
                    && "MD".equalsIgnoreCase(UiHelper.findRaw(this, MEETING_ATTACH_MD_BADGE).getText().trim())
                    && findAll(MEETING_ATTACH_CHIP, Duration.ZERO).size() == 4;

            // 3. Cross-channel room-switch isolation: switching to #general clears tray; returning restores all 4 chips
            UiHelper.clickVisible(this, generalLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Switch to #general to clear pending attachment tray",
                    () -> find(MEETING_HEADER).getText().contains("#general")
                            && findAll(MEETING_ATTACH_CHIP, Duration.ZERO).isEmpty());
            final boolean leakedIntoGeneral = !findAll(MEETING_ATTACH_CHIP, Duration.ZERO).isEmpty()
                    || UiHelper.isDisplayedFast(MEETING_ATTACH_PDF_BADGE)
                    || UiHelper.isDisplayedFast(MEETING_ATTACH_ZIP_BADGE)
                    || UiHelper.isDisplayedFast(MEETING_ATTACH_MD_BADGE);

            UiHelper.clickVisible(this, roomLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Switch back to BT-36/BT-80/BT-83 room to restore pending attachments",
                    () -> find(MEETING_HEADER).getText().contains("#" + createdRoomId)
                            && UiHelper.isDisplayedFast(MEETING_ATTACH_PDF_BADGE)
                            && UiHelper.isDisplayedFast(MEETING_ATTACH_ZIP_BADGE)
                            && UiHelper.isDisplayedFast(MEETING_ATTACH_MD_BADGE)
                            && findAll(MEETING_ATTACH_CHIP, Duration.ZERO).size() == 4);
            roomSwitchIsolationVerified = !leakedIntoGeneral
                    && findAll(MEETING_ATTACH_CHIP, Duration.ZERO).size() == 4;

            // 4. Post message with zero selected targets (zero agent wake / zero LLM runs)
            if (!findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).isEmpty()
                    && UiHelper.isDisplayedFast(MEETING_SELECT_NONE_BUTTON)) {
                UiHelper.clickVisible(this, MEETING_SELECT_NONE_BUTTON);
                UiHelper.waitUntil(this, Duration.ofSeconds(5), "Selected targets to clear",
                        () -> findAll(MEETING_ROSTER_SELECTED, Duration.ZERO).isEmpty());
            }
            final WebElement composer = find(MEETING_COMPOSER_INPUT);
            UiHelper.clickElement(this, composer);
            UiHelper.clearInput(this, composer);
            composer.sendKeys("QA BT-36/BT-80/BT-83 PDF, PNG, ZIP and Markdown verification", Keys.TAB);
            UiHelper.waitForIdle(this);
            UiHelper.clickVisible(this, MEETING_SEND_BUTTON);

            final String pdfLinkLoc = descriptor(MEETING_CHAT_ATTACHMENT_LINK, pdfUrl);
            final String pdfBrokenImgLoc = descriptor(MEETING_CHAT_ATTACHMENT_IMAGE, pdfUrl);
            final String zipLinkLoc = descriptor(MEETING_CHAT_ATTACHMENT_LINK, zipUrl);
            final String zipBrokenImgLoc = descriptor(MEETING_CHAT_ATTACHMENT_IMAGE, zipUrl);
            final String mdLinkLoc = descriptor(MEETING_CHAT_ATTACHMENT_LINK, mdUrl);
            final String mdBrokenImgLoc = descriptor(MEETING_CHAT_ATTACHMENT_IMAGE, mdUrl);
            final String pngImgLoc = descriptor(MEETING_CHAT_ATTACHMENT_IMAGE, pngPath);

            UiHelper.waitUntil(this, Duration.ofSeconds(12), "Sent PDF, ZIP, MD pills and PNG image to mount in Meeting Room chat",
                    () -> findAll(MEETING_ATTACH_CHIP, Duration.ZERO).isEmpty()
                            && UiHelper.isPresentFast(pdfLinkLoc)
                            && UiHelper.isPresentFast(zipLinkLoc)
                            && UiHelper.isPresentFast(mdLinkLoc)
                            && UiHelper.isPresentFast(pngImgLoc));
            // On 768x1024 narrow viewports after clicking a lower channel item, a single newly posted message
            // can render above the sticky navbar clip boundary; scroll it into view before checking isDisplayed().
            UiHelper.scrollIntoView(UiHelper.findRaw(this, pdfLinkLoc));
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Sent PDF, ZIP, MD pills and PNG image to render in Meeting Room chat",
                    () -> UiHelper.isDisplayedFast(pdfLinkLoc)
                            && UiHelper.isDisplayedFast(zipLinkLoc)
                            && UiHelper.isDisplayedFast(mdLinkLoc)
                            && UiHelper.isDisplayedFast(pngImgLoc)
                            && readNaturalWidth(UiHelper.findRaw(this, pngImgLoc)) > 0);

            final String pdfLinkText = UiHelper.findRaw(this, pdfLinkLoc).getText().trim();
            final boolean noBrokenPdfImg = !UiHelper.isPresentFast(pdfBrokenImgLoc);
            final int pngNaturalWidth = readNaturalWidth(UiHelper.findRaw(this, pngImgLoc));
            final String zipLinkText = UiHelper.findRaw(this, zipLinkLoc).getText().trim();
            final boolean noBrokenZipImg = !UiHelper.isPresentFast(zipBrokenImgLoc);
            final String mdLinkText = UiHelper.findRaw(this, mdLinkLoc).getText().trim();
            final boolean noBrokenMdImg = !UiHelper.isPresentFast(mdBrokenImgLoc);
            renderedAttachmentsVerified = pdfLinkText.contains("\uD83D\uDCC4")
                    && pdfLinkText.contains(".pdf")
                    && noBrokenPdfImg
                    && zipLinkText.contains("\uD83D\uDCE6")
                    && zipLinkText.contains(".zip")
                    && noBrokenZipImg
                    && mdLinkText.contains("\uD83D\uDCDD")
                    && mdLinkText.contains(".md")
                    && noBrokenMdImg
                    && pngNaturalWidth > 0;
            zeroAgentsWoken = TeamApiClient.fetchHealth().runningAgents() == 0;
            UiHelper.assertNoHorizontalOverflow("Meeting Room with rendered PDF, ZIP, and MD attachment pills");

            // 5. BT-80: Click rendered ZIP pill -> triggers direct download without lightbox or router navigation
            final String urlBefore = UiHelper.currentUrl();
            bot.tree.workspace.PdfAttachments.installDownloadInterceptor();
            try {
                UiHelper.clickVisible(this, zipLinkLoc);
                UiHelper.waitUntil(this, Duration.ofSeconds(5), "Rendered ZIP pill click to trigger direct download",
                        () -> !bot.tree.workspace.PdfAttachments.readInterceptedDownloadHref().isBlank());
            } finally {
                final String dlHref = bot.tree.workspace.PdfAttachments.readInterceptedDownloadHref();
                final String dlName = bot.tree.workspace.PdfAttachments.readInterceptedDownloadName();
                bot.tree.workspace.PdfAttachments.removeDownloadInterceptor();
                zipLinkDownloadVerified = zipUrl.equals(dlHref)
                        && zipName.equals(dlName)
                        && !UiHelper.isPresentFast(PDF_LIGHTBOX)
                        && !UiHelper.isPresentFast(IMAGE_LIGHTBOX)
                        && !UiHelper.isPresentFast(MARKDOWN_LIGHTBOX)
                        && urlBefore.equals(UiHelper.currentUrl());
            }

            // 5b. BT-83: Click rendered Markdown pill -> opens zero-XSS markdown-lightbox without Vaadin Router 404
            UiHelper.clickVisible(this, mdLinkLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Markdown lightbox to open from chat message pill",
                    () -> UiHelper.isDisplayedFast(MARKDOWN_LIGHTBOX) && UiHelper.isDisplayedFast(MARKDOWN_LIGHTBOX_CODE));
            UiHelper.assertNoHorizontalOverflow("Meeting Room Markdown Lightbox");

            final WebElement mdCodeBox = UiHelper.findRaw(this, MARKDOWN_LIGHTBOX_CODE);
            final String mdCodeText = mdCodeBox.getText();
            final String mdMetaText = UiHelper.findRaw(this, MARKDOWN_LIGHTBOX_META).getText();
            final WebElement mdCopyBtn = UiHelper.findRaw(this, MARKDOWN_LIGHTBOX_COPY_BUTTON);
            final WebElement mdDlLink = UiHelper.findRaw(this, MARKDOWN_LIGHTBOX_DOWNLOAD_LINK);
            final boolean mdOpenedOk = mdCodeText.contains("QA BT-83 Markdown Spec")
                    && mdCodeText.contains(bot.tree.workspace.PdfAttachments.XSS_MARKDOWN_SENTINEL)
                    && bot.tree.workspace.PdfAttachments.isMarkdownPreviewSafe(mdCodeBox)
                    && mdMetaText.contains("line")
                    && mdCopyBtn.isEnabled()
                    && null != mdDlLink.getAttribute("router-ignore")
                    && attrOrEmpty(mdDlLink, "href").endsWith(mdUrl)
                    && urlBefore.equals(UiHelper.currentUrl());

            UiHelper.clickVisible(this, MARKDOWN_LIGHTBOX_CLOSE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Markdown lightbox to close on Close button click",
                    () -> !UiHelper.isPresentFast(MARKDOWN_LIGHTBOX));
            mdLightboxVerified = mdOpenedOk
                    && !UiHelper.isPresentFast(MARKDOWN_LIGHTBOX)
                    && urlBefore.equals(UiHelper.currentUrl());

            // 6. Click rendered PDF pill -> opens pdf-lightbox without Vaadin Router 404
            UiHelper.clickVisible(this, pdfLinkLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "PDF lightbox to open from chat message pill",
                    () -> UiHelper.isDisplayedFast(PDF_LIGHTBOX) && UiHelper.isDisplayedFast(PDF_LIGHTBOX_IFRAME));
            UiHelper.assertNoHorizontalOverflow("Meeting Room PDF Lightbox");

            final WebElement iframe = UiHelper.findRaw(this, PDF_LIGHTBOX_IFRAME);
            final Rectangle frameRect = iframe.getRect();
            final String frameSrc = attrOrEmpty(iframe, "src");
            final WebElement dlLink = UiHelper.findRaw(this, PDF_LIGHTBOX_DOWNLOAD_LINK);
            final WebElement openLink = UiHelper.findRaw(this, PDF_LIGHTBOX_OPEN_LINK);
            final boolean pdfOpenedOk = frameSrc.endsWith(pdfUrl)
                    && frameRect.getWidth() >= 200
                    && frameRect.getHeight() >= 150
                    && null != dlLink.getAttribute("router-ignore")
                    && null != openLink.getAttribute("router-ignore")
                    && urlBefore.equals(UiHelper.currentUrl());

            UiHelper.clickVisible(this, PDF_LIGHTBOX_CLOSE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "PDF lightbox to close on Close button click",
                    () -> !UiHelper.isPresentFast(PDF_LIGHTBOX));
            pdfLightboxVerified = pdfOpenedOk && !UiHelper.isPresentFast(PDF_LIGHTBOX)
                    && urlBefore.equals(UiHelper.currentUrl());

            // 7. Click rendered PNG image -> verifies BT-7 image lightbox non-regression
            UiHelper.clickVisible(this, pngImgLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Image lightbox to open from PNG thumbnail",
                    () -> UiHelper.isDisplayedFast(IMAGE_LIGHTBOX));
            UiHelper.clickVisible(this, IMAGE_LIGHTBOX_CLOSE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Image lightbox to close cleanly",
                    () -> !UiHelper.isPresentFast(IMAGE_LIGHTBOX));
            imageLightboxVerified = !UiHelper.isPresentFast(IMAGE_LIGHTBOX)
                    && urlBefore.equals(UiHelper.currentUrl());

            // 8. Verify Print View HTML renders PDF, ZIP, and Markdown as target=_blank <a> and PNG as <img>
            final TeamApiClient.ApiResult printRes = TeamApiClient.fetchPrintRoomRaw(createdRoomId);
            final String html = printRes.body();
            printViewVerified = printRes.statusCode() == 200
                    && html.contains("<a href=\"" + pdfUrl + "\" target=\"_blank\" rel=\"noopener noreferrer\">\uD83D\uDCC4 ")
                    && !html.contains("<img class=\"print-md-img\" src=\"" + pdfUrl + "\"")
                    && html.contains("<a href=\"" + zipUrl + "\" target=\"_blank\" rel=\"noopener noreferrer\">\uD83D\uDCE6 ")
                    && !html.contains("<img class=\"print-md-img\" src=\"" + zipUrl + "\"")
                    && html.contains("<a href=\"" + mdUrl + "\" target=\"_blank\" rel=\"noopener noreferrer\">\uD83D\uDCDD ")
                    && !html.contains("<img class=\"print-md-img\" src=\"" + mdUrl + "\"")
                    && html.contains("<img class=\"print-md-img\" src=\"" + pngPath + "\"");

            // 9. Archive room and switch UI back to #general cleanly
            archivedRoom = TeamApiClient.archiveRoomRaw(createdRoomId, "", "").is2xx();
            UiHelper.clickVisible(this, generalLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "Meeting Room to return to #general after BT-36/BT-80 test",
                    () -> find(MEETING_HEADER).getText().contains("#general")
                            && !UiHelper.isDisplayedFast(roomLoc));
        } finally {
            cleanupSandboxState();
        }
    }

    @Override
    public final void finals() {

        cleanupSandboxState();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(MEETING_HEADER) && UiHelper.isPresentFast(MEETING_ATTACH_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(attachControlsPresent, "Meeting Room missing attach-image-btn or hidden image-file-input");
        assertTrue(fileInputAcceptsPdf, "Meeting Room file input 'accept' attribute must include application/pdf and .pdf");
        if (sandboxExercised) {
            assertTrue(fileInputAcceptsZip,
                    "BT-80: Meeting Room file input 'accept' attribute must include application/zip and .zip");
            assertTrue(fileInputAcceptsMd,
                    "BT-83: Meeting Room file input 'accept' attribute must include text/markdown, .md, and .markdown");
            assertTrue(trayBadgesVerified,
                    "Attaching PDF + PNG + ZIP + MD in Meeting Room did not display all 4 chips");
            assertTrue(roomSwitchIsolationVerified,
                    "BT-36/BT-80/BT-83 cross-channel leak: pending attachments were not cleared on #general switch or restored on return");
            assertTrue(renderedAttachmentsVerified,
                    "Sent PDF/PNG/ZIP/MD message did not render [📄 ...], [📦 ...], and [📝 ...] links (without broken <img>) alongside valid PNG <img>");
            assertTrue(zeroAgentsWoken,
                    "Posting in isolated scoped channel with zero selected targets unexpectedly woke an agent");
            assertTrue(zipLinkDownloadVerified,
                    "BT-80: clicking rendered ZIP pill did not trigger direct download cleanly without opening a lightbox or hijacking router");
            assertTrue(mdLightboxVerified,
                    "BT-83: clicking rendered Markdown pill did not open/close zero-XSS markdown-lightbox cleanly without Vaadin Router 404");
            assertTrue(pdfLightboxVerified,
                    "Clicking rendered PDF pill did not open/close pdf-lightbox cleanly without Vaadin Router 404");
            assertTrue(imageLightboxVerified,
                    "BT-7 regression: clicking rendered PNG image did not open/close image-lightbox cleanly");
            assertTrue(printViewVerified,
                    "Print View did not render PDF, ZIP & Markdown as clickable target=_blank <a> and PNG as <img>");
        }
        return true;
    }

    private void cleanupSandboxState() {

        bot.tree.workspace.PdfAttachments.removeDownloadInterceptor();
        dismissLightboxes();
        UiHelper.dismissOverlays(this);
        if (null != tempPdfFile) {
            try {
                Files.deleteIfExists(tempPdfFile);
            } catch (final IOException ignored) {
                // Best-effort temp cleanup
            }
            tempPdfFile = null;
        }
        if (null != tempPngFile) {
            try {
                Files.deleteIfExists(tempPngFile);
            } catch (final IOException ignored) {
                // Best-effort temp cleanup
            }
            tempPngFile = null;
        }
        if (null != tempZipFile) {
            try {
                Files.deleteIfExists(tempZipFile);
            } catch (final IOException ignored) {
                // Best-effort temp cleanup
            }
            tempZipFile = null;
        }
        if (null != tempMdFile) {
            try {
                Files.deleteIfExists(tempMdFile);
            } catch (final IOException ignored) {
                // Best-effort temp cleanup
            }
            tempMdFile = null;
        }
        if (!attachmentIdsToClean.isEmpty()) {
            for (final String id : List.copyOf(attachmentIdsToClean)) {
                try {
                    TeamApiClient.deleteAttachmentRaw(id);
                } catch (final Exception ignored) {
                    // Best-effort cleanup
                }
            }
            attachmentIdsToClean.clear();
        }
        if (!createdRoomId.isBlank() && !archivedRoom) {
            try {
                TeamApiClient.archiveRoomRaw(createdRoomId, "", "");
                archivedRoom = true;
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
        }
        final String generalLoc = descriptor(MEETING_CHANNEL_BY_ID, "general");
        if (UiHelper.isDisplayedFast(generalLoc)
                && UiHelper.isPresentFast(MEETING_HEADER)
                && !find(MEETING_HEADER).getText().contains("#general")) {
            try {
                UiHelper.clickVisible(this, generalLoc);
                UiHelper.waitUntil(this, Duration.ofSeconds(5), "Meeting Room to return to #general in cleanup",
                        () -> find(MEETING_HEADER).getText().contains("#general"));
                UiHelper.waitForIdle(this);
            } catch (final Exception ignored) {
                // Best-effort navigation cleanup
            }
        }
    }

    private void dismissLightboxes() {

        if (UiHelper.isDisplayedFast(PDF_LIGHTBOX_CLOSE_BUTTON)) {
            try {
                UiHelper.clickVisible(this, PDF_LIGHTBOX_CLOSE_BUTTON);
                UiHelper.waitUntil(this, Duration.ofSeconds(3), () -> !UiHelper.isPresentFast(PDF_LIGHTBOX));
            } catch (final Exception ignored) {
                // Fall back to Escape
            }
        }
        if (UiHelper.isDisplayedFast(IMAGE_LIGHTBOX_CLOSE_BUTTON)) {
            try {
                UiHelper.clickVisible(this, IMAGE_LIGHTBOX_CLOSE_BUTTON);
                UiHelper.waitUntil(this, Duration.ofSeconds(3), () -> !UiHelper.isPresentFast(IMAGE_LIGHTBOX));
            } catch (final Exception ignored) {
                // Fall back to Escape
            }
        }
        if (UiHelper.isDisplayedFast(MARKDOWN_LIGHTBOX_CLOSE_BUTTON)) {
            try {
                UiHelper.clickVisible(this, MARKDOWN_LIGHTBOX_CLOSE_BUTTON);
                UiHelper.waitUntil(this, Duration.ofSeconds(3), () -> !UiHelper.isPresentFast(MARKDOWN_LIGHTBOX));
            } catch (final Exception ignored) {
                // Fall back to Escape
            }
        }
        if (UiHelper.isPresentFast(PDF_LIGHTBOX)
                || UiHelper.isPresentFast(IMAGE_LIGHTBOX)
                || UiHelper.isPresentFast(MARKDOWN_LIGHTBOX)) {
            sendKeys(Keys.ESCAPE);
            try {
                UiHelper.waitUntil(this, Duration.ofSeconds(3),
                        () -> !UiHelper.isPresentFast(PDF_LIGHTBOX)
                                && !UiHelper.isPresentFast(IMAGE_LIGHTBOX)
                                && !UiHelper.isPresentFast(MARKDOWN_LIGHTBOX));
            } catch (final Exception ignored) {
                // Best-effort overlay cleanup
            }
        }
    }

    private static Path writeTempFile(final String prefix, final String suffix, final byte[] content) {

        try {
            final Path path = Files.createTempFile(prefix, suffix);
            Files.write(path, content);
            return path;
        } catch (final IOException ex) {
            throw new IllegalStateException("Failed to create temp attachment file: " + ex.getMessage(), ex);
        }
    }

    private static String attrOrEmpty(final WebElement el, final String attr) {

        final String v = el.getAttribute(attr);
        return null == v ? "" : v.trim();
    }

    private static String extractUuid(final String url) {

        if (null == url || url.isBlank()) {
            return "";
        }
        final int slash = url.lastIndexOf('/');
        return slash >= 0 ? url.substring(slash + 1).trim() : "";
    }

    private static int readNaturalWidth(final WebElement img) {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            final Object val = js.executeScript("return arguments[0] ? (arguments[0].naturalWidth || 0) : 0;", img);
            return val instanceof final Number n ? n.intValue() : 0;
        }
        return 0;
    }
}
