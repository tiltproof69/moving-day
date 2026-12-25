package com.marvvinekk.movingday.core.plan;

import java.util.Locale;

public enum BlockAction {
    WARN,
    PACK,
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
