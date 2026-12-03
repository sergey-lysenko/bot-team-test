package bot.tree;

import bot.shared.View;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Node;
import works.lysenko.util.apis.action.data.Puts;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import static bot.shared.Locators.SECTION_HEADING_EXACT;
import static bot.shared.util.DataKeys.CURRENT_VIEW;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

@SuppressWarnings("unused")
public class Settings extends Node implements Puts {

    @Override
    public final void action() throws SafeguardException {

        put();
        UiHelper.navigate(this, View.SETTINGS);
    }

    @Override
    public final boolean fits() {

        return true;
    }

    @Override
    public final void put() {

        data.put(CURRENT_VIEW, View.SETTINGS.displayName());
    }

    @Override
    public final boolean verify() throws SafeguardException {

        UiHelper.verify(this, View.SETTINGS);
        assertTrue(UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "Jira Cloud & Ecosystem Links")),
                "Settings 'Jira Cloud & Ecosystem Links' heading missing");
        return true;
    }
}
