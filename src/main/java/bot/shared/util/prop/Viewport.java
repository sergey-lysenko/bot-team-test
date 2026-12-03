package bot.shared.util.prop;

import static bot.shared.util.spec.PropEnum._VIEWPORT_DESKTOP_SIZE;
import static bot.shared.util.spec.PropEnum._VIEWPORT_MODE;
import static bot.shared.util.spec.PropEnum._VIEWPORT_NARROW_PRESETS;
import static bot.shared.util.spec.PropEnum._VIEWPORT_NARROW_PROBABILITY;

/**
 * Responsive viewport configuration properties resolved from {@link bot.shared.util.spec.PropEnum}.
 */
@SuppressWarnings({"MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record Viewport() {

    public static final String desktopSize = _VIEWPORT_DESKTOP_SIZE.get();
    public static final String mode = _VIEWPORT_MODE.get();
    public static final String narrowPresets = _VIEWPORT_NARROW_PRESETS.get();
    public static final double narrowProbability = _VIEWPORT_NARROW_PROBABILITY.get();
}
