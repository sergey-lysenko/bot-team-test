package bot;

import static bot.shared.util.Agenda.*;
import static works.lysenko.base.test.Routines.*;

/**
 * Entry point responsible for executing {@code bot-team-test} automation suites.
 */
public record BotRunner() {

    /**
     * Launches the {@code bot-framework} test workflow.
     *
     * @param args ignored command line arguments.
     */
    public static void main(final String[] args) {

        run(workflow);
    }
}
