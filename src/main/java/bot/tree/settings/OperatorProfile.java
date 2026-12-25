package bot.tree.settings;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;

import static bot.shared.Locators.AVATAR_CROP_PREVIEW;
import static bot.shared.Locators.AVATAR_EDITOR_SECTION;
import static bot.shared.Locators.AVATAR_FILE_BADGE;
import static bot.shared.Locators.AVATAR_FILE_INPUT;
import static bot.shared.Locators.AVATAR_FOCUS_X_READOUT;
import static bot.shared.Locators.AVATAR_FOCUS_X_SLIDER;
import static bot.shared.Locators.AVATAR_FOCUS_Y_READOUT;
import static bot.shared.Locators.AVATAR_FOCUS_Y_SLIDER;
import static bot.shared.Locators.AVATAR_REMOVE_BUTTON;
import static bot.shared.Locators.AVATAR_RESET_CROP_BUTTON;
import static bot.shared.Locators.AVATAR_UPLOAD_BUTTON;
import static bot.shared.Locators.AVATAR_ZOOM_READOUT;
import static bot.shared.Locators.AVATAR_ZOOM_SLIDER;
import static bot.shared.Locators.SETTINGS_OPERATOR_HOMEPAGE_BUTTON;
import static bot.shared.Locators.SETTINGS_OPERATOR_NAME_INPUT;
import static bot.shared.Locators.SETTINGS_OPERATOR_SECTION;
import static bot.shared.Locators.SETTINGS_OPERATOR_TITLE_INPUT;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies {@code BT-75} Settings Operator Profile &amp; {@code AvatarEditorSection}:
 * <ul>
 *     <li>Read-only on live instances: reconciles Operator name, title, {@code data-has-avatar},
 *         and crop readouts against {@code GET /api/v1/personas/operator}, and guards the Round 1
 *         P1 #1 regression by verifying {@code _btCropCtrl} JS attaches cleanly even when
 *         {@code hasAvatar=false} (with zero {@code src} attribute on hidden preview img).</li>
 *     <li>On isolated DEV sandboxes ({@code isSandbox()}): verifies SVG upload rejection ({@code 400}),
 *         live portrait file upload via {@code avatar-file-input}, decoded WYSIWYG crop preview +
 *         {@code ETag}/{@code 304}/{@code nosniff} thumb check, live slider + {@code Reset Crop},
 *         and {@code Remove} reverting cleanly to monogram fallback with guaranteed cleanup.</li>
 * </ul>
 */
@SuppressWarnings("unused")
public class OperatorProfile extends Leaf {

    private static final byte[] SVG_PAYLOAD =
            "<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>"
                    .getBytes(StandardCharsets.UTF_8);

    private TeamApiClient.HealthSnapshot health;
    private TeamApiClient.OperatorProfileSnapshot initialOperator;
    private boolean sectionAndControlsPresent = false;
    private String uiName = "";
    private String uiTitle = "";
    private String uiDataHasAvatar = "";
    private boolean cropCtrlAttached = false;
    private boolean monogramPreviewClean = true;

    private boolean sandboxExercised = false;
    private boolean svgUploadRejected400 = false;
    private boolean liveUploadDecodedVerified = false;
    private boolean thumbEtag304Verified = false;
    private boolean resetCropVerified = false;
    private boolean removeRevertedToMonogram = false;

    private boolean avatarMutated = false;
    private Path tempPortraitFile = null;

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        initialOperator = null;
        sectionAndControlsPresent = false;
        uiName = "";
        uiTitle = "";
        uiDataHasAvatar = "";
        cropCtrlAttached = false;
        monogramPreviewClean = true;
        sandboxExercised = false;
        svgUploadRejected400 = false;
        liveUploadDecodedVerified = false;
        thumbEtag304Verified = false;
        resetCropVerified = false;
        removeRevertedToMonogram = false;
        avatarMutated = false;
        tempPortraitFile = null;

        UiHelper.dismissOverlays(this);
        UiHelper.waitForIdle(this);

        final TeamApiClient.ApiResult opRes = TeamApiClient.fetchOperatorProfileRaw();
        if (opRes.statusCode() == 200) {
            initialOperator = TeamApiClient.parseOperatorProfile(opRes.json());
        }

