package bot.shared;

/**
 * Catalog of grid-based visual validation checkpoints across the {@code bot-team-test} suite.
 * <p>
 * Each constant maps 1:1 to a {@code .grid} expectation file at
 * {@code src/main/resources/grids/<key>.grid}, resolved against
 * {@code src/main/resources/themes/<theme>.colours}. Enforced at build time by
 * {@code SuiteGuardrailTest}.
 */
@SuppressWarnings("MissingJavadoc")
public enum VisualGrid {

    WORKSPACE("workspace", View.WORKSPACE),
    MEETING_ROOM("meeting-room", View.MEETING_ROOM),
    PEOPLE("people", View.PEOPLE),
    TEAM_ADMIN("team-admin", View.TEAM_ADMIN),
    ARCHIVE("archive", View.ARCHIVE),
    RUNS("runs", View.RUNS),
    STORAGE("storage", View.STORAGE),
    SETTINGS("settings", View.SETTINGS);

    private final String key;
    private final View view;

    VisualGrid(final String key, final View view) {

        this.key = key;
        this.view = view;
    }

    public String key() {

        return key;
    }

    public View view() {

        return view;
    }

    public static VisualGrid forView(final View view) {

        if (null == view) {
            return null;
        }
        for (final VisualGrid grid : values()) {
            if (grid.view == view) {
                return grid;
            }
        }
        return null;
    }
}
