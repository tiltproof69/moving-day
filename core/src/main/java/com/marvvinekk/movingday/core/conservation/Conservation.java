package com.marvvinekk.movingday.core.conservation;

public final class Conservation {
    public record Result(boolean ok, Multiset missing, Multiset extra) {
    }

    private Conservation() {
    }

    public static Result check(Multiset snapshot, Multiset extracted, Multiset remaining) {
        Multiset after = extracted.copy().addAll(remaining);
        Multiset missing = snapshot.minusPositive(after);
        Multiset extra = after.minusPositive(snapshot);
        return new Result(missing.isEmpty() && extra.isEmpty(), missing, extra);
    }
}