        sectionAndControlsPresent = UiHelper.isPresentFast(SETTINGS_OPERATOR_SECTION)
                && UiHelper.isPresentFast(SETTINGS_OPERATOR_NAME_INPUT)
                && UiHelper.isPresentFast(SETTINGS_OPERATOR_TITLE_INPUT)
                && UiHelper.isPresentFast(SETTINGS_OPERATOR_HOMEPAGE_BUTTON)
                && UiHelper.isPresentFast(AVATAR_EDITOR_SECTION)
                && UiHelper.isPresentFast(AVATAR_CROP_PREVIEW)
                && UiHelper.isPresentFast(AVATAR_FILE_BADGE)
                && UiHelper.isPresentFast(AVATAR_FILE_INPUT)
                && UiHelper.isPresentFast(AVATAR_UPLOAD_BUTTON)
                && UiHelper.isPresentFast(AVATAR_REMOVE_BUTTON)
                && UiHelper.isPresentFast(AVATAR_RESET_CROP_BUTTON)
                && UiHelper.isPresentFast(AVATAR_FOCUS_X_SLIDER)
                && UiHelper.isPresentFast(AVATAR_FOCUS_Y_SLIDER)
                && UiHelper.isPresentFast(AVATAR_ZOOM_SLIDER)
                && UiHelper.isPresentFast(AVATAR_FOCUS_X_READOUT)
                && UiHelper.isPresentFast(AVATAR_FOCUS_Y_READOUT)
                && UiHelper.isPresentFast(AVATAR_ZOOM_READOUT);

        final WebElement section = UiHelper.findRaw(this, SETTINGS_OPERATOR_SECTION);
        UiHelper.scrollIntoView(section);
        uiName = safeTrim(readInput(UiHelper.findRaw(this, SETTINGS_OPERATOR_NAME_INPUT)));
        uiTitle = safeTrim(readInput(UiHelper.findRaw(this, SETTINGS_OPERATOR_TITLE_INPUT)));
        uiDataHasAvatar = safeTrim(UiHelper.findRaw(this, AVATAR_CROP_PREVIEW).getAttribute("data-has-avatar"));

        // BT-75 P1 #1 regression guard: _btCropCtrl must attach even when hasAvatar=false
        UiHelper.waitUntil(this, Duration.ofSeconds(8), "AvatarEditorSection _btCropCtrl JS to attach",
                this::isCropControllerAttached);
        cropCtrlAttached = isCropControllerAttached();
        if ("false".equals(uiDataHasAvatar)) {
            monogramPreviewClean = isMonogramPreviewClean();
        }
        UiHelper.assertNoHorizontalOverflow("Settings Operator Profile section");

        if (!health.isSandbox() || null == initialOperator || initialOperator.avatar().hasAvatar()) {
            return;
        }
        sandboxExercised = true;

