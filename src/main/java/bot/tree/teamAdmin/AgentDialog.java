package bot.tree.teamAdmin;

import bot.shared.util.ListFormattingValidator;
import bot.shared.util.UiHelper;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static bot.shared.Locators.ADD_AGENT_BUTTON;
import static bot.shared.Locators.AGENTS_GRID_FIRST_EDIT;
import static bot.shared.Locators.AGENT_BIO_INPUT;
import static bot.shared.Locators.AVATAR_EDITOR_SECTION;
import static bot.shared.Locators.DIALOG_BUTTON;
import static bot.shared.Locators.DIALOG_BY_HEADER;
import static bot.shared.Locators.DIALOG_LABELS_AND_HELPERS;
import static bot.shared.Locators.DIALOG_TEXT_AREA;
import static bot.shared.Locators.DIALOG_TEXT_FIELD_BY_LABEL;
import static bot.shared.Locators.DIALOG_TEXT_INPUT_BY_LABEL;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Read-only verification of {@code New Agent Persona} and {@code Edit Agent} modals
 * (opens, verifies controls and comma-space list formatting on labels &amp; Include Dirs, cancels cleanly).
 */
@SuppressWarnings("unused")
public class AgentDialog extends Leaf {

    private boolean newDialogVerified = false;
    private boolean editDialogVerified = false;
    private boolean avatarEditorVerified = true;
    private List<String> listFormattingViolations = List.of();

    @Override
    public final void action() throws SafeguardException {

        newDialogVerified = false;
        editDialogVerified = false;
        avatarEditorVerified = true;
        final List<String> violations = new ArrayList<>();

        UiHelper.dismissOverlays(this);
        UiHelper.clickVisible(this, ADD_AGENT_BUTTON);
        final boolean newOpened = UiHelper.waitForPresence(this, descriptor(DIALOG_BY_HEADER, "New Permanent Agent Persona"));
        UiHelper.waitForIdle(this);
        final boolean newFields = UiHelper.isPresentFast(descriptor(DIALOG_TEXT_FIELD_BY_LABEL, "Role"))
                && UiHelper.isPresentFast(descriptor(DIALOG_TEXT_FIELD_BY_LABEL, "Display Name"))
                && UiHelper.isPresentFast(descriptor(DIALOG_TEXT_FIELD_BY_LABEL, "Working Directory"))
                && UiHelper.isPresentFast(DIALOG_TEXT_AREA)
                && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Save"))
                && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Cancel"));
        for (final WebElement labelEl : findAll(DIALOG_LABELS_AND_HELPERS, Duration.ZERO)) {
            ListFormattingValidator.collectViolations("New Agent dialog label", labelEl.getText().trim(), violations);
        }
        UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Cancel"));
        UiHelper.waitUntil(this, Duration.ofSeconds(5), "New Agent Persona dialog to close",
                () -> !UiHelper.hasOpenedDialog());
        UiHelper.waitForIdle(this);
        newDialogVerified = newOpened && newFields && !UiHelper.hasOpenedDialog();

        if (UiHelper.isPresentFast(AGENTS_GRID_FIRST_EDIT)) {
            UiHelper.clickVisible(this, AGENTS_GRID_FIRST_EDIT);
            final boolean editOpened = UiHelper.waitForPresence(this, descriptor(DIALOG_BY_HEADER, "Edit Agent:"));
            UiHelper.waitForIdle(this);
            final boolean editFields = UiHelper.isPresentFast(descriptor(DIALOG_TEXT_FIELD_BY_LABEL, "Display Name"))
                    && UiHelper.isPresentFast(descriptor(DIALOG_BUTTON, "Cancel"));
            for (final WebElement labelEl : findAll(DIALOG_LABELS_AND_HELPERS, Duration.ZERO)) {
                ListFormattingValidator.collectViolations("Edit Agent dialog label", labelEl.getText().trim(), violations);
            }
            final String includeDirsInputLoc = descriptor(DIALOG_TEXT_INPUT_BY_LABEL, "Include Dirs");
            if (UiHelper.isPresentFast(includeDirsInputLoc)) {
                final String includeDirsVal = readInput(find(includeDirsInputLoc));
                ListFormattingValidator.collectViolations("Edit Agent Include Dirs", includeDirsVal, violations);
            }
            if (UiHelper.isPresentFast(AVATAR_EDITOR_SECTION)) {
                UiHelper.waitUntil(this, Duration.ofSeconds(6), "Edit Agent AvatarEditorSection _btCropCtrl to attach",
                        this::isDialogAvatarEditorAttached);
                avatarEditorVerified = UiHelper.isPresentFast(AGENT_BIO_INPUT) && isDialogAvatarEditorAttached();
            }
            UiHelper.clickVisible(this, descriptor(DIALOG_BUTTON, "Cancel"));
            UiHelper.waitUntil(this, Duration.ofSeconds(5), "Edit Agent dialog to close",
                    () -> !UiHelper.hasOpenedDialog());
            UiHelper.waitForIdle(this);
            editDialogVerified = editOpened && editFields && !UiHelper.hasOpenedDialog();
        } else {
            editDialogVerified = true;
        }
        listFormattingViolations = List.copyOf(violations);
    }

    @Override
    public final void finals() {

        UiHelper.dismissOverlays(this);
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(ADD_AGENT_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(newDialogVerified, "New Agent Persona dialog verification failed");
        assertTrue(editDialogVerified, "Edit Agent dialog verification failed");
        assertTrue(avatarEditorVerified,
                "BT-75 P1 #1 regression: Edit Agent dialog missing bio input or _btCropCtrl JS controller");
        assertTrue(listFormattingViolations.isEmpty(),
                ListFormattingValidator.formatFailureMessage("Team Admin Agent dialog", listFormattingViolations));
        return true;
    }

    private boolean isDialogAvatarEditorAttached() {

        if (null == Base.exec || !(Base.exec.wd() instanceof final JavascriptExecutor js)) {
            return true;
        }
        final Object ok = js.executeScript(
                "const ed = document.querySelector('vaadin-dialog-overlay[opened] [data-testid=\"avatar-editor-section\"]');"
                        + "return !!(ed && ed._btCropCtrl && typeof ed._btCropCtrl.refresh === 'function');");
        return Boolean.TRUE.equals(ok);
    }
}
