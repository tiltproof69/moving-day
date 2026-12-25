package com.marvvinekk.movingday.core.plan;

import java.util.Locale;

public enum ItemAction {
    WARN,
    PARCEL,
    SWAP,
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
