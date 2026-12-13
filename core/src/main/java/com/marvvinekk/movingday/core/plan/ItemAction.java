package com.marvvinekk.movingday.core.plan;

import java.util.Locale;

/** What happens to items of a leaving entry (SPEC 4.1). */
public enum ItemAction {
    WARN,
    /** Default: wrap the stack into a parcel. */
    PARCEL,
    /** Replace with {@code replacement}, same count, components not copied. */
    SWAP,
    /** Leave the item as it is (reported only). */
    KEEP;

    public static ItemAction parse(String s) {
        if (s == null) {
            return null;
        }
        for (ItemAction a : values()) {
            if (a.name().equalsIgnoreCase(s.trim())) {
                return a;
            }
        }
        return null;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
