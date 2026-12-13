package com.marvvinekk.movingday.core.plan;

import com.marvvinekk.movingday.core.json.Json;
import com.marvvinekk.movingday.core.json.JsonException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reads plan JSON into a {@link Plan}, applying the same structural rules as {@code schema/plan.schema.json}.
 * Never throws for bad content: invalid parts are reported as {@link Problem}s and dropped (an invalid leaving
 * entry is skipped; an invalid optional field falls back to its default).
 */
public final class PlanReader {
    static final Set<String> TOP_KEYS = Set.of("$schema", "formatVersion", "pack", "notice", "remote", "leaving",
            "auto", "reminders");
    static final Set<String> ENTRY_KEYS = Set.of("match", "removedIn", "reason", "message", "blocks", "items",
            "replacement");
    static final Set<String> PACK_KEYS = Set.of("name", "version");
    static final Set<String> REMOTE_KEYS = Set.of("url", "refreshHours");
    static final Set<String> AUTO_KEYS = Set.of("packInventoriesOnJoin", "packBlocksOnChunkLoad");
    static final Set<String> REMINDER_KEYS = Set.of("onLogin", "cooldownMinutes");

    public static final int MAX_TEXT = 256;
    public static final int MAX_ENTRIES = 1024;

    /** The plan (never null; {@link Plan#EMPTY} if the text is unusable) plus every problem found. */
    public record Result(Plan plan, List<Problem> problems) {
        public boolean hasErrors() {
            return problems.stream().anyMatch(Problem::isError);
        }
    }

    private final List<Problem> problems = new ArrayList<>();
    private final String source;

    private PlanReader(String source) {
        this.source = source;
    }

    /**
     * @param text   JSON (comments and trailing commas tolerated)
     * @param source {@link LeavingEntry#LOCAL} or {@link LeavingEntry#REMOTE}
     */
    public static Result read(String text, String source) {
        PlanReader r = new PlanReader(source);
        Object root;
        try {
            root = Json.parseLenient(text);
        } catch (JsonException e) {
            r.problems.add(Problem.error("", "movingday.plan.problem.json_syntax", e.getMessage()));
            return new Result(Plan.EMPTY, r.problems);
        }
        Map<String, Object> obj = r.object(root, "");
        if (obj == null) {
            return new Result(Plan.EMPTY, r.problems);
        }
        return new Result(r.plan(obj), List.copyOf(r.problems));
    }

