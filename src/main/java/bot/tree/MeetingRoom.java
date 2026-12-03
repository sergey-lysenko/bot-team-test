package bot.tree;

import bot.shared.View;
import bot.shared.util.UiHelper;
import works.lysenko.tree.base.Node;
import works.lysenko.util.apis.action.data.Puts;
import works.lysenko.util.apis.exception.checked.SafeguardException;

import static bot.shared.Locators.MEETING_CHAT_LOG;
import static bot.shared.Locators.MEETING_ROSTER_HEADER;
import static bot.shared.util.DataKeys.CURRENT_VIEW;
import static works.lysenko.util.func.core.Assertions.assertTrue;

@SuppressWarnings("unused")
public class MeetingRoom extends Node implements Puts {

    @Override
    public final void action() throws SafeguardException {

        put();
        UiHelper.navigate(this, View.MEETING_ROOM);
    }

    @Override
    public final boolean fits() {

        return true;
    }

    @Override
    public final void put() {

        data.put(CURRENT_VIEW, View.MEETING_ROOM.displayName());
    }

    @Override
    public final boolean verify() throws SafeguardException {

        UiHelper.verify(this, View.MEETING_ROOM);
        assertTrue(UiHelper.isPresentFast(MEETING_ROSTER_HEADER), "Meeting Room Participants header missing");
        assertTrue(UiHelper.isPresentFast(MEETING_CHAT_LOG), "Meeting Room chat log container missing");
        return true;
    }
}
