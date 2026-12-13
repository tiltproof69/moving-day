package com.marvvinekk.movingday.core.plan;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What a leaving entry matches: {@code mod:<namespace>}, {@code item:<id>}, {@code block:<id>} or
 * {@code tag:<item-or-block tag>} (a leading {@code #} on the tag is tolerated).
 */
public record Match(Kind kind, String value) {
    public enum Kind {
        MOD, ITEM, BLOCK, TAG;

        /** Higher = more specific; used when several entries match the same thing. */
        public int specificity() {
            switch (this) {
                case ITEM:
                case BLOCK:
                    return 3;
                case TAG:
                    return 2;
                default:
                    return 1;
            }
        }
    }

    public static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]{1,64}");
    public static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,256}");

    /** Parses a match string, or returns null if it is malformed. */
    public static Match parse(String text) {
        if (text == null) {
            return null;
        }
        int colon = text.indexOf(':');
        if (colon <= 0) {
            return null;
        }
        String prefix = text.substring(0, colon).trim().toLowerCase(Locale.ROOT);
        String value = text.substring(colon + 1).trim();
        switch (prefix) {
            case "mod":
                return NAMESPACE.matcher(value).matches() ? new Match(Kind.MOD, value) : null;
            case "item":
                return isId(value) ? new Match(Kind.ITEM, value) : null;
            case "block":
                return isId(value) ? new Match(Kind.BLOCK, value) : null;
            case "tag":
                if (value.startsWith("#")) {
                    value = value.substring(1);
                }
                return isId(value) ? new Match(Kind.TAG, value) : null;
            default:
                return null;
        }
    }

    public static boolean isId(String value) {
        return value != null && RESOURCE_ID.matcher(value).matches();
    }

    public static String namespaceOf(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? "minecraft" : id.substring(0, colon);
    }

    /** The namespace (mod id) this entry is about; for tags, the tag's namespace. */
    public String namespace() {
        return kind == Kind.MOD ? value : namespaceOf(value);
    }

    @Override
    public String toString() {
        return kind.name().toLowerCase(Locale.ROOT) + ":" + value;
    }
}
