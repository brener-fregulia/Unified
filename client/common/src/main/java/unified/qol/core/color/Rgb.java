package unified.qol.core.color;

import java.util.Locale;
import java.util.OptionalInt;

/** Opaque 24-bit RGB colors as plain ints (0xRRGGBB), their hexadecimal text and their ARGB form for drawing. */
public final class Rgb {
    public static final int MAX = 0xFFFFFF;

    private Rgb() {
    }

    /**
     * Parses {@code #RRGGBB}, {@code RRGGBB}, {@code #RGB} or {@code RGB}, ignoring case and surrounding spaces. Anything
     * else, including alpha, is rejected.
     */
    public static OptionalInt parseHex(String text) {
        if (text == null) {
            return OptionalInt.empty();
        }
        String s = text.strip();
        if (s.startsWith("#")) {
            s = s.substring(1);
        }
        if (s.length() == 3) {
            StringBuilder wide = new StringBuilder(6);
            for (char c : s.toCharArray()) {
                wide.append(c).append(c);
            }
            s = wide.toString();
        }
        if (s.length() != 6) {
            return OptionalInt.empty();
        }
        for (char c : s.toCharArray()) {
            if (Character.digit(c, 16) < 0) {
                return OptionalInt.empty();
            }
        }
        return OptionalInt.of(Integer.parseInt(s, 16));
    }

    /** {@code #RRGGBB}, upper case. */
    public static String hex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & MAX);
    }

    /** The opaque ARGB value used for drawing. */
    public static int argb(int rgb) {
        return 0xFF000000 | (rgb & MAX);
    }

    public static int red(int rgb) {
        return (rgb >> 16) & 0xFF;
    }

    public static int green(int rgb) {
        return (rgb >> 8) & 0xFF;
    }

    public static int blue(int rgb) {
        return rgb & 0xFF;
    }

    /** Components are clamped to 0–255. */
    public static int of(int red, int green, int blue) {
        return clamp(red) << 16 | clamp(green) << 8 | clamp(blue);
    }

    public static boolean valid(int rgb) {
        return rgb >= 0 && rgb <= MAX;
    }

    private static int clamp(int c) {
        return Math.max(0, Math.min(255, c));
    }
}