        try {
            // 1. Negative REST check: SVG upload rejected with HTTP 400
            svgUploadRejected400 = TeamApiClient
                    .uploadOperatorAvatarRaw("xss.svg", "image/svg+xml", SVG_PAYLOAD)
                    .statusCode() == 400;

            // 2. Upload real 3:4 PNG portrait through the browser <input type="file">
            tempPortraitFile = writeTempPortraitPng(180, 240);
            avatarMutated = true;
            UiHelper.scrollIntoView(UiHelper.findRaw(this, AVATAR_EDITOR_SECTION));
            UiHelper.findRaw(this, AVATAR_FILE_INPUT).sendKeys(tempPortraitFile.toAbsolutePath().toString());
            UiHelper.waitUntil(this, Duration.ofSeconds(12), "Operator portrait upload to decode in crop preview",
                    this::isPortraitUploadedAndDecoded);
            UiHelper.waitForIdle(this);
            liveUploadDecodedVerified = isPortraitUploadedAndDecoded();

            // 3. Verify GET /api/v1/avatars/operator?size=thumb ETag + 304 + nosniff
            final TeamApiClient.BinaryApiResult thumb = TeamApiClient.fetchOperatorAvatarRaw("thumb", null);
            final String etag = thumb.headerFirst("ETag");
            final TeamApiClient.BinaryApiResult notMod = !etag.isBlank()
                    ? TeamApiClient.fetchOperatorAvatarRaw("thumb", etag)
                    : null;
            thumbEtag304Verified = thumb.statusCode() == 200
                    && thumb.body().length > 100
                    && thumb.headerFirst("Content-Type").toLowerCase(Locale.ROOT).startsWith("image/jpeg")
                    && "nosniff".equalsIgnoreCase(thumb.headerFirst("X-Content-Type-Options"))
                    && null != notMod && notMod.statusCode() == 304;

            // 4. Adjust sliders via live JS input/change events, then click Reset Crop
            setSliderValues("36", "22", "2.15");
            UiHelper.waitForIdle(this);
            final WebElement fxReadoutEl = UiHelper.findRaw(this, AVATAR_FOCUS_X_READOUT);
            UiHelper.scrollIntoView(fxReadoutEl);
            final String fxBefore = safeTrim(fxReadoutEl.getText());
            UiHelper.clickVisible(this, AVATAR_RESET_CROP_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(6), "Reset Crop to restore 50% / 26% / 1.65x", () -> {
                final WebElement fxEl = UiHelper.findRaw(this, AVATAR_FOCUS_X_READOUT);
                UiHelper.scrollIntoView(fxEl);
                final String fx = safeTrim(fxEl.getText());
                final String fy = safeTrim(UiHelper.findRaw(this, AVATAR_FOCUS_Y_READOUT).getText());
                final String z = safeTrim(UiHelper.findRaw(this, AVATAR_ZOOM_READOUT).getText());
                return "50%".equals(fx) && "26%".equals(fy) && z.startsWith("1.65");
            });
            UiHelper.waitForIdle(this);
            resetCropVerified = "36%".equals(fxBefore);

            // 5. Click Remove and verify clean revert to monogram fallback
            UiHelper.clickVisible(this, AVATAR_REMOVE_BUTTON);
            UiHelper.waitUntil(this, Duration.ofSeconds(10), "Remove button to revert preview to monogram", () ->
                    "false".equals(safeTrim(UiHelper.findRaw(this, AVATAR_CROP_PREVIEW).getAttribute("data-has-avatar"))));
            UiHelper.waitForIdle(this);
            removeRevertedToMonogram = isMonogramPreviewClean()
                    && TeamApiClient.fetchOperatorAvatarRaw("thumb", null).statusCode() == 404;
            if (removeRevertedToMonogram) {
                avatarMutated = false;
            }
        } finally {
            cleanupSandboxAvatar();
        }
    }

    @Override
    public final void finals() {

        cleanupSandboxAvatar();
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(SETTINGS_OPERATOR_SECTION);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(sectionAndControlsPresent,
                "BT-75 Settings Operator Profile section or AvatarEditorSection controls missing");
        assertTrue(null != initialOperator && !initialOperator.name().isBlank(),
                "GET /api/v1/personas/operator returned invalid Operator profile");
        assertEquals(initialOperator.name(), uiName,
                "Settings Operator Name disagrees with GET /api/v1/personas/operator");
        assertEquals(initialOperator.title(), uiTitle,
                "Settings Operator Title disagrees with GET /api/v1/personas/operator");
        assertEquals(String.valueOf(initialOperator.avatar().hasAvatar()), uiDataHasAvatar,
                "AvatarEditorSection data-has-avatar disagrees with GET /api/v1/personas/operator");
        assertTrue(cropCtrlAttached,
                "BT-75 P1 #1 regression: AvatarEditorSection _btCropCtrl JS failed to attach");
        assertTrue(monogramPreviewClean,
                "BT-75 P1 #1 regression: monogram previewImg had unexpected src or remained visible");
        if (sandboxExercised) {
            assertTrue(svgUploadRejected400,
                    "BT-75 POST /api/v1/avatars/operator did not reject SVG payload with HTTP 400");
            assertTrue(liveUploadDecodedVerified,
                    "BT-75 P1 #1 regression: browser file upload on monogram-only Operator did not flip data-has-avatar & decode crop preview");
            assertTrue(thumbEtag304Verified,
                    "BT-75 GET /api/v1/avatars/operator?size=thumb failed image/jpeg, nosniff, or ETag 304 contract");
            assertTrue(resetCropVerified,
                    "BT-75 AvatarEditorSection live sliders or Reset Crop button failed");
            assertTrue(removeRevertedToMonogram,
                    "BT-75 AvatarEditorSection Remove button did not cleanly revert to monogram & 404");
        }
        return true;
    }

    private boolean isCropControllerAttached() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return false;
        }
        final Object ok = js.executeScript(
                "const ed = document.querySelector('[data-testid=\"settings-operator-section\"] [data-testid=\"avatar-editor-section\"]');"
                        + "return !!(ed && ed._btCropCtrl && typeof ed._btCropCtrl.refresh === 'function');");
        return Boolean.TRUE.equals(ok);
    }

    private boolean isMonogramPreviewClean() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return false;
        }
        final Object ok = js.executeScript(
                "const ed = document.querySelector('[data-testid=\"settings-operator-section\"] [data-testid=\"avatar-editor-section\"]');"
                        + "if (!ed) return false;"
                        + "const img = ed.querySelector('.bt-avatar-crop-img');"
                        + "const mono = ed.querySelector('.bt-avatar-crop-monogram');"
                        + "return !!(img && mono && !img.hasAttribute('src') && getComputedStyle(img).display === 'none' && getComputedStyle(mono).display !== 'none');");
        return Boolean.TRUE.equals(ok);
    }

    private boolean isPortraitUploadedAndDecoded() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return false;
        }
        final Object ok = js.executeScript(
                "const ed = document.querySelector('[data-testid=\"settings-operator-section\"] [data-testid=\"avatar-editor-section\"]');"
                        + "if (!ed) return false;"
                        + "const preview = ed.querySelector('[data-testid=\"avatar-crop-preview\"]');"
                        + "const img = ed.querySelector('.bt-avatar-crop-img');"
                        + "return !!(preview && img && preview.getAttribute('data-has-avatar') === 'true'"
                        + " && img.complete && img.naturalWidth === 180 && img.naturalHeight === 240"
                        + " && getComputedStyle(img).display !== 'none' && img.style.width && img.style.width.endsWith('px'));");
        return Boolean.TRUE.equals(ok);
    }

    private void setSliderValues(final String fx, final String fy, final String zoom) {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return;
        }
        js.executeScript(
                "const ed = document.querySelector('[data-testid=\"settings-operator-section\"] [data-testid=\"avatar-editor-section\"]');"
                        + "if (!ed) return;"
                        + "const set = (sel, val) => { const el = ed.querySelector(sel); if (!el) return; el.value = val;"
                        + "  el.dispatchEvent(new Event('input', {bubbles: true})); el.dispatchEvent(new Event('change', {bubbles: true})); };"
                        + "set('[data-testid=\"avatar-focus-x-slider\"]', arguments[0]);"
                        + "set('[data-testid=\"avatar-focus-y-slider\"]', arguments[1]);"
                        + "set('[data-testid=\"avatar-zoom-slider\"]', arguments[2]);",
                fx, fy, zoom);
    }

    private void cleanupSandboxAvatar() {

        if (avatarMutated && null != health && health.isSandbox()) {
            try {
                TeamApiClient.deleteOperatorAvatarRaw();
            } catch (final Exception ignored) {
                // Best-effort cleanup
            }
            avatarMutated = false;
        }
        if (null != tempPortraitFile) {
            try {
                Files.deleteIfExists(tempPortraitFile);
            } catch (final IOException ignored) {
                // Best-effort cleanup
            }
            tempPortraitFile = null;
        }
    }

    private static Path writeTempPortraitPng(final int width, final int height) {

        try {
            final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            final Graphics2D g = img.createGraphics();
            g.setColor(new Color(45, 95, 165));
            g.fillRect(0, 0, width, height);
            g.setColor(new Color(235, 198, 170));
            g.fillOval(width / 4, height / 8, width / 2, width / 2);
            g.dispose();
            final ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", baos);
            final Path path = Files.createTempFile("bt75-e2e-operator-", ".png");
            Files.write(path, baos.toByteArray());
            return path;
        } catch (final IOException ex) {
            throw new IllegalStateException("Failed to create temporary portrait PNG fixture: " + ex.getMessage(), ex);
        }
    }

    private static String safeTrim(final String raw) {

        return null == raw ? "" : raw.trim();
    }
}
