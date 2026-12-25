package com.marvvinekk.movingday.core.parcel;

import java.util.Locale;

public enum ParcelState {
    SEALED, OPENING, OPENED;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ParcelState parse(Object o) {
        if (!(o instanceof String)) {
            return null;
        }
        for (ParcelState s : values()) {
            if (s.id().equals(o)) {
                return s;
            }
        }
        return null;
    }
}
