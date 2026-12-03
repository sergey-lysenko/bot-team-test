package bot.shared.util.work;

import works.lysenko.tree.base.Exceptional;
import works.lysenko.util.apis.exception.checked.SafeguardException;

/**
 * Exceptional handler for Bot Team test execution.
 */
public class Specifics extends Exceptional {

    @Override
    public final void action() throws SafeguardException {

        if (unresolved()) super.action();
    }

    @Override
    public final boolean verify() {

        return true;
    }
}
