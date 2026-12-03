package bot.shared.util;

import bot.shared.View;
import bot.shared.VisualGrid;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.WebElement;
import works.lysenko.Base;
import works.lysenko.tree.Core;
import works.lysenko.util.apis.grid.g._GridProperties;
import works.lysenko.util.data.type.sets.GridValidationResults;
import works.lysenko.util.func.imgs.BufferedImages;
import works.lysenko.util.func.imgs.Grid;
import works.lysenko.util.grid.Theme;
import works.lysenko.util.grid.validation.Check;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

import static works.lysenko.util.func.core.Assertions.assertTrue;

/**
 * Grid-based visual validation helper built on {@code framework-grid} {@link Theme} palettes.
 * Set {@code -DvisualGrid=false} (or {@code VISUAL_GRID=false}) to bypass visual checks during
 * targeted functional debugging.
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record VisualHelper() {

    public static final String DEFAULT_THEME = "terminal-dark";
    public static final List<String> BUILTIN_THEMES = List.of(DEFAULT_THEME);

    private static final String GRIDS_CLASSPATH_PREFIX = "grids/";
    private static final String GRID_SUFFIX = ".grid";

    public static String detectActiveTheme() {

        if (null != Base.exec && Base.exec.wd() instanceof final JavascriptExecutor js) {
            try {
                final Object attr = js.executeScript("return document.documentElement.getAttribute('data-ui-theme');");
                if (attr instanceof final String raw && !raw.isBlank()) {
                    final String normalized = normalizeTheme(raw);
                    if (isThemeAvailable(normalized)) {
                        return normalized;
                    }
                }
            } catch (final WebDriverException ignored) {
                // Fall back to default theme
            }
        }
        return DEFAULT_THEME;
    }

    public static boolean isBaselineAvailable(final String theme, final VisualGrid grid) {

        return null != grid
                && isThemeAvailable(theme)
                && isGridAvailable(grid.key());
    }

    public static boolean isEnabled() {

        final String prop = System.getProperty("visualGrid");
        if (null != prop && !prop.isBlank()) {
            return !"false".equalsIgnoreCase(prop.trim());
        }
        final String env = System.getenv("VISUAL_GRID");
        if (null != env && !env.isBlank()) {
            return !"false".equalsIgnoreCase(env.trim());
        }
        return true;
    }

    public static boolean isGridAvailable(final String gridKey) {

        if (null == gridKey || gridKey.isBlank()) {
            return false;
        }
        if (_GridProperties.isGridDefined(gridKey)) {
            return true;
        }
        final String resourcePath = GRIDS_CLASSPATH_PREFIX + gridKey + GRID_SUFFIX;
        final ClassLoader contextCl = Thread.currentThread().getContextClassLoader();
        if (null != contextCl && null != contextCl.getResource(resourcePath)) {
            return true;
        }
        return null != VisualHelper.class.getClassLoader().getResource(resourcePath);
    }

    public static boolean isThemeAvailable(final String theme) {

        return Theme.isDefined(normalizeTheme(theme));
    }

    public static String normalizeTheme(final String rawTheme) {

        if (null == rawTheme || rawTheme.isBlank()) {
            return DEFAULT_THEME;
        }
        final String cleaned = rawTheme.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        return cleaned.isEmpty() ? DEFAULT_THEME : cleaned;
    }

    public static void verifyElement(final Core scenario, final String locator, final VisualGrid grid) {

        if (!isReady(grid)) {
            return;
        }
        if (!scenario.isPresent(locator, Duration.ZERO)) {
            Base.logDebug("Skipping visual element check '" + grid.key() + "' — locator not present: " + locator);
            return;
        }
        verifyElement(scenario, scenario.find(locator), grid);
    }

    public static void verifyElement(final Core scenario, final WebElement element, final VisualGrid grid) {

        if (!isReady(grid) || null == element) {
            return;
        }
        UiHelper.waitForIdle(scenario);
        final Theme activeTheme = Theme.of(detectActiveTheme());
        if (null == activeTheme || !isGridAvailable(grid.key())) {
            Base.logDebug("Skipping visual grid '" + grid.key() + "' — palette or grid unavailable");
            return;
        }
        if (!UiHelper.isWithinViewport(element)) {
            UiHelper.scrollIntoView(element);
        }
        final BufferedImage image = captureElementImage(element);
        assertGrid(grid.key(), activeTheme, image);
    }

    public static void verifyView(final Core scenario, final View view) {

        final VisualGrid grid = VisualGrid.forView(view);
        if (null != grid) {
            verifyViewport(scenario, grid);
        }
    }

    public static void verifyViewport(final Core scenario, final VisualGrid grid) {

        if (!isReady(grid)) {
            return;
        }
        UiHelper.waitForIdle(scenario);
        final Theme activeTheme = Theme.of(detectActiveTheme());
        if (null == activeTheme || !isGridAvailable(grid.key())) {
            Base.logDebug("Skipping visual grid '" + grid.key() + "' — palette or grid unavailable");
            return;
        }
        final BufferedImage image = BufferedImages.getBufferedImage();
        assertGrid(grid.key(), activeTheme, image);
    }

    private static void assertGrid(final String gridKey, final Theme theme, final BufferedImage image) {

        assertTrue(null != image, "Failed to capture screenshot for visual grid '" + gridKey + "' (theme='" + theme.name() + "')");
        final GridValidationResults results = Grid.test(Check.image(image, gridKey, theme));
        assertTrue(null != results && results.isPassed(),
                "Visual grid validation failed for '" + gridKey + "' (theme='" + theme.name() + "'): "
                        + (null == results ? "null" : results.render()));
    }

    private static BufferedImage captureElementImage(final WebElement element) {

        try {
            final byte[] bytes = element.getScreenshotAs(OutputType.BYTES);
            if (null != bytes && bytes.length > 0) {
                final BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
                if (null != img && img.getWidth() > 0 && img.getHeight() > 0) {
                    return img;
                }
            }
        } catch (final WebDriverException | IOException ignored) {
            // Fall back to viewport crop via framework-grid helper
        }
        return BufferedImages.getBufferedImage(element);
    }

    private static boolean isReady(final VisualGrid grid) {

        if (null == grid || !isEnabled() || null == Base.exec || null == Base.exec.wd()) {
            return false;
        }
        if (ViewportHelper.isNarrow() && !isNarrowGridEnabled()) {
            Base.logDebug("Skipping desktop visual grid '" + grid.key()
                    + "' in narrow viewport (" + ViewportHelper.currentInnerWidth() + "px)");
            return false;
        }
        return true;
    }

    private static boolean isNarrowGridEnabled() {

        final String prop = System.getProperty("visualGridNarrow");
        if (null != prop && !prop.isBlank()) {
            return "true".equalsIgnoreCase(prop.trim());
        }
        final String env = System.getenv("VISUAL_GRID_NARROW");
        return null != env && "true".equalsIgnoreCase(env.trim());
    }
}
