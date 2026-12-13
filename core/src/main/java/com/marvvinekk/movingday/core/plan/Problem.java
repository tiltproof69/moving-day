package com.marvvinekk.movingday.core.plan;

import java.util.List;

/**
 * A validation finding. {@code key} is a translation key (see {@code assets/movingday/lang}); {@code args} fill
 * its {@code %s} placeholders. {@code path} points into the JSON, e.g. {@code leaving[2].replacement}.
 */
public record Problem(Severity severity, String path, String key, List<String> args) {
    public enum Severity {
        ERROR, WARNING, INFO
    }

    public static Problem error(String path, String key, String... args) {
        return new Problem(Severity.ERROR, path, key, List.of(args));
    }

    public static Problem warning(String path, String key, String... args) {
        return new Problem(Severity.WARNING, path, key, List.of(args));
    }

    public static Problem info(String path, String key, String... args) {
        return new Problem(Severity.INFO, path, key, List.of(args));
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }
}
