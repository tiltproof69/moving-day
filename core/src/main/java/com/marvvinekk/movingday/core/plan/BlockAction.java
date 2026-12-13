package com.marvvinekk.movingday.core.plan;

import java.util.Locale;

/** What happens to placed blocks of a leaving entry (SPEC 4.1). */
public enum BlockAction {
    /** Warn only, never touch the block. Default for blocks without a block entity. */
    WARN,
    /** Extract contents into a Moving Crate, keep the rest in a block parcel. Default for block entities. */
    PACK,
    /** No extraction: the whole block (state + data) becomes one block parcel. */
    SEAL;

    public static BlockAction parse(String s) {
        if (s == null) {
            return null;
        }
        for (BlockAction a : values()) {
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
