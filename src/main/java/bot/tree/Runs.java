package bot.tree;

import bot.shared.View;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Node;
import works.lysenko.util.apis.action.data.Puts;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import static bot.shared.Locators.RUNS_GRID;
import static bot.shared.util.DataKeys.CURRENT_VIEW;
import static works.lysenko.util.func.core.Assertions.assertTrue;

@SuppressWarnings("unused")
public class Runs extends Node implements Puts {

    @Override
    public final void action() throws SafeguardException {

        put();
        UiHelper.navigate(this, View.RUNS);
    }

    @Override
    public final boolean fits() {

        return true;
    }

    @Override
    public final void put() {

        data.put(CURRENT_VIEW, View.RUNS.displayName());
    }

    @Override
    public final boolean verify() throws SafeguardException {

        UiHelper.verify(this, View.RUNS);
        assertTrue(UiHelper.isPresentFast(RUNS_GRID), "Agent Runs grid missing on Runs view");
        return true;
    }
}
