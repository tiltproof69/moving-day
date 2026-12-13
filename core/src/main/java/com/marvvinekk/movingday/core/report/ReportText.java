package com.marvvinekk.movingday.core.report;

import com.marvvinekk.movingday.core.i18n.Translations;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Text of the result card and of the Markdown report file (SPEC 4.7). Pure strings; the Minecraft layer adds
 * click/hover events.
 */
public final class ReportText {
    private ReportText() {
    }

    /**
     * The one-line result, e.g. "Moving Day packed 1,284 items from 27 containers into 14 crates. 0 items lost."
     * The "0 items lost" sentence only appears when {@link BatchSummary#clean()}; otherwise the line says exactly
     * what was kept sealed or left in place.
     */
    public static String cardLine(BatchSummary s, Translations t) {
        StringBuilder sb = new StringBuilder();
        String items = t.plural("movingday.report.items", s.itemsPacked(), t.number(s.itemsPacked()));
        String containers = t.plural("movingday.report.containers", s.containers(), t.number(s.containers()));
        String crates = t.plural("movingday.report.crates", s.crates(), t.number(s.crates()));
        sb.append(t.get("movingday.report.packed", items, containers, crates));
        if (s.itemParcels() > 0 || s.itemSwaps() > 0) {
            sb.append(' ').append(t.get("movingday.report.item_stacks",
                    t.plural("movingday.report.parcels", s.itemParcels(), t.number(s.itemParcels())),
                    t.plural("movingday.report.swaps", s.itemSwaps(), t.number(s.itemSwaps()))));
        }
        sb.append(' ');
        if (s.clean()) {
            sb.append(t.get("movingday.report.none_lost"));
        } else {
            sb.append(t.get("movingday.report.kept",
                    t.plural("movingday.report.sealed", s.sealed(), t.number(s.sealed())),
                    t.plural("movingday.report.left", s.leftInPlace() + s.partial(), t.number(s.leftInPlace() + s.partial()))));
        }
        if (s.keptInBlocks() > 0) {
            sb.append(' ').append(t.get("movingday.report.kept_in_blocks",
                    t.plural("movingday.report.items", s.keptInBlocks(), t.number(s.keptInBlocks()))));
        }
        return sb.toString();
    }

    /** Paste-ready Markdown for {@code <world>/movingday/reports/<date>-<batch>.md}. */
    public static String markdown(BatchSummary s, Translations t, ZoneId zone) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT).withZone(zone);
        StringBuilder md = new StringBuilder();
        md.append("# ").append(t.get("movingday.report.md.title", s.batchId())).append("\n\n");
        md.append(cardLine(s, t)).append("\n\n");
        md.append("| | |\n|---|---|\n");
        row(md, t.get("movingday.report.md.when"), s.finished() != null ? fmt.format(s.finished())
                : s.started() != null ? fmt.format(s.started()) : "-");
        row(md, t.get("movingday.report.md.scope"), s.scope());
        row(md, t.get("movingday.report.md.actor"), s.actor());
        row(md, t.get("movingday.report.md.items_packed"), t.number(s.itemsPacked()));
        row(md, t.get("movingday.report.md.containers"), t.number(s.containers()));
        row(md, t.get("movingday.report.md.crates"), t.number(s.crates()));
        row(md, t.get("movingday.report.md.item_parcels"), t.number(s.itemParcels()));
        row(md, t.get("movingday.report.md.item_swaps"), t.number(s.itemSwaps()));
        row(md, t.get("movingday.report.md.sealed"), t.number(s.sealed()));
        row(md, t.get("movingday.report.md.left"), t.number(s.leftInPlace() + s.partial()));
        row(md, t.get("movingday.report.md.kept_in_blocks"), t.number(s.keptInBlocks()));
        row(md, t.get("movingday.report.md.lost"), t.number(s.lost()));
        md.append('\n');

        if (!s.topItems().isEmpty()) {
            md.append("## ").append(t.get("movingday.report.md.top")).append("\n\n");
            for (BatchSummary.TopItem it : s.topItems()) {
                md.append("- ").append(escape(it.name())).append(" × ").append(t.number(it.count())).append('\n');
            }
            md.append('\n');
        }
        section(md, s, t, "crate", "movingday.report.md.where_crates");
        section(md, s, t, "sealed", "movingday.report.md.where_sealed");
        section(md, s, t, "left", "movingday.report.md.where_left");
        section(md, s, t, "partial", "movingday.report.md.where_partial");
        md.append("---\n").append(t.get("movingday.report.md.footer")).append('\n');
        return md.toString();
    }

    private static void section(StringBuilder md, BatchSummary s, Translations t, String kind, String titleKey) {
        boolean any = false;
        for (BatchSummary.Place p : s.places()) {
            if (!kind.equals(p.kind())) {
                continue;
            }
            if (!any) {
                md.append("## ").append(t.get(titleKey)).append("\n\n");
                any = true;
            }
            md.append("- `").append(p.x()).append(' ').append(p.y()).append(' ').append(p.z()).append("` ")
                    .append(escape(p.dimension()));
            if (p.block() != null) {
                md.append(" — ").append(escape(p.block()));
            }
            if (p.note() != null) {
                md.append(" (").append(escape(p.note())).append(')');
            }
            md.append('\n');
        }
        if (any) {
            md.append('\n');
        }
    }

    private static void row(StringBuilder md, String k, String v) {
        md.append("| ").append(escape(k)).append(" | ").append(escape(v == null ? "-" : v)).append(" |\n");
    }

    static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("|", "\\|").replace("*", "\\*").replace("_", "\\_")
                .replace("<", "&lt;").replace("\n", " ");
    }
}
