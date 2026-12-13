package com.marvvinekk.movingday.core.plan;

import java.util.regex.Pattern;

/** Pack version strings ("5.3", "6.0.1", "1.2-beta"): validation and ordering. */
public final class Versions {
    public static final Pattern VALID = Pattern.compile("[0-9A-Za-z][0-9A-Za-z._+-]{0,31}");

    private Versions() {
    }

    public static boolean isValid(String v) {
        return v != null && VALID.matcher(v).matches();
    }

    /**
     * Compares dot/dash separated versions part by part; numeric parts numerically, others as text. A version
     * with a pre-release suffix sorts before the plain version ("6.0-beta" &lt; "6.0").
     */
    public static int compare(String a, String b) {
        String[] pa = stripBuild(a).split("\\.");
        String[] pb = stripBuild(b).split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            String x = i < pa.length ? pa[i] : "0";
            String y = i < pb.length ? pb[i] : "0";
            int c = comparePart(x, y);
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    /** Build metadata ("+build.5") never affects ordering (semver rule). */
    private static String stripBuild(String v) {
        int plus = v.indexOf('+');
        return plus < 0 ? v : v.substring(0, plus);
    }

    private static int comparePart(String x, String y) {
        String[] xs = x.split("-", 2);
        String[] ys = y.split("-", 2);
        int c = compareAtom(xs[0], ys[0]);
        if (c != 0) {
            return c;
        }
        boolean xPre = xs.length > 1;
        boolean yPre = ys.length > 1;
        if (xPre != yPre) {
            return xPre ? -1 : 1;
        }
        return xPre ? compareAtom(xs[1], ys[1]) : 0;
    }

    private static int compareAtom(String x, String y) {
        boolean xn = x.chars().allMatch(Character::isDigit) && !x.isEmpty();
        boolean yn = y.chars().allMatch(Character::isDigit) && !y.isEmpty();
        if (xn && yn) {
            String xs = x.replaceFirst("^0+(?=.)", "");
            String ys = y.replaceFirst("^0+(?=.)", "");
            return xs.length() != ys.length() ? Integer.compare(xs.length(), ys.length()) : xs.compareTo(ys);
        }
        if (xn != yn) {
            return xn ? 1 : -1;
        }
        return x.compareToIgnoreCase(y);
    }
}
