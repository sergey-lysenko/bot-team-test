package bot.tree.workspace;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static bot.shared.Locators.AGENT_ATTACH_BUTTON;
import static bot.shared.Locators.AGENT_ATTACH_CHIP;
import static bot.shared.Locators.AGENT_ATTACH_FILE_INPUT;
import static bot.shared.Locators.AGENT_ATTACH_PDF_BADGE;
import static bot.shared.Locators.AGENT_ATTACH_REMOVE_BUTTON;
import static bot.shared.Locators.AGENT_PANEL;
import static bot.shared.Locators.IMAGE_LIGHTBOX;
import static bot.shared.Locators.IMAGE_LIGHTBOX_CLOSE_BUTTON;
import static bot.shared.Locators.PDF_LIGHTBOX;
import static bot.shared.Locators.PDF_LIGHTBOX_CLOSE_BUTTON;
import static bot.shared.Locators.PDF_LIGHTBOX_DOWNLOAD_LINK;
import static bot.shared.Locators.PDF_LIGHTBOX_IFRAME;
import static bot.shared.Locators.PDF_LIGHTBOX_OPEN_LINK;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-36} PDF attachment controls in Agent Chat ({@code AgentPanel}), plus — on
 * isolated DEV sandboxes ({@code isSandbox()}) — zero-LLM PDF file-picker upload, {@code attach-pdf-badge}
 * chip rendering, built-in {@code pdf-lightbox} preview &amp; Escape dismissal (zero Vaadin Router 404),
 * chip removal with server-side {@code DELETE}, and adversarial REST magic-byte / MIME / header contracts.
 */
@SuppressWarnings("unused")
public class PdfAttachments extends Leaf {

    private static final byte[] VALID_PDF = buildValidPdf("QA BT-36 Agent Chat PDF Verification");
    private static final byte[] POLYGLOT_HTML_PDF = "<html><script>alert(1)</script>%PDF-1.7\n%%EOF\n"
            .getBytes(StandardCharsets.ISO_8859_1);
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

    private boolean sandboxExercised = false;
    private boolean pdfChipUploadedVerified = false;
    private boolean pdfLightboxPreviewVerified = false;
    private boolean pdfLightboxEscapeClosedVerified = false;
    private boolean chipRemoveDeletedAttachmentVerified = false;
    private boolean restContractsVerified = false;

    private final List<String> attachmentIdsToClean = new ArrayList<>();
    private Path tempPdfFile = null;

