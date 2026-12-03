package bot.shared.util.work;

import bot.shared.util.ViewportHelper;
import works.lysenko.util.spec.Level;
import works.lysenko.util.test.Checklist;

import java.nio.file.Files;
import java.nio.file.Paths;

import static works.lysenko.Base.log;
import static works.lysenko.Base.section;
import static works.lysenko.util.chrs.____.DONE;
import static works.lysenko.util.data.enums.Ansi.bb;
import static works.lysenko.util.data.strs.Bind.b;
import static works.lysenko.util.spec.Layout.Paths._GRIDS_;

/**
 * Preflight lifecycle hook configuring responsive viewport and verifying grid expectations.
 */
public class Preflight implements Runnable {

    @Override
    public final void run() {

        section(getClass().getSimpleName());
        ViewportHelper.configureViewport();
        if (Files.isDirectory(Paths.get(_GRIDS_))) {
            new Checklist().run();
        }
        log(Level.none, bb(b(getClass().getSimpleName(), DONE)), false);
    }
}
