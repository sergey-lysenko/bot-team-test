package bot.shared.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates that human-facing comma-separated lists in Bot Team UI render with a space
 * after every comma ({@code ", "}) rather than raw technical concatenation ({@code ","}).
 * <p>
 * Pure utility so both live read-only scenarios and {@code SuiteGuardrailTest} unit tests
 * enforce the exact same contract while ignoring numeric thousands separators (e.g. {@code 1,234}).
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record ListFormattingValidator() {

    private static final Pattern TIGHT_COMMA = Pattern.compile("(?<=[^\\s,]),(?=[^\\s,])");
    private static final int SNIPPET_RADIUS = 28;

    /**
     * Returns a list of offending tight-comma snippets found in {@code text}, or an empty list
     * when every non-numeric comma is followed by whitespace.
     */
    public static List<String> findTightCommas(final String text) {

        final List<String> offenders = new ArrayList<>();
        if (null == text || text.isBlank()) {
            return offenders;
        }
        final Matcher matcher = TIGHT_COMMA.matcher(text);
        while (matcher.find()) {
            final int idx = matcher.start();
            final char before = text.charAt(idx - 1);
            final char after = text.charAt(idx + 1);
            if (Character.isDigit(before) && Character.isDigit(after)) {
                continue;
            }
            final int start = Math.max(0, idx - SNIPPET_RADIUS);
            final int end = Math.min(text.length(), idx + 1 + SNIPPET_RADIUS);
            final String prefix = start > 0 ? "..." : "";
            final String suffix = end < text.length() ? "..." : "";
            offenders.add(prefix + text.substring(start, end).trim() + suffix);
        }
        return offenders;
    }

    /**
     * Checks {@code text} under a human-readable {@code surfaceLabel} and appends formatted
     * violation descriptions to {@code violations}.
     */
    public static void collectViolations(
            final String surfaceLabel, final String text, final List<String> violations) {

        final List<String> offenders = findTightCommas(text);
        for (final String snippet : offenders) {
            violations.add(surfaceLabel + " -> '" + snippet + "'");
        }
    }

    /**
     * Formats collected violations into a deterministic, known-issue-matchable failure message.
     */
    public static String formatFailureMessage(final String scope, final List<String> violations) {

        return "Comma-separated list missing space after comma in " + scope + ": " + String.join(" | ", violations);
    }
}
