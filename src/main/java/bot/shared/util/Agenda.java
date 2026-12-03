package bot.shared.util;

import bot.shared.util.spec.PropEnum;
import bot.shared.util.work.Postflight;
import bot.shared.util.work.Preflight;
import bot.shared.util.work.Specifics;
import bot.shared.util.work.Status;
import works.lysenko.util.data.records.test.Workflow;

import java.util.List;

/**
 * Workflow wiring connecting Preflight, Status, Specifics, Postflight, and custom properties.
 */
@SuppressWarnings("StaticMethodOnlyUsedInOneClass")
public record Agenda() {

    public static final Workflow workflow = new Workflow(
            Preflight.class,
            Status.class,
            Specifics.class,
            Postflight.class,
            List.of(PropEnum.class));
}
