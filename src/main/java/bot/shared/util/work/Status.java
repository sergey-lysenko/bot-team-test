package bot.shared.util.work;

import works.lysenko.util.apis.core._Status;

import static org.apache.commons.lang3.StringUtils.EMPTY;
import static works.lysenko.util.data.strs.Bind.b;

/**
 * Status reporter implementing {@link _Status} for the test engine.
 */
public class Status implements _Status {

    @Override
    public final String get() {

        return b(EMPTY);
    }
}
