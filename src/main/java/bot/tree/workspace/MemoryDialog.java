package bot.tree.workspace;

import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;

import static bot.shared.Locators.AGENT_MEMORY_BUTTON;
import static bot.shared.Locators.DIALOG_BUTTON;
import static bot.shared.Locators.DIALOG_BY_HEADER;
import static bot.shared.Locators.DIALOG_MARKDOWN_PREVIEW;
import static bot.shared.Locators.DIALOG_MONO_PATH;
import static bot.shared.Locators.DIALOG_TEXT_AREA_INPUT;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of the Agent Markdown Memory modal (supports both direct editor
 * and Markdown Preview / Edit Markdown toggle without saving or modifying files).
 */
@SuppressWarnings("unused")
public class MemoryDialog extends Leaf {

    private boolean dialogOpened = false;
    private String memoryPath = "";
    private boolean contentPresent = false;
    private boolean buttonsPresent = false;
    private boolean dialogClosed = false;

    @Override
    public final void action() throws SafeguardException {

        dialogOpened = false;
        memoryPath = "";
        contentPresent = false;
        buttonsPresent = false;
        dialogClosed = false;

        UiHelper.dismissOverlays(this);
        UiHelper.clickVisible(this, AGENT_MEMORY_BUTTON);

        final String dialogLoc = descriptor(DIALOG_BY_HEADER, "Memory");
        dialogOpened = UiHelper.waitForPresence(this, dialogLoc);
        UiHelper.waitForIdle(this);
        UiHelper.assertOpenedDialogWithinViewport("Memory dialog");

        memoryPath = UiHelper.isPresentFast(DIALOG_MONO_PATH) ? find(DIALOG_MONO_PATH).getText().trim() : "";
        final String editToggleLoc = descriptor(DIALOG_BUTTON, "Edit Markdown");
        final String previewToggleLoc = descriptor(DIALOG_BUTTON, "Preview");

        if (UiHelper.isDisplayedFast(editToggleLoc)) {
            final boolean previewHasText = UiHelper.isPresentFast(DIALOG_MARKDOWN_PREVIEW)
                    && !find(DIALOG_MARKDOWN_PREVIEW).getText().trim().isEmpty();
            UiHelper.clickVisible(this, editToggleLoc);
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Memory Markdown editor textarea to become visible",
                    () -> UiHelper.isDisplayedFast(DIALOG_TEXT_AREA_INPUT));
            UiHelper.waitForIdle(this);
            final String raw = readInput(find(DIALOG_TEXT_AREA_INPUT));
            contentPresent = previewHasText && null != raw && !raw.isBlank();
            if (UiHelper.isDisplayedFast(previewToggleLoc)) {
                UiHelper.clickVisible(this, previewToggleLoc);
                UiHelper.waitForIdle(this);
            }
        } else {
            final String content = UiHelper.isPresentFast(DIALOG_TEXT_AREA_INPUT)
                    ? readInput(find(DIALOG_TEXT_AREA_INPUT))
                    : "";
            contentPresent = null != content && !content.isBlank();
        }

        buttonsPresent = UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Save Memory"))
                && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Close"));

        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Close"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "Memory dialog to close",
                () -> !UiHelper.hasOpenedDialog());
        UiHelper.waitForIdle(this);
        dialogClosed = !UiHelper.hasOpenedDialog();
    }

    @Override
    public final void finals() {

        UiHelper.dismissOverlays(this);
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(AGENT_MEMORY_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(dialogOpened, "Agent Memory dialog did not open");
        assertTrue(memoryPath.endsWith(".md"), "Expected .md memory path in dialog, got: " + memoryPath);
        assertTrue(contentPresent, "Agent Memory dialog preview/editor content was empty");
        assertTrue(buttonsPresent, "Agent Memory dialog missing Save Memory / Close buttons");
        assertTrue(dialogClosed, "Agent Memory dialog did not close cleanly");
        return true;
    }
}
