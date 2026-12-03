package bot.shared.util.spec;

import works.lysenko.util.apis._PropEnum;

import static works.lysenko.util.data.strs.Swap.s;
import static works.lysenko.util.lang.word.F.FALSE;

@SuppressWarnings({"MissingJavadoc", "OverloadedVarargsMethod", "Singleton"})
public enum PropEnum implements _PropEnum {

    _DUMMY(Boolean.class, FALSE),
    _VIEWPORT_DESKTOP_SIZE(String.class, "1920x1080"),
    _VIEWPORT_MODE(String.class, "desktop"),
    _VIEWPORT_NARROW_PRESETS(String.class, "390x844,430x932,768x1024"),
    _VIEWPORT_NARROW_PROBABILITY(Double.class, "0.35");

    private final Class<?> type;
    private final String defaultValue;

    PropEnum(final Class<?> type, final String defaultStringValue) {

        this.type = type;
        defaultValue = defaultStringValue;
    }

    PropEnum(final Class<?> type, final char defaultCharValue) {

        this.type = type;
        defaultValue = s(defaultCharValue);
    }

    PropEnum(final Class<?> type, final char... defaultChars) {

        this.type = type;
        defaultValue = new String(defaultChars);
    }

    @Override
    public String defaultValue() {

        return defaultValue;
    }

    @Override
    public Class<?> type() {

        return type;
    }
}
