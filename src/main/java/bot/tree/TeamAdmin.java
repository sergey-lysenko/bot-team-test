package bot.tree;

import bot.shared.View;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Node;
import works.lysenko.util.apis.action.data.Puts;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import static bot.shared.Locators.AGENTS_GRID;
import static bot.shared.Locators.SECTION_HEADING_EXACT;
import static bot.shared.Locators.WORKSPACES_GRID;
import static bot.shared.util.DataKeys.CURRENT_VIEW;
import static bot.shared.util.UiHelper.descriptor;
import static works.lysenko.util.func.core.Assertions.assertTrue;

@SuppressWarnings("unused")
public class TeamAdmin extends Node implements Puts {

    @Override
    public final void action() throws SafeguardException {

        put();
        UiHelper.navigate(this, View.TEAM_ADMIN);
    }

    @Override
    public final boolean fits() {

        return true;
    }

    @Override
    public final void put() {

        data.put(CURRENT_VIEW, View.TEAM_ADMIN.displayName());
    }

    @Override
    public final boolean verify() throws SafeguardException {

        UiHelper.verify(this, View.TEAM_ADMIN);
        assertTrue(UiHelper.isPresentFast(descriptor(SECTION_HEADING_EXACT, "Agent Personas")),
                "Team Admin 'Agent Personas' heading missing");
        assertTrue(UiHelper.isPresentFast(WORKSPACES_GRID), "Workspaces grid missing on Team Admin view");
        assertTrue(UiHelper.isPresentFast(AGENTS_GRID), "Agent Personas grid missing on Team Admin view");
        return true;
    }
}
