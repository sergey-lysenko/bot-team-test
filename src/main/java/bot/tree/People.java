package bot.tree;

import bot.shared.View;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Node;
import works.lysenko.util.apis.action.data.Puts;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import static bot.shared.Locators.PEOPLE_OPERATOR_SPOTLIGHT_CARD;
import static bot.shared.Locators.PEOPLE_VIEW;
import static bot.shared.util.DataKeys.CURRENT_VIEW;
import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Top-level {@code /people} People Directory view node ({@code BT-75}).
 */
@SuppressWarnings("unused")
public class People extends Node implements Puts {

    @Override
    public final void action() throws SafeguardException {

        put();
        UiHelper.navigate(this, View.PEOPLE);
    }

    @Override
    public final boolean fits() {

        return true;
    }

    @Override
    public final void put() {

        data.put(CURRENT_VIEW, View.PEOPLE.displayName());
    }

    @Override
    public final boolean verify() throws SafeguardException {

        UiHelper.verify(this, View.PEOPLE);
        assertTrue(UiHelper.isPresentFast(PEOPLE_VIEW), "People view root container missing (BT-75)");
        assertTrue(UiHelper.isPresentFast(PEOPLE_OPERATOR_SPOTLIGHT_CARD),
                "Operator spotlight card missing on People Directory (BT-75)");
        return true;
    }
}
