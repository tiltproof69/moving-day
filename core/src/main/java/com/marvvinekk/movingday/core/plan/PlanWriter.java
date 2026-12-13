package com.marvvinekk.movingday.core.plan;

import com.marvvinekk.movingday.core.io.AtomicFiles;
import com.marvvinekk.movingday.core.json.Json;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes a plan back to JSON. Comments in the original file are not preserved (SPEC 4.1); the previous file is
 * kept as {@code plan.json.bak}. Only {@link LeavingEntry#LOCAL} entries are written (remote ones are merged at
 * runtime and never copied into the local file).
 */
public final class PlanWriter {
    private PlanWriter() {
    }

    public static Map<String, Object> toJson(Plan plan) {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("$schema", Plan.SCHEMA_URL);
        o.put("formatVersion", (long) plan.formatVersion());
        if (plan.pack() != null) {
            o.put("pack", Json.obj("name", plan.pack().name(), "version", plan.pack().version()));
        }
        if (plan.notice() != null) {
            o.put("notice", plan.notice());
        }
        if (plan.remote() != null) {
            o.put("remote", Json.obj("url", plan.remote().url(), "refreshHours", (long) plan.remote().refreshHours()));
        }
        List<Object> leaving = new ArrayList<>();
        for (LeavingEntry e : plan.leaving()) {
            if (!LeavingEntry.REMOTE.equals(e.source())) {
                leaving.add(entry(e));
            }
        }
        o.put("leaving", leaving);
        o.put("auto", Json.obj("packInventoriesOnJoin", plan.auto().packInventoriesOnJoin(),
                "packBlocksOnChunkLoad", plan.auto().packBlocksOnChunkLoad()));
        o.put("reminders", Json.obj("onLogin", plan.reminders().onLogin(),
                "cooldownMinutes", (long) plan.reminders().cooldownMinutes()));
        return o;
    }

    public static Map<String, Object> entry(LeavingEntry e) {
        return Json.obj(
                "match", e.match().toString(),
                "removedIn", e.removedIn(),
                "reason", e.reason(),
                "message", e.message(),
                "blocks", e.blocks() == null ? null : e.blocks().id(),
                "items", e.items() == null ? null : e.items().id(),
                "replacement", e.replacement());
    }

    public static String toText(Plan plan) {
        return Json.writePretty(toJson(plan));
    }

    /** Atomic write (temp → fsync → rename) keeping the previous file as {@code .bak}. */
    public static void write(Path file, Plan plan) throws IOException {
        AtomicFiles.writeString(file, toText(plan), true);
    }

    /** Text for a brand-new plan file (empty leaving list, defaults spelled out so authors can edit them). */
    public static String template() {
        Map<String, Object> o = toJson(Plan.EMPTY);
        LinkedHashMap<String, Object> withPack = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : o.entrySet()) {
            withPack.put(e.getKey(), e.getValue());
            if (e.getKey().equals("formatVersion")) {
                withPack.put("pack", Json.obj("name", "My Pack", "version", "1.0"));
            }
        }
        return Json.writePretty(withPack);
    }
}
