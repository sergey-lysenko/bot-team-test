package bot.shared.util;

import bot.shared.util.prop.Viewport;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import works.lysenko.Base;
import works.lysenko.util.spec.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import static bot.shared.util.DataKeys.VIEWPORT_HEIGHT;
import static bot.shared.util.DataKeys.VIEWPORT_MODE;
import static bot.shared.util.DataKeys.VIEWPORT_NARROW;
import static bot.shared.util.DataKeys.VIEWPORT_WIDTH;
import static works.lysenko.Base.log;
import static works.lysenko.util.data.enums.Ansi.yb;

/**
 * Configures and inspects the browser viewport dimensions so runs can execute in desktop or
 * narrow (mobile-like) responsive modes.
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record ViewportHelper() {

    /** Matches Vaadin AppLayout overlay-drawer responsive breakpoint. */
    public static final int NARROW_BREAKPOINT_PX = 900;

    private static final int MIN_DIM_PX = 320;
    private static final int MAX_DIM_PX = 3840;
    private static final Dimension DEFAULT_DESKTOP = new Dimension(1920, 1080);
    private static final List<Dimension> DEFAULT_NARROW_PRESETS = List.of(
            new Dimension(390, 844),
            new Dimension(430, 932),
            new Dimension(768, 1024)
    );

    public record ViewportSelection(String label, Dimension size, boolean narrow) {
    }

    public static ViewportSelection configureViewport() {

        final ViewportSelection selection = resolveSelection(
                resolveEffectiveMode(),
                Viewport.narrowProbability,
                Viewport.narrowPresets,
                Viewport.desktopSize,
                ThreadLocalRandom.current().nextDouble(),
                ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE)
        );

        final WebDriver wd = null != Base.exec ? Base.exec.wd() : null;
        if (null == wd) {
            return selection;
        }

        final Dimension target = selection.size();
        wd.manage().window().setSize(target);

        final Dimension inner = readInnerSize(wd);
        if (null != inner && (inner.getWidth() != target.getWidth() || inner.getHeight() != target.getHeight())) {
            final int deltaW = target.getWidth() - inner.getWidth();
            final int deltaH = target.getHeight() - inner.getHeight();
            if (Math.abs(deltaW) <= 120 && Math.abs(deltaH) <= 200) {
                final int adjustedW = clamp(target.getWidth() + deltaW);
                final int adjustedH = clamp(target.getHeight() + deltaH);
                wd.manage().window().setSize(new Dimension(adjustedW, adjustedH));
            }
        }

        final Dimension actual = readInnerSize(wd);
        final int actualW = null != actual ? actual.getWidth() : target.getWidth();
        final int actualH = null != actual ? actual.getHeight() : target.getHeight();
        final boolean actualNarrow = actualW <= NARROW_BREAKPOINT_PX;

        if (null != Base.exec.data) {
            Base.exec.data.put(VIEWPORT_MODE, selection.label());
            Base.exec.data.put(VIEWPORT_WIDTH, actualW);
            Base.exec.data.put(VIEWPORT_HEIGHT, actualH);
            Base.exec.data.put(VIEWPORT_NARROW, actualNarrow);
        }

        log(Level.none, "Viewport configured: mode=" + yb(selection.label())
                + ", requested=" + yb(target.getWidth() + "x" + target.getHeight())
                + ", actual=" + yb(actualW + "x" + actualH)
                + ", narrow=" + yb(String.valueOf(actualNarrow)), false);

        if (actualNarrow || target.getWidth() != DEFAULT_DESKTOP.getWidth() || target.getHeight() != DEFAULT_DESKTOP.getHeight()) {
            Base.exec.createScaler();
        }
        return new ViewportSelection(selection.label(), new Dimension(actualW, actualH), actualNarrow);
    }

    public static boolean isNarrow() {

        if (null != Base.exec && null != Base.exec.wd()) {
            final Dimension inner = readInnerSize(Base.exec.wd());
            if (null != inner && inner.getWidth() > 0) {
                return inner.getWidth() <= NARROW_BREAKPOINT_PX;
            }
        }
        if (null != Base.exec && null != Base.exec.data) {
            return Boolean.parseBoolean(Base.exec.data.getString(VIEWPORT_NARROW, "false"));
        }
        return false;
    }

    public static int currentInnerWidth() {

        if (null != Base.exec && null != Base.exec.wd()) {
            final Dimension inner = readInnerSize(Base.exec.wd());
            if (null != inner) {
                return inner.getWidth();
            }
        }
        return -1;
    }

    public static ViewportSelection resolveSelection(
            final String rawMode,
            final double narrowProbability,
            final String rawPresets,
            final String rawDesktopSize,
            final double probabilityRoll,
            final int presetSeed) {

        final String mode = null == rawMode ? "desktop" : rawMode.trim().toLowerCase(Locale.ROOT);
        final Dimension desktop = parseDimension(rawDesktopSize, DEFAULT_DESKTOP);
        final List<Dimension> presets = parsePresets(rawPresets);

        final Dimension explicit = parseDimension(mode, null);
        if (null != explicit) {
            return new ViewportSelection("custom", explicit, explicit.getWidth() <= NARROW_BREAKPOINT_PX);
        }

        if ("narrow".equals(mode) || "mobile".equals(mode)) {
            final Dimension chosen = presets.get(Math.floorMod(presetSeed, presets.size()));
            return new ViewportSelection("narrow", chosen, chosen.getWidth() <= NARROW_BREAKPOINT_PX);
        }

        if ("random".equals(mode)) {
            final double clampedProb = Math.max(0.0, Math.min(1.0, narrowProbability));
            if (probabilityRoll < clampedProb) {
                final Dimension chosen = presets.get(Math.floorMod(presetSeed, presets.size()));
                return new ViewportSelection("random-narrow", chosen, chosen.getWidth() <= NARROW_BREAKPOINT_PX);
            }
            return new ViewportSelection("random-desktop", desktop, desktop.getWidth() <= NARROW_BREAKPOINT_PX);
        }

        return new ViewportSelection("desktop", desktop, desktop.getWidth() <= NARROW_BREAKPOINT_PX);
    }

    public static Dimension parseDimension(final String spec, final Dimension fallback) {

        if (null == spec || spec.isBlank()) {
            return fallback;
        }
        final String normalized = spec.trim().toLowerCase(Locale.ROOT);
        final int sep = normalized.indexOf('x');
        if (sep <= 0 || sep >= normalized.length() - 1) {
            return fallback;
        }
        try {
            final int w = Integer.parseInt(normalized.substring(0, sep).trim());
            final int h = Integer.parseInt(normalized.substring(sep + 1).trim());
            if (w >= MIN_DIM_PX && w <= MAX_DIM_PX && h >= MIN_DIM_PX && h <= MAX_DIM_PX) {
                return new Dimension(w, h);
            }
        } catch (final NumberFormatException ignored) {
            // Fall through to fallback
        }
        return fallback;
    }

    public static List<Dimension> parsePresets(final String rawPresets) {

        final List<Dimension> parsed = new ArrayList<>();
        if (null != rawPresets && !rawPresets.isBlank()) {
            for (final String token : rawPresets.split("[,;\\s]+")) {
                final Dimension dim = parseDimension(token, null);
                if (null != dim) {
                    parsed.add(dim);
                }
            }
        }
        return parsed.isEmpty() ? DEFAULT_NARROW_PRESETS : List.copyOf(parsed);
    }

    private static int clamp(final int value) {

        return Math.max(MIN_DIM_PX, Math.min(MAX_DIM_PX, value));
    }

    private static Dimension readInnerSize(final WebDriver wd) {

        if (!(wd instanceof final JavascriptExecutor js)) {
            return null;
        }
        final Object raw = js.executeScript("return [window.innerWidth || 0, window.innerHeight || 0];");
        if (raw instanceof final List<?> list && list.size() >= 2
                && list.get(0) instanceof final Number w
                && list.get(1) instanceof final Number h) {
            return new Dimension(w.intValue(), h.intValue());
        }
        return null;
    }

    private static String resolveEffectiveMode() {

        final String sysProp = System.getProperty("viewport");
        if (null != sysProp && !sysProp.isBlank()) {
            return sysProp.trim();
        }
        final String env = System.getenv("VIEWPORT");
        if (null != env && !env.isBlank()) {
            return env.trim();
        }
        return Viewport.mode;
    }
}
