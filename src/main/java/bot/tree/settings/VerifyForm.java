package bot.tree.settings;

import bot.shared.util.TeamApiClient;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Leaf;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import static bot.shared.Locators.SECTION_HEADING_EXACT;
import static bot.shared.Locators.SETTINGS_BUSY_PREVIEW_BUTTON;
import static bot.shared.Locators.SETTINGS_BUSY_SELECT;
import static bot.shared.Locators.SETTINGS_PASSWORD_INPUT;
import static bot.shared.Locators.SETTINGS_RUN_SETUP_WIZARD_BUTTON;
import static bot.shared.Locators.SETTINGS_SAVE_BUTTON;
import static bot.shared.Locators.SETTINGS_SELECT;
import static bot.shared.Locators.SETTINGS_TEST_JIRA_BUTTON;
import static bot.shared.Locators.SETTINGS_TEXT_FIELD;
import static bot.shared.Locators.SETTINGS_TEXT_INPUT;
import static bot.shared.Locators.SETTINGS_THEME_SWITCHER;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertEquals;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Verifies Settings form fields and Phase 2/3B Appearance controls against {@code /api/v1/health},
 * and asserts Jira API tokens are never echoed back into the password input DOM value.
 */
@SuppressWarnings("unused")
public class VerifyForm extends Leaf {

    private TeamApiClient.HealthSnapshot health;
    private boolean fieldsPresent = false;
    private boolean analyticsRemoved = false;
    private boolean appearancePresent = false;
    private boolean setupWizardLinkPresent = false;
    private String llmCmdValue = "";
    private String llmModelValue = "";
    private String passwordValue = "";

    @Override
    public final void action() throws SafeguardException {

        health = TeamApiClient.fetchHealth();
        fieldsPresent = UiHelper.isPresentFast(descriptor(SETTINGS_TEXT_FIELD, "LLM CLI Command"))
                && UiHelper.isPresentFast(descriptor(SETTINGS_TEXT_FIELD, "Default Model"))
                && UiHelper.isPresentFast(descriptor(SETTINGS_SELECT, "Effort"))
                && UiHelper.isPresentFast(descriptor(SETTINGS_SELECT, "Mode"))
                && UiHelper.isPresentFast(descriptor(SETTINGS_TEXT_FIELD, "Jira Cloud URL"))
                && UiHelper.isPresentFast(descriptor(SETTINGS_TEXT_FIELD, "Jira Email / Username"))
                && UiHelper.isPresentFast(SETTINGS_PASSWORD_INPUT)
                && UiHelper.isPresentFast(SETTINGS_SAVE_BUTTON)
                && UiHelper.isPresentFast(SETTINGS_TEST_JIRA_BUTTON);
        analyticsRemoved = !UiHelper.isPresentFast(descriptor(SETTINGS_TEXT_FIELD, "Bot Analytics URL"))
                && !UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "Jira Cloud & Ecosystem Links"));
        appearancePresent = UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "Appearance & UI Theme"))
                && UiHelper.isPresentFast(SETTINGS_THEME_SWITCHER)
                && UiHelper.isPresentFast(SETTINGS_BUSY_SELECT)
                && UiHelper.isPresentFast(SETTINGS_BUSY_PREVIEW_BUTTON);
        setupWizardLinkPresent = UiHelper.isPresentFast(SETTINGS_RUN_SETUP_WIZARD_BUTTON);

        llmCmdValue = readInput(find(descriptor(SETTINGS_TEXT_INPUT, "LLM CLI Command")));
        llmModelValue = readInput(find(descriptor(SETTINGS_TEXT_INPUT, "Default Model")));
        passwordValue = readInput(find(SETTINGS_PASSWORD_INPUT));
    }

    @Override
    public final boolean fits() {

        return UiHelper.isPresentFast(SETTINGS_SAVE_BUTTON);
    }

    @Override
    public final boolean verify() throws SafeguardException {

        assertTrue(fieldsPresent, "Settings form missing expected fields or buttons");
        assertTrue(analyticsRemoved, "BT-40 regression: Bot Analytics URL or old 'Jira Cloud & Ecosystem Links' heading still present");
        assertTrue(appearancePresent, "Settings Appearance & UI Theme controls (theme switcher / busy indicator) missing");
        assertTrue(setupWizardLinkPresent, "BT-39 Settings '⚙ Run Setup Wizard' button missing");
        assertEquals(health.llmCmd(), llmCmdValue == null ? "" : llmCmdValue.trim(),
                "Settings LLM CLI Command disagrees with /api/v1/health");
        assertEquals(health.llmModel(), llmModelValue == null ? "" : llmModelValue.trim(),
                "Settings Default Model disagrees with /api/v1/health");
        assertTrue(null == passwordValue || passwordValue.isEmpty(),
                "Security violation: Jira API token password field must remain empty when rendered");
        return true;
    }
}
