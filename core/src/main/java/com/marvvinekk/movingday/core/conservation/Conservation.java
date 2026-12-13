package com.marvvinekk.movingday.core.conservation;

/**
 * The conservation invariant of SPEC 4.5 step 3: snapshot {@code S} must equal extracted {@code E} plus remaining
 * {@code R}, compared as multisets of canonical stack keys. Anything else means items appeared or vanished and the
 * block must be rolled back.
 */
public final class Conservation {
    /** {@code missing} = in S but not in E+R (lost); {@code extra} = in E+R but not in S (duplicated). */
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
