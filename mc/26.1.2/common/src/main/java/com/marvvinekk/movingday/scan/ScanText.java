package com.marvvinekk.movingday.scan;

import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.plan.Match;
import com.marvvinekk.movingday.mc.Texts;
import com.marvvinekk.movingday.service.Warnings;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Chat rendering of a {@link ScanReport}: what can be packed, then what cannot be saved (SPEC 4.4). */
public final class ScanText {
    private static final int MAX_CANNOT_LINES = 12;

    private ScanText() {
    }

    public static void render(ScanReport r, Translations t, boolean op, Consumer<Component> out) {
        if (r.isEmpty()) {
            out.accept(Texts.prefix().append(Texts.tr(t, "movingday.scan.nothing").withStyle(ChatFormatting.GREEN)));
            return;
        }
        out.accept(Texts.prefix().append(Texts.tr(t, "movingday.scan.header").withStyle(ChatFormatting.YELLOW)));
        for (ScanReport.Line l : r.lines.values()) {
            Match m = Match.parse(l.match);
            MutableComponent line = Component.literal(" • ")
                    .append(Component.literal(m == null ? l.match : Warnings.describe(m)).withStyle(ChatFormatting.WHITE));
            if (l.removedIn != null) {
                line.append(" ").append(Texts.tr(t, "movingday.card.leaves_in", l.removedIn));
            }
            out.accept(line);
            if (l.items > 0) {
                out.accept(Component.literal("    ").append(Texts.plural(t, "movingday.scan.items", l.items)));
            }
            if (l.packBlocks > 0) {
                out.accept(Component.literal("    ").append(Texts.plural(t, "movingday.scan.pack_blocks", l.packBlocks,
                        t.number(l.itemsInBlocks))));
            }
            if (l.sealBlocks > 0) {
                out.accept(Component.literal("    ").append(Texts.plural(t, "movingday.scan.seal_blocks", l.sealBlocks)));
            }
            if (l.warnBlocks > 0) {
                out.accept(Component.literal("    ").append(Texts.plural(t, "movingday.scan.warn_blocks", l.warnBlocks)));
            }
            if (l.entities > 0) {
                out.accept(Component.literal("    ").append(Texts.plural(t, "movingday.scan.entities", l.entities)));
            }
            if (!l.examples.isEmpty()) {
                MutableComponent ex = Component.literal("    ").append(Texts.tr(t, "movingday.scan.examples"));
                for (ScanReport.Where w : l.examples) {
                    ex.append(" ").append(Texts.coords(t, w.dimension(), w.pos(), op));
                }
                out.accept(ex);
            }
        }
        if (r.containersWithItems > 0) {
            out.accept(Component.literal(" • ").append(Texts.plural(t, "movingday.scan.containers_with_items",
                    r.containersWithItems)));
        }
        if (r.parcels + r.swaps > 0) {
            out.accept(Component.literal(" • ").append(Texts.tr(t, "movingday.scan.item_actions", (long) r.parcels,
                    (long) r.swaps)));
        }
        if (r.cannotTotal > 0) {
            out.accept(Texts.tr(t, "movingday.scan.cannot_header").withStyle(ChatFormatting.RED));
            Map<String, Integer> perKind = new LinkedHashMap<>();
            int shown = 0;
            for (ScanReport.Cannot c : r.cannot) {
                perKind.merge(c.kind(), 1, Integer::sum);
                if (shown++ < MAX_CANNOT_LINES) {
                    MutableComponent l = Component.literal(" • ").append(Texts.tr(t, "movingday.cannot." + c.kind(), c.what()));
                    if (c.pos() != null) {
                        l.append(" ").append(Texts.coords(t, c.dimension(), c.pos(), op));
                    }
                    out.accept(l);
                }
            }
            if (r.cannotTotal > MAX_CANNOT_LINES) {
                out.accept(Texts.tr(t, "movingday.scan.cannot_more", (long) (r.cannotTotal - MAX_CANNOT_LINES))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        if (r.chunksSkipped > 0) {
            out.accept(Texts.tr(t, "movingday.scan.chunks_skipped", (long) r.chunksSkipped).withStyle(ChatFormatting.GRAY));
        }
    }
}