    private Plan plan(Map<String, Object> o) {
        unknownKeys(o, TOP_KEYS, "");
        int format = Plan.FORMAT_VERSION;
        if (o.containsKey("formatVersion")) {
            Long f = integer(o.get("formatVersion"), "formatVersion");
            if (f != null) {
                if (f > Plan.FORMAT_VERSION) {
                    problems.add(Problem.error("formatVersion", "movingday.plan.problem.format_newer",
                            String.valueOf(f), String.valueOf(Plan.FORMAT_VERSION)));
                } else if (f < 1) {
                    problems.add(Problem.error("formatVersion", "movingday.plan.problem.out_of_range",
                            String.valueOf(f), "1", String.valueOf(Plan.FORMAT_VERSION)));
                } else {
                    format = f.intValue();
                }
            }
        }
        if (o.containsKey("$schema")) {
            string(o.get("$schema"), "$schema", 1024);
        }

        Plan.PackInfo pack = null;
        if (o.containsKey("pack")) {
            Map<String, Object> p = object(o.get("pack"), "pack");
            if (p != null) {
                unknownKeys(p, PACK_KEYS, "pack");
                String name = string(p.get("name"), "pack.name", MAX_TEXT);
                String version = p.containsKey("version") ? version(p.get("version"), "pack.version") : null;
                pack = new Plan.PackInfo(name, version);
            }
        }

        String notice = o.containsKey("notice") ? string(o.get("notice"), "notice", MAX_TEXT) : null;

        Plan.Remote remote = null;
        if (o.containsKey("remote")) {
            Map<String, Object> r = object(o.get("remote"), "remote");
            if (r != null) {
                unknownKeys(r, REMOTE_KEYS, "remote");
                String url = string(r.get("url"), "remote.url", 2048);
                if (url == null && !r.containsKey("url")) {
                    problems.add(Problem.error("remote.url", "movingday.plan.problem.missing", "url"));
                }
                int hours = Plan.Remote.DEFAULT_REFRESH_HOURS;
                if (r.containsKey("refreshHours")) {
                    Long h = range(r.get("refreshHours"), "remote.refreshHours", 1, 168);
                    if (h != null) {
                        hours = h.intValue();
                    }
                }
                if (url != null) {
                    if (!RemoteUrls.isHttps(url)) {
                        problems.add(Problem.error("remote.url", "movingday.plan.problem.not_https", url));
                    } else {
                        remote = new Plan.Remote(url, hours);
                    }
                }
            }
        }

        List<LeavingEntry> leaving = new ArrayList<>();
        if (o.containsKey("leaving")) {
            Object l = o.get("leaving");
            if (!(l instanceof List)) {
                wrongType("leaving", "array");
            } else {
                List<?> list = (List<?>) l;
                if (list.size() > MAX_ENTRIES) {
                    problems.add(Problem.error("leaving", "movingday.plan.problem.too_many",
                            String.valueOf(MAX_ENTRIES)));
                }
                for (int i = 0; i < Math.min(list.size(), MAX_ENTRIES); i++) {
                    LeavingEntry e = entry(list.get(i), "leaving[" + i + "]");
                    if (e != null) {
                        leaving.add(e);
                    }
                }
            }
        }

        Plan.Auto auto = Plan.Auto.DEFAULT;
        if (o.containsKey("auto")) {
            Map<String, Object> a = object(o.get("auto"), "auto");
            if (a != null) {
                unknownKeys(a, AUTO_KEYS, "auto");
                auto = new Plan.Auto(bool(a, "packInventoriesOnJoin", "auto", false),
                        bool(a, "packBlocksOnChunkLoad", "auto", false));
            }
        }

        Plan.Reminders reminders = Plan.Reminders.DEFAULT;
        if (o.containsKey("reminders")) {
            Map<String, Object> m = object(o.get("reminders"), "reminders");
            if (m != null) {
                unknownKeys(m, REMINDER_KEYS, "reminders");
                int cooldown = Plan.Reminders.DEFAULT.cooldownMinutes();
                if (m.containsKey("cooldownMinutes")) {
                    Long c = range(m.get("cooldownMinutes"), "reminders.cooldownMinutes", 1, 10080);
                    if (c != null) {
                        cooldown = c.intValue();
                    }
                }
                reminders = new Plan.Reminders(bool(m, "onLogin", "reminders", true), cooldown);
            }
        }
        return new Plan(format, pack, notice, remote, leaving, auto, reminders);
    }