    @Override
    public final void action() throws SafeguardException {

        attachControlsPresent = false;
        fileInputAcceptsPdf = false;
        sandboxExercised = false;
        pdfChipUploadedVerified = false;
        pdfLightboxPreviewVerified = false;
        pdfLightboxEscapeClosedVerified = false;
        chipRemoveDeletedAttachmentVerified = false;
        restContractsVerified = false;
        attachmentIdsToClean.clear();
        tempPdfFile = null;

        UiHelper.dismissOverlays(this);
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "Agent attach controls to initialize",
                () -> UiHelper.isPresentFast(AGENT_ATTACH_BUTTON) && UiHelper.isPresentFast(AGENT_ATTACH_FILE_INPUT));
        UiHelper.scrollIntoView(UiHelper.findRaw(this, AGENT_ATTACH_BUTTON));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Agent attach button to become visible after scroll",
                () -> UiHelper.isDisplayedFast(AGENT_ATTACH_BUTTON));

        attachControlsPresent = UiHelper.isDisplayedFast(AGENT_ATTACH_BUTTON)
                && UiHelper.isPresentFast(AGENT_ATTACH_FILE_INPUT);
        final String accept = UiHelper.findRaw(this, AGENT_ATTACH_FILE_INPUT).getAttribute("accept");
        final String acceptLower = null == accept ? "" : accept.toLowerCase(Locale.ROOT);
        fileInputAcceptsPdf = acceptLower.contains("application/pdf") && acceptLower.contains(".pdf");

        final TeamApiClient.HealthSnapshot health = TeamApiClient.fetchHealth();
        if (!health.isSandbox()) {
            return;
        }
        sandboxExercised = true;

        try {
            // 1. Adversarial REST attachment contracts (polyglot, MIME mismatch, valid PDF headers + delete)
            final int polyCode = TeamApiClient.uploadAttachmentRaw("polyglot.pdf", "application/pdf", POLYGLOT_HTML_PDF).statusCode();
            final int pngAsPdfCode = TeamApiClient.uploadAttachmentRaw("fake.pdf", "application/pdf", VALID_PNG).statusCode();
            final int pdfAsPngCode = TeamApiClient.uploadAttachmentRaw("fake.png", "image/png", VALID_PDF).statusCode();
            final TeamApiClient.ApiResult validUp = TeamApiClient.uploadAttachmentRaw("qa-contract.pdf", "application/pdf", VALID_PDF);
            boolean validRoundTrip = false;
            if (validUp.statusCode() == 201) {
                final String apiPdfId = validUp.json().path("id").asText("");
                if (!apiPdfId.isBlank()) {
                    attachmentIdsToClean.add(apiPdfId);
                    final String expectedUrl = "/api/v1/attachments/" + apiPdfId;
                    final TeamApiClient.BinaryApiResult fetched = TeamApiClient.fetchAttachmentRaw(apiPdfId);
                    final String ct = fetched.headerFirst("Content-Type").toLowerCase(Locale.ROOT);
                    final String cc = fetched.headerFirst("Cache-Control").toLowerCase(Locale.ROOT);
                    final String nosniff = fetched.headerFirst("X-Content-Type-Options").toLowerCase(Locale.ROOT);
                    final String disp = fetched.headerFirst("Content-Disposition").toLowerCase(Locale.ROOT);
                    final int delCode = TeamApiClient.deleteAttachmentRaw(apiPdfId).statusCode();
                    final int afterDelCode = TeamApiClient.fetchAttachmentRaw(apiPdfId).statusCode();
                    validRoundTrip = "application/pdf".equals(validUp.json().path("contentType").asText(""))
                            && expectedUrl.equals(validUp.json().path("url").asText(""))
                            && validUp.json().path("markdown").asText("").startsWith("[\uD83D\uDCC4 ")
                            && fetched.statusCode() == 200
                            && Arrays.equals(VALID_PDF, fetched.body())
                            && ct.startsWith("application/pdf")
                            && cc.contains("private") && cc.contains("immutable")
                            && "nosniff".equals(nosniff)
                            && disp.startsWith("inline")
                            && delCode == 204
                            && afterDelCode == 404;
                }
            }
            restContractsVerified = polyCode == 400 && pngAsPdfCode == 400 && pdfAsPngCode == 400 && validRoundTrip;

            // 2. Attach structurally valid 1-page PDF via AgentPanel hidden file input (zero LLM run)
            // Scroll first AgentPanel composer into view so Chrome isDisplayed() sees the rendered tray on narrow viewports
            UiHelper.scrollIntoView(UiHelper.findRaw(this, AGENT_ATTACH_BUTTON));
            tempPdfFile = writeTempPdf("qa-agent-spec");
            final String urlBefore = UiHelper.currentUrl();
            UiHelper.findRaw(this, AGENT_ATTACH_FILE_INPUT).sendKeys(tempPdfFile.toAbsolutePath().toString());
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "AgentPanel PDF badge chip to appear in tray",
                    () -> UiHelper.isPresentFast(AGENT_ATTACH_PDF_BADGE));
            UiHelper.scrollIntoView(UiHelper.findRaw(this, AGENT_ATTACH_PDF_BADGE));
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "AgentPanel PDF badge chip to be displayed",
                    () -> UiHelper.isDisplayedFast(AGENT_ATTACH_PDF_BADGE));

            final WebElement badge = UiHelper.findRaw(this, AGENT_ATTACH_PDF_BADGE);
            final String pdfUrl = null == badge.getAttribute("data-pdf-url") ? "" : badge.getAttribute("data-pdf-url");
            final String uploadedId = extractUuid(pdfUrl);
            if (!uploadedId.isBlank()) {
                attachmentIdsToClean.add(uploadedId);
            }
            pdfChipUploadedVerified = !uploadedId.isBlank()
                    && "PDF".equalsIgnoreCase(badge.getText().trim())
                    && UiHelper.isDisplayedFast(AGENT_ATTACH_CHIP);

            // 3. Click PDF badge -> opens pdf-lightbox with <iframe>, Download, Open in new tab, zero router navigation
            UiHelper.clickVisible(this, AGENT_ATTACH_PDF_BADGE);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "PDF lightbox to open from AgentPanel tray badge",
                    () -> UiHelper.isDisplayedFast(PDF_LIGHTBOX) && UiHelper.isDisplayedFast(PDF_LIGHTBOX_IFRAME));
            UiHelper.assertNoHorizontalOverflow("AgentPanel PDF Lightbox");

            final WebElement iframe = UiHelper.findRaw(this, PDF_LIGHTBOX_IFRAME);
            final Rectangle frameRect = iframe.getRect();
            final String frameSrc = null == iframe.getAttribute("src") ? "" : iframe.getAttribute("src");
            final WebElement dlLink = UiHelper.findRaw(this, PDF_LIGHTBOX_DOWNLOAD_LINK);
            final WebElement openLink = UiHelper.findRaw(this, PDF_LIGHTBOX_OPEN_LINK);
            pdfLightboxPreviewVerified = frameSrc.endsWith(pdfUrl)
                    && frameRect.getWidth() >= 200
                    && frameRect.getHeight() >= 150
                    && null != dlLink.getAttribute("router-ignore")
                    && null != openLink.getAttribute("router-ignore")
                    && urlBefore.equals(UiHelper.currentUrl());

            // 4. Close PDF lightbox via Escape key (re-focus top-level close button in case Chrome PDFium iframe steals focus on load)
            final WebElement closeBtn = UiHelper.findRaw(this, PDF_LIGHTBOX_CLOSE_BUTTON);
            focusElement(closeBtn);
            closeBtn.sendKeys(Keys.ESCAPE);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "PDF lightbox to close on Escape", () -> {
                if (!UiHelper.isPresentFast(PDF_LIGHTBOX)) {
                    return true;
                }
                if (UiHelper.isPresentFast(PDF_LIGHTBOX_CLOSE_BUTTON)) {
                    final WebElement btn = UiHelper.findRaw(this, PDF_LIGHTBOX_CLOSE_BUTTON);
                    focusElement(btn);
                    btn.sendKeys(Keys.ESCAPE);
                }
                return !UiHelper.isPresentFast(PDF_LIGHTBOX);
            });
            pdfLightboxEscapeClosedVerified = !UiHelper.isPresentFast(PDF_LIGHTBOX)
                    && urlBefore.equals(UiHelper.currentUrl());

            // 5. Remove pending PDF chip -> tray clears and server deletes attachment (GET 404)
            UiHelper.clickVisible(this, AGENT_ATTACH_REMOVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(8), "AgentPanel attachment chip to clear after remove",
                    () -> findAll(AGENT_ATTACH_CHIP, Duration.ZERO).isEmpty());
            UiHelper.waitForIdle(this);
            final int afterRemoveStatus = uploadedId.isBlank() ? -1 : TeamApiClient.fetchAttachmentRaw(uploadedId).statusCode();
            chipRemoveDeletedAttachmentVerified = findAll(AGENT_ATTACH_CHIP, Duration.ZERO).isEmpty()
                    && afterRemoveStatus == 404;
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

        return UiHelper.isPresentFast(AGENT_PANEL) && UiHelper.isPresentFast(AGENT_ATTACH_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(attachControlsPresent, "AgentPanel missing attach-image-btn or hidden image-file-input");
        assertTrue(fileInputAcceptsPdf, "AgentPanel file input 'accept' attribute must include application/pdf and .pdf");
        if (sandboxExercised) {
            assertTrue(restContractsVerified,
                    "BT-36 REST attachment contract failed (polyglot/MIME mismatch 400 or PDF 201/200 headers/204 delete)");
            assertTrue(pdfChipUploadedVerified,
                    "Uploading PDF via AgentPanel file input did not render attach-pdf-badge chip");
            assertTrue(pdfLightboxPreviewVerified,
                    "Clicking AgentPanel PDF badge did not open pdf-lightbox with valid iframe/actions without router hijack");
            assertTrue(pdfLightboxEscapeClosedVerified,
                    "Pressing Escape did not close AgentPanel pdf-lightbox cleanly");
            assertTrue(chipRemoveDeletedAttachmentVerified,
                    "Removing AgentPanel PDF chip did not clear tray and DELETE server attachment");
        }
        return true;
    }

    private void cleanupSandboxState() {

        dismissLightboxes();
        while (UiHelper.isPresentFast(AGENT_ATTACH_REMOVE_BUTTON)) {
            try {
                final WebElement removeBtn = UiHelper.findRaw(this, AGENT_ATTACH_REMOVE_BUTTON);
                UiHelper.scrollIntoView(removeBtn);
                UiHelper.clickElement(this, removeBtn);
                UiHelper.waitForIdle(this);
            } catch (final Exception ignored) {
                break;
            }
        }
        if (null != tempPdfFile) {
            try {
                Files.deleteIfExists(tempPdfFile);
            } catch (final IOException ignored) {
                // Best-effort temp cleanup
            }
            tempPdfFile = null;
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
        if (UiHelper.isPresentFast(PDF_LIGHTBOX) || UiHelper.isPresentFast(IMAGE_LIGHTBOX)) {
            sendKeys(Keys.ESCAPE);
            try {
                UiHelper.waitUntil(this, Duration.ofSeconds(3),
                        () -> !UiHelper.isPresentFast(PDF_LIGHTBOX) && !UiHelper.isPresentFast(IMAGE_LIGHTBOX));
            } catch (final Exception ignored) {
                // Best-effort overlay cleanup
            }
        }
    }

    private static void focusElement(final WebElement el) {

        if (null != el && null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            js.executeScript("arguments[0].focus();", el);
        }
    }

    public static byte[] buildValidPdf(final String text) {

        final String safe = (null == text ? "QA PDF" : text).replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
        final byte[] stream = ("BT /F1 18 Tf 72 720 Td (" + safe + ") Tj ET\n").getBytes(StandardCharsets.US_ASCII);
        final List<byte[]> objs = List.of(
                "<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.US_ASCII),
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>".getBytes(StandardCharsets.US_ASCII),
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>"
                        .getBytes(StandardCharsets.US_ASCII),
                concat(("<< /Length " + stream.length + " >>\nstream\n").getBytes(StandardCharsets.US_ASCII),
                        stream,
                        "endstream".getBytes(StandardCharsets.US_ASCII)),
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>".getBytes(StandardCharsets.US_ASCII)
        );
        final ByteArrayOutputStream out = new ByteArrayOutputStream(768);
        writeAscii(out, "%PDF-1.4\n");
        final int[] offsets = new int[objs.size()];
        for (int i = 0; i < objs.size(); i++) {
            offsets[i] = out.size();
            writeAscii(out, (i + 1) + " 0 obj\n");
            out.writeBytes(objs.get(i));
            writeAscii(out, "\nendobj\n");
        }
        final int xrefPos = out.size();
        writeAscii(out, "xref\n0 " + (objs.size() + 1) + "\n0000000000 65535 f \n");
        for (final int off : offsets) {
            writeAscii(out, String.format(Locale.ROOT, "%010d 00000 n \n", off));
        }
        writeAscii(out, "trailer\n<< /Size " + (objs.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefPos + "\n%%EOF\n");
        return out.toByteArray();
    }

    private static byte[] concat(final byte[] a, final byte[] b, final byte[] c) {

        final ByteArrayOutputStream baos = new ByteArrayOutputStream(a.length + b.length + c.length);
        baos.writeBytes(a);
        baos.writeBytes(b);
        baos.writeBytes(c);
        return baos.toByteArray();
    }

    private static void writeAscii(final ByteArrayOutputStream out, final String s) {

        out.writeBytes(s.getBytes(StandardCharsets.US_ASCII));
    }

    private static Path writeTempPdf(final String prefix) {

        try {
            final Path path = Files.createTempFile(prefix + "-", ".pdf");
            Files.write(path, VALID_PDF);
            return path;
        } catch (final IOException ex) {
            throw new IllegalStateException("Failed to create temp PDF file: " + ex.getMessage(), ex);
        }
    }

    private static String extractUuid(final String url) {

        if (null == url || url.isBlank()) {
            return "";
        }
        final int slash = url.lastIndexOf('/');
        return slash >= 0 ? url.substring(slash + 1).trim() : "";
    }
}
