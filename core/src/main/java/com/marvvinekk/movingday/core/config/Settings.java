package com.marvvinekk.movingday.core.config;

import com.marvvinekk.movingday.core.io.AtomicFiles;
import com.marvvinekk.movingday.core.json.Json;
import com.marvvinekk.movingday.core.json.JsonException;
import com.marvvinekk.movingday.core.plan.Match;
import com.marvvinekk.movingday.core.plan.Problem;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** {@code config/movingday/settings.json} (SPEC 4.10). Out-of-range values are clamped and reported. */
public record Settings(int playerRadius, int maxRadius, int tickBudgetMs, int maxBlocksPerTick, double minTps,
                       String parcelBaseItem, int parcelInlineLimitBytes, int reminderCooldownMinutes,
                       boolean allowPlayerHere, boolean simulateBreakEvent, boolean requireBackupConfirm,
                       boolean debugLog) {
    public static final int MAX_INLINE_LIMIT = 256 * 1024;

    public static final Settings DEFAULTS = new Settings(6, 32, 2, 16, 18.0, "minecraft:structure_block",
            16 * 1024, 60, true, true, true, false);

    public record Result(Settings settings, List<Problem> problems) {
    }

    public Map<String, Object> toJson() {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("playerRadius", (long) playerRadius);
        o.put("maxRadius", (long) maxRadius);
        o.put("tickBudgetMs", (long) tickBudgetMs);
        o.put("maxBlocksPerTick", (long) maxBlocksPerTick);
        o.put("minTps", minTps);
        o.put("parcelBaseItem", parcelBaseItem);
        o.put("parcelInlineLimitBytes", (long) parcelInlineLimitBytes);
        o.put("reminderCooldownMinutes", (long) reminderCooldownMinutes);
        o.put("allowPlayerHere", allowPlayerHere);
        o.put("simulateBreakEvent", simulateBreakEvent);
        o.put("requireBackupConfirm", requireBackupConfirm);
        o.put("debugLog", debugLog);
        return o;
    }

    /** Loads the file, or writes the defaults if it does not exist. */
    public static Result loadOrCreate(Path file) throws IOException {
        if (!Files.exists(file)) {
            AtomicFiles.writeString(file, Json.writePretty(DEFAULTS.toJson()), false);
            return new Result(DEFAULTS, List.of());
        }
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    @SuppressWarnings("unchecked")
    public static Result parse(String text) {
        List<Problem> problems = new ArrayList<>();
        Map<String, Object> o;
        try {
            Object root = Json.parseLenient(text);
            if (!(root instanceof Map)) {
                problems.add(Problem.error("", "movingday.plan.problem.wrong_type", "object"));
                return new Result(DEFAULTS, problems);
            }
            o = (Map<String, Object>) root;
        } catch (JsonException e) {
            problems.add(Problem.error("", "movingday.plan.problem.json_syntax", e.getMessage()));
            return new Result(DEFAULTS, problems);
        }
        Settings d = DEFAULTS;
        for (String k : o.keySet()) {
            if (!d.toJson().containsKey(k)) {
                problems.add(Problem.warning(k, "movingday.plan.problem.unknown_key", k));
            }
        }
        String base = str(o, "parcelBaseItem", d.parcelBaseItem, problems);
        if (!Match.isId(base)) {
            problems.add(Problem.error("parcelBaseItem", "movingday.plan.problem.bad_id", base));
            base = d.parcelBaseItem;
        }
        int maxRadius = integer(o, "maxRadius", d.maxRadius, 1, 128, problems);
        return new Result(new Settings(
                integer(o, "playerRadius", d.playerRadius, 1, maxRadius, problems),
                maxRadius,
                integer(o, "tickBudgetMs", d.tickBudgetMs, 1, 40, problems),
                integer(o, "maxBlocksPerTick", d.maxBlocksPerTick, 1, 256, problems),
                number(o, "minTps", d.minTps, 0, 20, problems),
                base,
                integer(o, "parcelInlineLimitBytes", d.parcelInlineLimitBytes, 1024, MAX_INLINE_LIMIT, problems),
                integer(o, "reminderCooldownMinutes", d.reminderCooldownMinutes, 1, 10080, problems),
                bool(o, "allowPlayerHere", d.allowPlayerHere, problems),
                bool(o, "simulateBreakEvent", d.simulateBreakEvent, problems),
                bool(o, "requireBackupConfirm", d.requireBackupConfirm, problems),
                bool(o, "debugLog", d.debugLog, problems)), problems);
    }

    private static int integer(Map<String, Object> o, String k, int dflt, int min, int max, List<Problem> p) {
        if (!o.containsKey(k)) {
            return dflt;
        }
        Object v = o.get(k);
        if (!(v instanceof Long)) {
            p.add(Problem.error(k, "movingday.plan.problem.wrong_type", "integer"));
            return dflt;
        }
        long n = (Long) v;
        if (n < min || n > max) {
            p.add(Problem.warning(k, "movingday.plan.problem.out_of_range", String.valueOf(n), String.valueOf(min),
                    String.valueOf(max)));
            return (int) Math.max(min, Math.min(max, n));
        }
        return (int) n;
    }

    private static double number(Map<String, Object> o, String k, double dflt, double min, double max, List<Problem> p) {
        if (!o.containsKey(k)) {
            return dflt;
        }
        Object v = o.get(k);
        if (!(v instanceof Number)) {
            p.add(Problem.error(k, "movingday.plan.problem.wrong_type", "number"));
            return dflt;
        }
        double n = ((Number) v).doubleValue();
        if (n < min || n > max) {
            p.add(Problem.warning(k, "movingday.plan.problem.out_of_range", String.valueOf(n), String.valueOf(min),
                    String.valueOf(max)));
            return Math.max(min, Math.min(max, n));
        }
        return n;
    }

    private static boolean bool(Map<String, Object> o, String k, boolean dflt, List<Problem> p) {
        if (!o.containsKey(k)) {
            return dflt;
        }
        if (o.get(k) instanceof Boolean) {
            return (Boolean) o.get(k);
        }
        p.add(Problem.error(k, "movingday.plan.problem.wrong_type", "boolean"));
        return dflt;
    }

    private static String str(Map<String, Object> o, String k, String dflt, List<Problem> p) {
        if (!o.containsKey(k)) {
            return dflt;
        }
        if (o.get(k) instanceof String) {
            return (String) o.get(k);
        }
        p.add(Problem.error(k, "movingday.plan.problem.wrong_type", "string"));
        return dflt;
    }
}
