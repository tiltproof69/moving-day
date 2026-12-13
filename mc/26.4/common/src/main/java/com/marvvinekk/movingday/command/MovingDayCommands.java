package com.marvvinekk.movingday.command;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.job.JobScheduler;
import com.marvvinekk.movingday.core.journal.Journal;
import com.marvvinekk.movingday.core.journal.Reconciler;
import com.marvvinekk.movingday.core.parcel.ParcelLedger;
import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.Plan;
import com.marvvinekk.movingday.core.plan.PlanEdits;
import com.marvvinekk.movingday.core.plan.Problem;
import com.marvvinekk.movingday.core.report.BatchSummary;
import com.marvvinekk.movingday.mc.Texts;
import com.marvvinekk.movingday.pack.Batch;
import com.marvvinekk.movingday.pack.PackJob;
import com.marvvinekk.movingday.pack.Permissions;
import com.marvvinekk.movingday.pack.PlayerPacker;
import com.marvvinekk.movingday.parcel.Parcels;
import com.marvvinekk.movingday.report.Reports;
import com.marvvinekk.movingday.scan.ScanJob;
import com.marvvinekk.movingday.scan.ScanReport;
import com.marvvinekk.movingday.scan.ScanText;
import com.marvvinekk.movingday.scan.Scanner;
import com.marvvinekk.movingday.service.Confirmations;
import com.marvvinekk.movingday.service.Reconcile;
import com.marvvinekk.movingday.service.ServerState;
import com.marvvinekk.movingday.service.Warnings;
import com.marvvinekk.movingday.events.CommonEvents;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/**
 * {@code /movingday} (SPEC 4.4–4.8). Brigadier argument types and {@code hasPermission(int)} on ≤1.21.1
 * (R2 A13). Click targets always start with '/' and use only literal/word/integer arguments.
 */
public final class MovingDayCommands {
    private static final int DEFAULT_SCAN_RADIUS = 8;
    private static final int BIG_RADIUS = 16;

    private MovingDayCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("movingday")
                .executes(MovingDayCommands::about);

        root.then(Commands.literal("scan")
                .then(Commands.literal("me").executes(c -> scanMe(c.getSource())))
                .then(Commands.literal("here")
                        .executes(c -> scanHere(c.getSource(), DEFAULT_SCAN_RADIUS))
                        .then(Commands.argument("radius", IntegerArgument.integer(1, 128))
                                .executes(c -> scanHere(c.getSource(), IntegerArgument.getInteger(c, "radius")))))
                .then(Commands.literal("loaded").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .executes(c -> scanLoaded(c.getSource(), false))));

        root.then(Commands.literal("pack")
                .then(Commands.literal("me")
                        .executes(c -> packMe(c.getSource(), null))
                        .then(Commands.literal("confirm").then(Commands.argument("token", StringArgument.word())
                                .executes(c -> packMe(c.getSource(), StringArgument.getString(c, "token"))))))
                .then(Commands.literal("here")
                        .executes(c -> packHere(c.getSource(), -1, null))
                        .then(Commands.argument("radius", IntegerArgument.integer(1, 128))
                                .executes(c -> packHere(c.getSource(), IntegerArgument.getInteger(c, "radius"), null))
                                .then(Commands.literal("confirm").then(Commands.argument("token", StringArgument.word())
                                        .executes(c -> packHere(c.getSource(), IntegerArgument.getInteger(c, "radius"),
                                                StringArgument.getString(c, "token")))))))
                .then(Commands.literal("loaded").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .executes(c -> scanLoaded(c.getSource(), true))
                        .then(Commands.literal("confirm").then(Commands.argument("token", StringArgument.word())
                                .executes(c -> packLoaded(c.getSource(), StringArgument.getString(c, "token")))))));

        root.then(Commands.literal("unpack").then(Commands.literal("me").executes(c -> unpackMe(c.getSource()))));

