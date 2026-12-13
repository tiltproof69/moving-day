package com.marvvinekk.movingday.core.parcel;

import java.util.Locale;

/** Ledger states (SPEC 4.6). Only SEALED parcels may be opened. */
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
