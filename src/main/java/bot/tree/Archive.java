package bot.tree;

import bot.shared.View;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Node;
import works.lysenko.util.apis.action.data.Puts;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import static bot.shared.Locators.ARCHIVE_SESSION_LIST;
import static bot.shared.Locators.ARCHIVE_TRANSCRIPT_LOG;
import static bot.shared.util.DataKeys.CURRENT_VIEW;
import static works.lysenko.util.func.core.Assertions.assertTrue;

@SuppressWarnings("unused")
public class Archive extends Node implements Puts {

    @Override
    public final void action() throws SafeguardException {

        put();
        UiHelper.navigate(this, View.ARCHIVE);
    }

    @Override
    public final boolean fits() {

        return true;
    }

    @Override
    public final void put() {

        data.put(CURRENT_VIEW, View.ARCHIVE.displayName());
    }

    @Override
    public final boolean verify() throws SafeguardException {

        UiHelper.verify(this, View.ARCHIVE);
        assertTrue(UiHelper.isPresentFast(ARCHIVE_SESSION_LIST), "Session list container missing on Session Archive view");
        assertTrue(UiHelper.isPresentFast(ARCHIVE_TRANSCRIPT_LOG), "Transcript log container missing on Session Archive view");
        return true;
    }
}