        root.then(Commands.literal("report")
                .executes(c -> report(c.getSource(), null))
                .then(Commands.argument("batch", StringArgument.word())
                        .executes(c -> report(c.getSource(), StringArgument.getString(c, "batch")))));

        root.then(Commands.literal("plan").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal("list").executes(c -> planList(c.getSource())))
                .then(Commands.literal("validate").executes(c -> planValidate(c.getSource())))
                .then(Commands.literal("reload").executes(c -> reload(c.getSource())))
                .then(Commands.literal("add").then(Commands.literal("mod")
                        .then(Commands.argument("modid", StringArgument.word())
                                .executes(c -> planAdd(c.getSource(), StringArgument.getString(c, "modid"), null))
                                .then(Commands.argument("removedIn", StringArgument.word())
                                        .executes(c -> planAdd(c.getSource(), StringArgument.getString(c, "modid"),
                                                StringArgument.getString(c, "removedIn")))))))
                .then(Commands.literal("remove").then(Commands.argument("match", StringArgument.greedyString())
                        .executes(c -> planRemove(c.getSource(), StringArgument.getString(c, "match"))))));

        root.then(Commands.literal("parcel").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal("recover").then(Commands.argument("uuid", UuidArgument.uuid())
                        .executes(c -> recover(c.getSource(), UuidArgument.getUuid(c, "uuid"), null))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> recover(c.getSource(), UuidArgument.getUuid(c, "uuid"),
                                        EntityArgument.getPlayer(c, "player"))))))
                .then(Commands.literal("reseal").then(Commands.argument("uuid", UuidArgument.uuid())
                        .executes(c -> reseal(c.getSource(), UuidArgument.getUuid(c, "uuid")))))
                .then(Commands.literal("adopt").executes(c -> adopt(c.getSource())))
                .then(Commands.literal("gc")
                        .executes(c -> gc(c.getSource(), 30))
                        .then(Commands.argument("days", IntegerArgument.integer(0, 3650))
                                .executes(c -> gc(c.getSource(), IntegerArgument.getInteger(c, "days"))))));

        root.then(Commands.literal("jobs").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(c -> jobs(c.getSource()))
                .then(Commands.literal("cancel").executes(c -> cancel(c.getSource(), null))
                        .then(Commands.argument("id", StringArgument.word())
                                .executes(c -> cancel(c.getSource(), StringArgument.getString(c, "id"))))));

        root.then(Commands.literal("reconcile").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(c -> reconcile(c.getSource())));

        root.then(Commands.literal("reload").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(c -> reload(c.getSource())));

        dispatcher.register(root);
    }

    // ---------------------------------------------------------------------------------------------------------

    private static Translations t(CommandSourceStack s) {
        return Texts.lang(s);
    }

    /**
     * 26.x dedicated servers stop ticking after {@code pause-when-empty-seconds} without players, and jobs only run on
     * ticks: tell an op who starts a job on an empty server (nothing is lost, the job resumes when someone joins).
     */
    private static void warnIfServerPauses(CommandSourceStack s, Translations t) {
        if (s.getServer() instanceof DedicatedServer ds && ds.pauseWhenEmptySeconds() > 0 && ds.getPlayerCount() == 0) {
            say(s, Texts.tr(t, "movingday.jobs.paused_when_empty", ds.pauseWhenEmptySeconds()).withStyle(ChatFormatting.YELLOW));
        }
    }

    private static void say(CommandSourceStack s, Component c) {
        s.sendSuccess(() -> c, false);
    }

    private static int fail(CommandSourceStack s, String key, Object... args) {
        s.sendFailure(Texts.tr(t(s), key, args));
        return 0;
    }

    private static String actor(CommandSourceStack s) {
        ServerPlayer p = s.getPlayer();
        return p == null ? "console:" + s.getTextName() : p.getUUID().toString();
    }

    private static boolean op(CommandSourceStack s) {
        return Permissions.op(s);
    }

    private static int about(CommandContext<CommandSourceStack> c) {
        CommandSourceStack s = c.getSource();
        Translations t = t(s);
        say(s, Texts.prefix().append(Component.literal(MovingDay.versionLine())));
        ServerState st = ServerState.maybe();
        if (st == null) {
            return 1;
        }
        Plan plan = st.plans.effective();
        if (plan.leaving().isEmpty()) {
            say(s, Texts.tr(t, "movingday.about.nothing_leaving").withStyle(ChatFormatting.GRAY));
        } else {
            say(s, Warnings.card(plan, t));
        }
        say(s, Texts.tr(t, "movingday.about.commands").withStyle(ChatFormatting.GRAY));
        return 1;
    }

    // --- scan --------------------------------------------------------------------------------------------------

    private static int scanMe(CommandSourceStack s) throws CommandSyntaxException {
        ServerPlayer p = s.getPlayerOrException();
        ServerState st = ServerState.get();
        Scanner sc = new Scanner(st, s.getServer().registryAccess());
        sc.scanPlayer(p);
        ScanText.render(sc.report, t(s), op(s), c -> say(s, c));
        if (sc.report.parcels + sc.report.swaps > 0) {
            say(s, Texts.button(Texts.tr(t(s), "movingday.card.pack"), "/movingday pack me",
                    Texts.tr(t(s), "movingday.card.pack.hover")));
        }
        return 1;
    }

    private static ScanReport scanArea(ServerState st, ServerLevel level, BlockPos center, int radius) {
        Scanner sc = new Scanner(st, level.registryAccess());
        for (int cx = (center.getX() - radius) >> 4; cx <= (center.getX() + radius) >> 4; cx++) {
            for (int cz = (center.getZ() - radius) >> 4; cz <= (center.getZ() + radius) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    sc.report.chunksSkipped++;
                    continue;
                }
                sc.scanChunk(level, chunk, p -> Math.abs(p.getX() - center.getX()) <= radius
                        && Math.abs(p.getY() - center.getY()) <= radius && Math.abs(p.getZ() - center.getZ()) <= radius);
            }
        }
        List<Entity> entities = level.getEntities((Entity) null, new AABB(center).inflate(radius), e -> true);
        sc.scanEntities(entities);
        return sc.report;
    }

    private static int scanHere(CommandSourceStack s, int radius) {
        ServerState st = ServerState.get();
        int limit = op(s) ? st.settings().maxRadius() : Math.max(DEFAULT_SCAN_RADIUS, st.settings().playerRadius());
        if (radius > limit) {
            return fail(s, "movingday.error.radius", (long) limit);
        }
        ScanReport r = scanArea(st, s.getLevel(), BlockPos.containing(s.getPosition()), radius);
        ScanText.render(r, t(s), op(s), c -> say(s, c));
        return 1;
    }

    private static int scanLoaded(CommandSourceStack s, boolean forPack) {
        ServerState st = ServerState.get();
        Translations t = t(s);
        String actor = actor(s);
        say(s, Texts.prefix().append(Texts.tr(t, "movingday.scan.loaded_started")));
        st.scheduler.submit(new ScanJob(st, "scan-" + Long.toHexString(st.ticks()), report -> {
            ScanText.render(report, t, op(s), c -> say(s, c));
            if (forPack && report.hasWork()) {
                st.confirmations.issue(actor, "pack loaded", st.ticks());
                offerConfirm(s, t, "/movingday pack loaded confirm ", null, true);
            }
        }));
        warnIfServerPauses(s, t);
        return 1;
    }

    /** [Confirm] button, or the backup sentence to type for big operations (SPEC 4.5). */
    private static void offerConfirm(CommandSourceStack s, Translations t, String commandPrefix, String token,
                                     boolean needsBackup) {
        if (needsBackup) {
            say(s, Texts.tr(t, "movingday.confirm.backup", commandPrefix + Confirmations.BACKUP_WORD)
                    .withStyle(ChatFormatting.YELLOW)
                    .append(" ").append(Texts.suggest(Texts.tr(t, "movingday.ui.type_it"),
                            commandPrefix + Confirmations.BACKUP_WORD, Texts.tr(t, "movingday.ui.type_it.hover"))));
        } else {
            say(s, Texts.button(Texts.tr(t, "movingday.ui.confirm"), commandPrefix + token,
                    Texts.tr(t, "movingday.ui.confirm.hover")));
        }
    }

    // --- pack --------------------------------------------------------------------------------------------------

    private static int packMe(CommandSourceStack s, String token) throws CommandSyntaxException {
        ServerPlayer p = s.getPlayerOrException();
        ServerState st = ServerState.get();
        Translations t = t(s);
        if (token == null) {
            Scanner sc = new Scanner(st, s.getServer().registryAccess());
            sc.scanPlayer(p);
            ScanText.render(sc.report, t, op(s), c -> say(s, c));
            if (sc.report.parcels + sc.report.swaps == 0) {
                offerHere(s, t);
                return 1;
            }
            String tok = st.confirmations.issue(actor(s), "pack me", st.ticks());
            say(s, Texts.tr(t, "movingday.pack.me.preview", (long) sc.report.parcels, (long) sc.report.swaps));
            offerConfirm(s, t, "/movingday pack me confirm ", tok, false);
            return 1;
        }
        if (!st.confirmations.consume(actor(s), "pack me", token, false, st.ticks())) {
            return fail(s, "movingday.error.token");
        }
        try {
            PlayerPacker.Outcome o = PlayerPacker.pack(st, p, "me");
            say(s, Texts.prefix().append(Texts.tr(t, "movingday.pack.me.done", (long) o.parcels(), (long) o.swaps())
                    .withStyle(ChatFormatting.GREEN)));
            if (o.dropped() > 0) {
                say(s, Texts.tr(t, "movingday.pack.me.dropped", (long) o.dropped()).withStyle(ChatFormatting.YELLOW));
            }
            if (o.failures() > 0) {
                say(s, Texts.tr(t, "movingday.pack.me.failures", (long) o.failures()).withStyle(ChatFormatting.RED));
            }
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: pack me failed", e);
            return fail(s, "movingday.error.io", e.getMessage());
        }
        offerHere(s, t);
        return 1;
    }

    private static void offerHere(CommandSourceStack s, Translations t) {
        ServerState st = ServerState.get();
        if (op(s) || st.settings().allowPlayerHere()) {
            say(s, Texts.tr(t, "movingday.pack.offer_here").append(" ").append(Texts.button(
                    Texts.tr(t, "movingday.ui.pack_here"), "/movingday pack here " + st.settings().playerRadius(),
                    Texts.tr(t, "movingday.ui.pack_here.hover"))));
        }
    }

    private static int packHere(CommandSourceStack s, int radiusArg, String token) throws CommandSyntaxException {
        ServerState st = ServerState.get();
        Translations t = t(s);
        ServerPlayer player = s.getPlayer();
        boolean op = op(s);
        int radius = radiusArg < 0 ? st.settings().playerRadius() : radiusArg;
        if (player == null && !op) {
            return fail(s, "movingday.error.player_only");
        }
        if (!op) {
            if (!st.settings().allowPlayerHere()) {
                return fail(s, "movingday.error.here_disabled");
            }
            if (!st.settings().simulateBreakEvent()) {
                return fail(s, "movingday.error.here_needs_op");
            }
            if (radius > st.settings().playerRadius()) {
                return fail(s, "movingday.error.radius", (long) st.settings().playerRadius());
            }
        } else if (radius > st.settings().maxRadius()) {
            return fail(s, "movingday.error.radius", (long) st.settings().maxRadius());
        }
        ServerLevel level = s.getLevel();
        BlockPos center = BlockPos.containing(s.getPosition());
        String key = "pack here " + radius + " " + level.dimension().identifier() + " " + center.getX() + " "
                + center.getY() + " " + center.getZ();
        boolean big = radius > BIG_RADIUS && st.settings().requireBackupConfirm();
        if (token == null) {
            ScanReport r = scanArea(st, level, center, radius);
            ScanText.render(r, t, op, c -> say(s, c));
            if (!r.hasWork()) {
                return 1;
            }
            String tok = st.confirmations.issue(actor(s), key, st.ticks());
            offerConfirm(s, t, "/movingday pack here " + radius + " confirm ", tok, big);
            return 1;
        }
        if (!st.confirmations.consume(actor(s), key, token, big, st.ticks())) {
            return fail(s, st.confirmations.hasPending(actor(s), key, st.ticks()) ? "movingday.error.token"
                    : "movingday.error.token_or_moved");
        }
        Batch batch = new Batch(st, "here", player, player == null ? s.getTextName() : player.getGameProfile().name(),
                player != null, t);
        st.scheduler.submit(PackJob.here(st, batch, level, center, radius));
        say(s, Texts.prefix().append(Texts.tr(t, "movingday.pack.started", batch.id)));
        warnIfServerPauses(s, t);
        return 1;
    }

    private static int packLoaded(CommandSourceStack s, String token) {
        ServerState st = ServerState.get();
        Translations t = t(s);
        boolean big = st.settings().requireBackupConfirm();
        if (!st.confirmations.consume(actor(s), "pack loaded", token, big, st.ticks())) {
            return fail(s, "movingday.error.token");
        }
        ServerPlayer player = s.getPlayer();
        Batch batch = new Batch(st, "loaded", player, player == null ? s.getTextName() : player.getGameProfile().name(),
                false, t);
        st.scheduler.submit(PackJob.loaded(st, batch));
        say(s, Texts.prefix().append(Texts.tr(t, "movingday.pack.started", batch.id)));
        warnIfServerPauses(s, t);
        return 1;
    }

    private static int unpackMe(CommandSourceStack s) throws CommandSyntaxException {
        ServerPlayer p = s.getPlayerOrException();
        ServerState st = ServerState.get();
        int selected = p.getInventory().getSelectedSlot();
        if (Parcels.isParcel(p.getInventory().getItem(selected))) {
            return CommonEvents.unpackSlot(st, p, selected, false) ? 1 : 0;
        }
        int opened = 0;
        int found = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (Parcels.isParcel(p.getInventory().getItem(i))) {
                found++;
                if (CommonEvents.unpackSlot(st, p, i, false)) {
                    opened++;
                }
            }
        }
        if (found == 0) {
            return fail(s, "movingday.unpack.none");
        }
        say(s, Texts.tr(t(s), "movingday.unpack.summary", (long) opened, (long) found));
        return opened;
    }

    // --- report ------------------------------------------------------------------------------------------------

    private static int report(CommandSourceStack s, String batch) {
        ServerState st = ServerState.get();
        try {
            BatchSummary summary = Reports.find(st, batch);
            if (summary == null) {
                return fail(s, "movingday.report.none");
            }
            if (!op(s) && s.getPlayer() != null && !s.getPlayer().getGameProfile().name().equals(summary.actor())) {
                say(s, Reports.card(summary, t(s), false, false));
                return 1;
            }
            Reports.details(st, summary, t(s), op(s), c -> say(s, c));
            return 1;
        } catch (IOException e) {
            return fail(s, "movingday.error.io", e.getMessage());
        }
    }

    // --- plan --------------------------------------------------------------------------------------------------

    private static int planList(CommandSourceStack s) {
        ServerState st = ServerState.get();
        Translations t = t(s);
        Plan plan = st.plans.effective();
        say(s, Texts.prefix().append(Texts.tr(t, "movingday.plan.list.header", (long) plan.leaving().size(),
                st.plans.file().toString())));
        for (LeavingEntry e : plan.leaving()) {
            MutableComponent line = Warnings.entryLine(e, t);
            line.append(Component.literal("  " + e.match() + " · blocks=" + (e.blocks() == null ? "default" : e.blocks().id())
                    + " items=" + e.effectiveItems().id() + " · " + e.source()).withStyle(ChatFormatting.DARK_GRAY));
            say(s, line);
        }
        if (st.plans.remoteUrl() != null) {
            var r = st.plans.remote();
            say(s, Texts.tr(t, "movingday.plan.remote", st.plans.remoteUrl(),
                    r == null ? "-" : r.source().name().toLowerCase(java.util.Locale.ROOT),
                    r == null || r.fetchedAt() == null ? "-" : r.fetchedAt().toString()).withStyle(ChatFormatting.GRAY));
        }
        return 1;
    }

    private static int planValidate(CommandSourceStack s) {
        ServerState st = ServerState.get();
        Translations t = t(s);
        List<Problem> problems = st.plans.problems();
        if (st.plans.remoteUrl() != null) {
            st.plans.refreshRemoteNow();
            say(s, Texts.tr(t, "movingday.plan.remote_refresh", st.plans.remoteUrl()).withStyle(ChatFormatting.GRAY));
            var r = st.plans.remote();
            if (r != null && r.failure() != null) {
                say(s, Texts.tr(t, "movingday.plan.remote_failed", r.failure()).withStyle(ChatFormatting.RED));
            }
        }
        if (problems.isEmpty() && st.settingsProblems().isEmpty()) {
            say(s, Texts.prefix().append(Texts.tr(t, "movingday.plan.valid").withStyle(ChatFormatting.GREEN)));
            return 1;
        }
        for (Problem p : problems) {
            say(s, problemLine(t, p, "plan"));
        }
        for (Problem p : st.settingsProblems()) {
            say(s, problemLine(t, p, "settings"));
        }
        return problems.stream().anyMatch(Problem::isError) ? 0 : 1;
    }

    private static MutableComponent problemLine(Translations t, Problem p, String where) {
        ChatFormatting color = p.severity() == Problem.Severity.ERROR ? ChatFormatting.RED
                : p.severity() == Problem.Severity.WARNING ? ChatFormatting.YELLOW : ChatFormatting.GRAY;
        return Component.literal(" • [" + where + (p.path().isEmpty() ? "" : " " + p.path()) + "] ").withStyle(color)
                .append(Texts.tr(t, p.key(), p.args().toArray()));
    }

    private static int reload(CommandSourceStack s) {
        ServerState st = ServerState.get();
        try {
            st.reloadSettings();
        } catch (IOException e) {
            return fail(s, "movingday.error.io", e.getMessage());
        }
        st.plans.load();
        if (st.plans.effective().auto().packBlocksOnChunkLoad()) {
            st.loadedChunks.enqueueAllLoaded();
        }
        say(s, Texts.prefix().append(Texts.tr(t(s), "movingday.plan.reloaded", (long) st.plans.effective().leaving().size(),
                (long) st.plans.problems().size())));
        return 1;
    }

    private static int planAdd(CommandSourceStack s, String modId, String removedIn) {
        ServerState st = ServerState.get();
        Translations t = t(s);
        Plan updated = PlanEdits.addMod(st.plans.local(), modId, removedIn);
        if (updated == null) {
            return fail(s, "movingday.plan.add.invalid", modId);
        }
        try {
            st.plans.saveLocal(updated);
        } catch (IOException e) {
            return fail(s, "movingday.error.io", e.getMessage());
        }
        if (!MovingDay.platform().isModLoaded(modId)) {
            say(s, Texts.tr(t, "movingday.plan.problem.unknown_mod", modId).withStyle(ChatFormatting.YELLOW));
        }
        say(s, Texts.prefix().append(Texts.tr(t, "movingday.plan.add.done", Warnings.describe(
                com.marvvinekk.movingday.core.plan.Match.parse("mod:" + modId)))));
        say(s, Texts.tr(t, "movingday.plan.add.next")
                .append(" ").append(Texts.button(Texts.tr(t, "movingday.ui.scan_loaded"), "/movingday scan loaded",
                        Texts.tr(t, "movingday.ui.scan_loaded")))
                .append(" ").append(Texts.button(Texts.tr(t, "movingday.ui.pack_loaded"), "/movingday pack loaded",
                        Texts.tr(t, "movingday.ui.pack_loaded"))));
        return 1;
    }

    private static int planRemove(CommandSourceStack s, String match) {
        ServerState st = ServerState.get();
        Plan updated = PlanEdits.remove(st.plans.local(), match.trim());
        if (updated == null) {
            return fail(s, "movingday.plan.remove.not_found", match);
        }
        try {
            st.plans.saveLocal(updated);
        } catch (IOException e) {
            return fail(s, "movingday.error.io", e.getMessage());
        }
        say(s, Texts.prefix().append(Texts.tr(t(s), "movingday.plan.remove.done", match)));
        return 1;
    }

    // --- parcels -----------------------------------------------------------------------------------------------

    private static int recover(CommandSourceStack s, UUID uuid, ServerPlayer target) throws CommandSyntaxException {
        ServerState st = ServerState.get();
        ServerPlayer p = target != null ? target : s.getPlayerOrException();
        try {
            ItemStack parcel = Parcels.recover(st, uuid, Texts.lang(p), s.getServer().registryAccess());
            if (parcel == null) {
                ParcelLedger.Entry e = st.ledger.get(uuid);
                return fail(s, e == null ? "movingday.parcel.unknown" : "movingday.parcel.not_sealed", uuid.toString());
            }
            if (!p.getInventory().add(parcel) || !parcel.isEmpty()) {
                p.drop(parcel, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
            say(s, Texts.tr(t(s), "movingday.parcel.recovered", uuid.toString(), p.getGameProfile().name()));
            MovingDay.LOG.info("Moving Day: {} recovered parcel {} for {}", s.getTextName(), uuid, p.getGameProfile().name());
            return 1;
        } catch (IOException e) {
            return fail(s, "movingday.unpack.store_broken", e.getMessage());
        }
    }

    private static int reseal(CommandSourceStack s, UUID uuid) {
        ServerState st = ServerState.get();
        try {
            if (!st.ledger.reseal(uuid, "op " + s.getTextName())) {
                return fail(s, st.ledger.get(uuid) == null ? "movingday.parcel.unknown" : "movingday.parcel.already_sealed",
                        uuid.toString());
            }
        } catch (IOException e) {
            return fail(s, "movingday.error.io", e.getMessage());
        }
        MovingDay.LOG.info("Moving Day: {} resealed parcel {}", s.getTextName(), uuid);
        say(s, Texts.tr(t(s), "movingday.parcel.resealed", uuid.toString()));
        return 1;
    }

    /** A parcel this world's ledger does not know (copied world, lost ledger): the op in hand vouches for it. */
    private static int adopt(CommandSourceStack s) throws CommandSyntaxException {
        ServerState st = ServerState.get();
        ServerPlayer p = s.getPlayerOrException();
        Parcels.Data d = Parcels.read(p.getMainHandItem());
        if (d == null) {
            return fail(s, "movingday.unpack.not_parcel");
        }
        if (st.ledger.get(d.uuid()) != null) {
            return fail(s, "movingday.parcel.known", d.uuid().toString());
        }
        try {
            st.ledger.seal(d.uuid(), d.id(), d.count(), d.batch(), d.sha256(), d.item() == null);
        } catch (IOException e) {
            return fail(s, "movingday.error.io", e.getMessage());
        }
        MovingDay.LOG.info("Moving Day: {} adopted parcel {}", s.getTextName(), d.uuid());
        say(s, Texts.tr(t(s), "movingday.parcel.adopted", d.uuid().toString()));
        return 1;
    }

    private static int gc(CommandSourceStack s, int days) {
        ServerState st = ServerState.get();
        List<ParcelLedger.Entry> old = st.ledger.openedOlderThan(Duration.ofDays(days), Instant.now());
        say(s, Texts.tr(t(s), "movingday.parcel.gc", (long) old.size(), (long) days, st.store.dir().toString()));
        int shown = 0;
        for (ParcelLedger.Entry e : old) {
            if (shown++ >= 20) {
                break;
            }
            say(s, Component.literal(" • " + e.uuid() + " " + e.itemId() + " ×" + e.count() + " (" + e.changed() + ")")
                    .withStyle(ChatFormatting.GRAY));
        }
        return old.size();
    }

    // --- jobs / reconcile --------------------------------------------------------------------------------------

    private static int jobs(CommandSourceStack s) {
        ServerState st = ServerState.get();
        Translations t = t(s);
        List<JobScheduler.Job> jobs = st.scheduler.jobs();
        if (jobs.isEmpty()) {
            say(s, Texts.tr(t, "movingday.jobs.none"));
            return 0;
        }
        for (JobScheduler.Job j : jobs) {
            String extra = j instanceof PackJob p ? " " + p.kind().name().toLowerCase(java.util.Locale.ROOT) + ", "
                    + p.batch().blocksDone() + " blocks, " + p.chunksLeft() + " chunks left" : "";
            say(s, Component.literal(" • " + j.id() + extra).append(" ").append(Texts.button(
                    Texts.tr(t, "movingday.ui.cancel"), "/movingday jobs cancel " + j.id(), Texts.tr(t, "movingday.ui.cancel"))));
        }
        say(s, Texts.tr(t, "movingday.jobs.tps", String.format(java.util.Locale.ROOT, "%.1f", st.tps()))
                .withStyle(ChatFormatting.GRAY));
        return jobs.size();
    }

    private static int cancel(CommandSourceStack s, String id) {
        ServerState st = ServerState.get();
        if (id == null) {
            int n = st.scheduler.jobs().size();
            st.scheduler.cancelAll();
            say(s, Texts.tr(t(s), "movingday.jobs.cancelled", (long) n));
            return n;
        }
        if (!st.scheduler.cancel(id)) {
            return fail(s, "movingday.jobs.unknown", id);
        }
        say(s, Texts.tr(t(s), "movingday.jobs.cancelled", 1L));
        return 1;
    }

    private static int reconcile(CommandSourceStack s) {
        ServerState st = ServerState.get();
        Translations t = t(s);
        try {
            List<Journal.Batch> open = Reconcile.unfinished(st);
            if (open.isEmpty()) {
                say(s, Texts.tr(t, "movingday.reconcile.none").withStyle(ChatFormatting.GREEN));
                return 0;
            }
            for (Journal.Batch b : open) {
                Reconcile.BatchResult r = Reconcile.check(st, b);
                say(s, Texts.tr(t, "movingday.reconcile.batch", b.batchId(),
                        (long) r.counts().getOrDefault(Reconciler.Status.APPLIED, 0),
                        (long) r.counts().getOrDefault(Reconciler.Status.NOT_APPLIED, 0),
                        (long) r.counts().getOrDefault(Reconciler.Status.PENDING, 0),
                        (long) r.counts().getOrDefault(Reconciler.Status.NEEDS_REVIEW, 0)));
                int shown = 0;
                for (Reconciler.StepResult step : r.steps()) {
                    if (step.status() == Reconciler.Status.NEEDS_REVIEW && shown++ < 10) {
                        Object pos = step.record().get("pos");
                        say(s, Component.literal("   ! " + step.record().get("block") + " " + pos).withStyle(ChatFormatting.RED));
                    }
                }
            }
            say(s, Texts.tr(t, "movingday.reconcile.note").withStyle(ChatFormatting.GRAY));
            return open.size();
        } catch (IOException e) {
            return fail(s, "movingday.error.io", e.getMessage());
        }
    }
}
