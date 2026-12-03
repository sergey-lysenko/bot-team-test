package bot.tree;

import bot.shared.View;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Node;
import works.lysenko.util.apis.action.data.Puts;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import static bot.shared.Locators.STORAGE_BUCKETS_GRID;
import static bot.shared.Locators.STORAGE_LARGEST_GRID;
import static bot.shared.Locators.STORAGE_TABLES_GRID;
import static bot.shared.util.DataKeys.CURRENT_VIEW;
import static works.lysenko.util.func.core.Assertions.assertTrue;

@SuppressWarnings("unused")
public class Storage extends Node implements Puts {

    @Override
    public final void action() throws SafeguardException {

        put();
        UiHelper.navigate(this, View.STORAGE);
    }

    @Override
    public final boolean fits() {

        return true;
    }

    @Override
    public final void put() {

        data.put(CURRENT_VIEW, View.STORAGE.displayName());
    }

    @Override
    public final boolean verify() throws SafeguardException {

        UiHelper.verify(this, View.STORAGE);
        assertTrue(UiHelper.isPresentFast(STORAGE_BUCKETS_GRID), "Storage buckets grid missing on Data Storage view");
        assertTrue(UiHelper.isPresentFast(STORAGE_TABLES_GRID), "Storage tables grid missing on Data Storage view");
        assertTrue(UiHelper.isPresentFast(STORAGE_LARGEST_GRID), "Storage largest files grid missing on Data Storage view");
        return true;
    }
}
