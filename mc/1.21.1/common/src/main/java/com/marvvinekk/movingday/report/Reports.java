package com.marvvinekk.movingday.report;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.io.AtomicFiles;
import com.marvvinekk.movingday.core.journal.Journal;
import com.marvvinekk.movingday.core.report.BatchSummary;
import com.marvvinekk.movingday.core.report.ReportText;
import com.marvvinekk.movingday.mc.Texts;
import com.marvvinekk.movingday.pack.Permissions;
import com.marvvinekk.movingday.service.ServerState;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Result card in chat and the Markdown report file (SPEC 4.7). */
public final class Reports {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
            .withZone(ZoneId.systemDefault());

    private Reports() {
    }

    public static Path file(ServerState st, BatchSummary s) {
        Instant when = s.finished() != null ? s.finished() : Instant.now();
        return st.reportsDir.resolve(DAY.format(when) + "-" + s.batchId() + ".md");
    }

    /** Writes the Markdown report (English: it is meant for changelogs) and tells the actor and ops. */
    public static void announce(ServerState st, BatchSummary s, @Nullable ServerPlayer actor, boolean cancelled) {
        try {
            AtomicFiles.writeString(file(st, s), ReportText.markdown(s, Translations.forLanguage("en_us"),
                    ZoneId.systemDefault()), false);
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: cannot write report for batch {}", s.batchId(), e);
        }
        MovingDay.LOG.info("Moving Day batch {} ({}): {}{}", s.batchId(), s.scope(),
                ReportText.cardLine(s, Translations.forLanguage("en_us")), cancelled ? " [cancelled]" : "");
        if (actor != null && !actor.hasDisconnected()) {
            actor.sendSystemMessage(card(s, Texts.lang(actor), actor.hasPermissions(Permissions.OP), cancelled));
        }
    }

    /** "Moving Day packed 1,284 items from 27 containers into 14 crates. 0 items lost." + hover/click. */
    public static MutableComponent card(BatchSummary s, Translations t, boolean op, boolean cancelled) {
        MutableComponent hover = Component.empty();
        hover.append(Texts.tr(t, "movingday.report.hover.top"));
        for (BatchSummary.TopItem it : s.topItems()) {
            hover.append("\n").append(Component.literal(t.number(it.count()) + "× " + it.name()));
        }
        hover.append("\n\n").append(Texts.tr(t, "movingday.report.hover.batch", s.batchId()));
        MutableComponent line = Texts.prefix().append(Texts.hover(
                Component.literal(ReportText.cardLine(s, t)).withStyle(s.clean() ? ChatFormatting.GREEN : ChatFormatting.YELLOW),
                hover));
        if (cancelled) {
            line.append(" ").append(Texts.tr(t, "movingday.report.cancelled").withStyle(ChatFormatting.RED));
        }
        BatchSummary.Place first = firstOf(s, "crate");
        if (first != null) {
            line.append(" ").append(Texts.tr(t, "movingday.report.first_crate"))
                    .append(" ").append(Texts.coords(t, first.dimension(), new BlockPos(first.x(), first.y(), first.z()), op));
        }
        BatchSummary.Place leftPlace = firstOf(s, "left");
        if (leftPlace != null) {
            line.append("\n").append(Texts.tr(t, "movingday.report.first_left", leftPlace.block(),
                    Texts.tr(t, "movingday.reason." + (leftPlace.note() == null ? "unknown" : leftPlace.note()))))
                    .append(" ").append(Texts.coords(t, leftPlace.dimension(),
                            new BlockPos(leftPlace.x(), leftPlace.y(), leftPlace.z()), op));
        }
        line.append("\n").append(Texts.button(Texts.tr(t, "movingday.ui.details"), "/movingday report " + s.batchId(),
                Texts.tr(t, "movingday.ui.details.hover")));
        return line;
    }

    @Nullable
    private static BatchSummary.Place firstOf(BatchSummary s, String kind) {
        for (BatchSummary.Place p : s.places()) {
            if (kind.equals(p.kind())) {
                return p;
            }
        }
        return null;
    }

    /** Detailed listing for {@code /movingday report <batch>}: every place with clickable coordinates. */
    public static void details(ServerState st, BatchSummary s, Translations t, boolean op,
                               java.util.function.Consumer<Component> out) {
        out.accept(card(s, t, op, false));
        int shown = 0;
        for (BatchSummary.Place p : s.places()) {
            if (shown++ >= 30) {
                out.accept(Texts.tr(t, "movingday.report.more_places", (long) (s.places().size() - 30)));
                break;
            }
            MutableComponent l = Component.literal(" • ").append(Texts.tr(t, "movingday.report.kind." + p.kind()))
                    .append(" ").append(Texts.coords(t, p.dimension(), new BlockPos(p.x(), p.y(), p.z()), op))
                    .append(" ").append(Component.literal(p.block() == null ? "" : p.block()).withStyle(ChatFormatting.GRAY));
            if (p.note() != null) {
                l.append(" ").append(Texts.tr(t, "movingday.reason." + p.note()).withStyle(ChatFormatting.GRAY));
            }
            out.accept(l);
        }
        out.accept(Texts.tr(t, "movingday.report.file", file(st, s).toString()).withStyle(ChatFormatting.GRAY));
    }

    /** The latest finished batch, or the named one. */
    @Nullable
    public static BatchSummary find(ServerState st, @Nullable String batchId) throws IOException {
        List<Journal.Batch> all = Journal.readAll(st.journalDir);
        for (int i = all.size() - 1; i >= 0; i--) {
            Journal.Batch b = all.get(i);
            if ((batchId == null || b.batchId().equals(batchId)) && b.summary() != null) {
                Map<String, Object> sum = b.summary();
                return BatchSummary.fromJson(sum);
            }
        }
        return null;
    }
}