    private LeavingEntry entry(Object raw, String path) {
        Map<String, Object> e = object(raw, path);
        if (e == null) {
            return null;
        }
        unknownKeys(e, ENTRY_KEYS, path);
        if (!e.containsKey("match")) {
            problems.add(Problem.error(path + ".match", "movingday.plan.problem.missing", "match"));
            return null;
        }
        String matchText = string(e.get("match"), path + ".match", 512);
        if (matchText == null) {
            return null;
        }
        Match match = Match.parse(matchText);
        if (match == null) {
            problems.add(Problem.error(path + ".match", "movingday.plan.problem.bad_match", matchText));
            return null;
        }
        String removedIn = e.containsKey("removedIn") ? version(e.get("removedIn"), path + ".removedIn") : null;
        String reason = e.containsKey("reason") ? string(e.get("reason"), path + ".reason", MAX_TEXT) : null;
        String message = e.containsKey("message") ? string(e.get("message"), path + ".message", MAX_TEXT) : null;

        BlockAction blocks = null;
        if (e.containsKey("blocks")) {
            String b = string(e.get("blocks"), path + ".blocks", 16);
            blocks = BlockAction.parse(b);
            if (b != null && blocks == null) {
                problems.add(Problem.error(path + ".blocks", "movingday.plan.problem.bad_enum", b,
                        "warn, pack, seal"));
            }
        }
        ItemAction items = null;
        if (e.containsKey("items")) {
            String it = string(e.get("items"), path + ".items", 16);
            items = ItemAction.parse(it);
            if (it != null && items == null) {
                problems.add(Problem.error(path + ".items", "movingday.plan.problem.bad_enum", it,
                        "warn, parcel, swap, keep"));
            }
        }
        String replacement = null;
        if (e.containsKey("replacement")) {
            replacement = string(e.get("replacement"), path + ".replacement", 300);
            if (replacement != null && !Match.isId(replacement)) {
                problems.add(Problem.error(path + ".replacement", "movingday.plan.problem.bad_id", replacement));
                replacement = null;
            }
        }
        if (items == ItemAction.SWAP && replacement == null) {
            problems.add(Problem.error(path + ".replacement", "movingday.plan.problem.swap_without_replacement"));
            items = ItemAction.PARCEL;
        }
        if (replacement != null && items != ItemAction.SWAP) {
            problems.add(Problem.warning(path + ".replacement", "movingday.plan.problem.replacement_without_swap"));
        }
        if (match.kind() == Match.Kind.ITEM && blocks != null) {
            problems.add(Problem.warning(path + ".blocks", "movingday.plan.problem.blocks_on_item"));
        }
        return new LeavingEntry(match, removedIn, reason, message, blocks, items, replacement, source);
    }

    // ------------------------------------------------------------------------------------------------ helpers

    @SuppressWarnings("unchecked")
    private Map<String, Object> object(Object v, String path) {
        if (v instanceof Map) {
            return (Map<String, Object>) v;
        }
        wrongType(path, "object");
        return null;
    }

    private String string(Object v, String path, int max) {
        if (v == null) {
            return null;
        }
        if (!(v instanceof String)) {
            wrongType(path, "string");
            return null;
        }
        String s = (String) v;
        if (s.length() > max) {
            problems.add(Problem.error(path, "movingday.plan.problem.too_long", String.valueOf(max)));
            return s.substring(0, max);
        }
        return s;
    }

    private String version(Object v, String path) {
        String s = string(v, path, 32);
        if (s != null && !Versions.isValid(s)) {
            problems.add(Problem.error(path, "movingday.plan.problem.bad_version", s));
            return null;
        }
        return s;
    }

    private Long integer(Object v, String path) {
        if (v instanceof Long) {
            return (Long) v;
        }
        if (v instanceof Double && ((Double) v) == Math.rint((Double) v)) {
            return ((Double) v).longValue();
        }
        wrongType(path, "integer");
        return null;
    }

    private Long range(Object v, String path, long min, long max) {
        Long n = integer(v, path);
        if (n != null && (n < min || n > max)) {
            problems.add(Problem.error(path, "movingday.plan.problem.out_of_range", String.valueOf(n),
                    String.valueOf(min), String.valueOf(max)));
            return null;
        }
        return n;
    }

    private boolean bool(Map<String, Object> o, String key, String parent, boolean dflt) {
        if (!o.containsKey(key)) {
            return dflt;
        }
        Object v = o.get(key);
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        wrongType(parent + "." + key, "boolean");
        return dflt;
    }

    private void wrongType(String path, String expected) {
        problems.add(Problem.error(path, "movingday.plan.problem.wrong_type", expected));
    }

    private void unknownKeys(Map<String, Object> o, Set<String> allowed, String path) {
        for (String k : o.keySet()) {
            if (!allowed.contains(k)) {
                problems.add(Problem.warning(path.isEmpty() ? k : path + "." + k,
                        "movingday.plan.problem.unknown_key", k));
            }
        }
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
