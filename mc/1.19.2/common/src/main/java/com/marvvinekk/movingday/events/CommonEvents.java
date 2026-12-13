package com.marvvinekk.movingday.events;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.job.JobScheduler;
import com.marvvinekk.movingday.core.journal.Journal;
import com.marvvinekk.movingday.core.plan.Plan;
import com.marvvinekk.movingday.mc.Texts;
import com.marvvinekk.movingday.pack.Batch;
import com.marvvinekk.movingday.pack.DropWatch;
import com.marvvinekk.movingday.pack.PackJob;
import com.marvvinekk.movingday.pack.Permissions;
import com.marvvinekk.movingday.pack.PlayerPacker;
import com.marvvinekk.movingday.parcel.Parcels;
import com.marvvinekk.movingday.service.Reconcile;
import com.marvvinekk.movingday.service.ServerState;
import java.io.IOException;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Loader-independent event handlers. Each loader subscribes to its own events and calls these. Chunk handlers only
 * record positions; everything else runs on the server thread.
 */
public final class CommonEvents {
    /** Language is known only after the client reports its options (R2 A8): wait 40 ticks after login. */
    public static final int LOGIN_DELAY_TICKS = 40;

    /**
     * A client that is still busy when it joins (first start, a big pack) can report its options seconds later. While
     * the language still reads as the default "en_us", keep checking once a second until this many ticks after login.
     */
    public static final int LANGUAGE_WAIT_TICKS = 200;

    private CommonEvents() {
    }

    public static void serverStarting(MinecraftServer server) {
        ServerState.start(server);
    }

    public static void serverStarted(MinecraftServer server) {
        ServerState st = ServerState.get();
        st.plans.load();
        try {
            List<Journal.Batch> open = Reconcile.unfinished(st);
            if (!open.isEmpty()) {
                MovingDay.LOG.warn("Moving Day: {} unfinished batch(es) from an earlier run (the server stopped while "
                        + "packing). Nothing is replayed; ops can check them with /movingday reconcile", open.size());
            }
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: cannot read the journal folder", e);
        }
        if (st.plans.effective().auto().packBlocksOnChunkLoad()) {
            st.loadedChunks.enqueueAllLoaded();
        }
    }

    public static void serverStopping(MinecraftServer server) {
        ServerState st = ServerState.maybe();
        if (st != null) {
            st.scheduler.cancelAll();
        }
    }

    /** After the final (flushing) save: confirm opened parcels, close files. */
    public static void serverStopped(MinecraftServer server) {
        ServerState st = ServerState.maybe();
        if (st != null) {
            st.onWorldSaved(true);
        }
        ServerState.stop();
    }

    public static void serverTick(MinecraftServer server) {
        ServerState st = ServerState.maybe();
        if (st == null) {
            return;
        }
        Plan plan = st.plans.effective();
        if (plan.auto().packBlocksOnChunkLoad() && st.loadedChunks.hasAuto() && !autoRunning(st)) {
            st.scheduler.submit(PackJob.auto(st, new Batch(st, "auto", null, "auto", false,
                    Translations.forLanguage(null))));
        }
        st.tick();
    }

    private static boolean autoRunning(ServerState st) {
        for (JobScheduler.Job j : st.scheduler.jobs()) {
            if (j instanceof PackJob p && p.kind() == PackJob.Kind.AUTO) {
                return true;
            }
        }
        return false;
    }

    /** A world save happened. {@code flushed}: the loader knows the writes reached the disk. */
    public static void worldSaved(MinecraftServer server, boolean flushed) {
        ServerState st = ServerState.maybe();
        if (st != null) {
            st.onWorldSaved(flushed);
        }
    }

    public static void playerJoined(ServerPlayer player) {
        ServerState st = ServerState.maybe();
        if (st == null) {
            return;
        }
        afterLanguage(st, player, LANGUAGE_WAIT_TICKS - LOGIN_DELAY_TICKS, () -> {
            if (player.hasDisconnected()) {
                return;
            }
            Plan plan = st.plans.effective();
            if (plan.auto().packInventoriesOnJoin()) {
                try {
                    PlayerPacker.Outcome o = PlayerPacker.pack(st, player, "join");
                    if (o.any()) {
                        Translations t = Texts.lang(player);
                        player.sendSystemMessage(Texts.prefix().append(Texts.tr(t, "movingday.pack.me.done",
                                (long) o.parcels(), (long) o.swaps())));
                    }
                } catch (IOException | RuntimeException e) {
                    MovingDay.LOG.error("Moving Day: auto pack on join failed for {}", player.getGameProfile().getName(), e);
                }
            }
            st.warnings.loginCard(st, player);
            if (player.hasPermissions(Permissions.OP)) {
                opNotices(st, player);
            }
        });
    }

    private static void afterLanguage(ServerState st, ServerPlayer player, int ticksLeft, Runnable task) {
        st.later(LOGIN_DELAY_TICKS, () -> waitForLanguage(st, player, ticksLeft, task));
    }

    private static void waitForLanguage(ServerState st, ServerPlayer player, int ticksLeft, Runnable task) {
        String lang = MovingDay.platform().language(player);
        if (ticksLeft > 0 && !player.hasDisconnected() && (lang == null || "en_us".equals(lang))) {
            st.later(20, () -> waitForLanguage(st, player, ticksLeft - 20, task));
            return;
        }
        task.run();
    }

    private static void opNotices(ServerState st, ServerPlayer player) {
        Translations t = Texts.lang(player);
        try {
            int open = Reconcile.unfinished(st).size();
            if (open > 0) {
                player.sendSystemMessage(Texts.prefix().append(Texts.tr(t, "movingday.notice.unfinished", (long) open))
                        .append(" ").append(Texts.button(Texts.tr(t, "movingday.ui.check"), "/movingday reconcile",
                                Texts.tr(t, "movingday.ui.check"))));
            }
        } catch (IOException e) {
            MovingDay.LOG.error("Moving Day: cannot read the journal folder", e);
        }
        int problems = (int) st.plans.problems().stream().filter(p -> p.isError()).count();
        if (problems > 0) {
            player.sendSystemMessage(Texts.prefix().append(Texts.tr(t, "movingday.notice.plan_errors", (long) problems))
                    .append(" ").append(Texts.button(Texts.tr(t, "movingday.ui.check"), "/movingday plan validate",
                            Texts.tr(t, "movingday.ui.check"))).withStyle(ChatFormatting.RED));
        }
    }

    public static void playerLeft(ServerPlayer player) {
        ServerState st = ServerState.maybe();
        if (st != null) {
            st.warnings.forget(player);
        }
    }

    public static void chunkLoaded(ResourceKey<Level> dim, ChunkPos pos) {
        ServerState st = ServerState.maybe();
        if (st != null) {
            st.loadedChunks.loaded(dim, pos.toLong(), st.plans.effective().auto().packBlocksOnChunkLoad());
        }
    }

    public static void chunkUnloaded(ResourceKey<Level> dim, ChunkPos pos) {
        ServerState st = ServerState.maybe();
        if (st != null) {
            st.loadedChunks.unloaded(dim, pos.toLong());
        }
    }

    /** Drop watch + parcel guard (R2 A15). */
    public static void entityJoined(Entity entity) {
        DropWatch.onEntityJoin(entity);
        if (entity instanceof ItemEntity item && Parcels.isParcel(item.getItem())) {
            item.setUnlimitedLifetime();
            item.setInvulnerable(true);
        }
    }

    /**
     * Right-click with an item (in the air or on a block). Parcels open instead of being used or placed; returns
     * true if the vanilla action must be cancelled.
     */
    public static boolean useItem(ServerPlayer player, InteractionHand hand) {
        ServerState st = ServerState.maybe();
        if (st == null) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (Parcels.isParcel(held)) {
            int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : 40;
            unpackSlot(st, player, slot, true);
            return true;
        }
        st.warnings.item(st, player, held);
        return false;
    }

    /** Right-click on a block. Returns true to cancel (parcel in hand). */
    public static boolean useBlock(ServerPlayer player, InteractionHand hand, BlockPos pos) {
        ServerState st = ServerState.maybe();
        if (st == null) {
            return false;
        }
        if (Parcels.isParcel(player.getItemInHand(hand))) {
            return useItem(player, hand);
        }
        st.warnings.block(st, player, player.getLevel().getBlockState(pos));
        st.warnings.item(st, player, player.getItemInHand(hand)); // placing a leaving block (rate-limited together)
        return false;
    }

    public static void blockPlacedOrBroken(ServerPlayer player, BlockState state) {
        ServerState st = ServerState.maybe();
        if (st != null) {
            st.warnings.block(st, player, state);
        }
    }

    public static void itemPickedUpOrCrafted(ServerPlayer player, ItemStack stack) {
        ServerState st = ServerState.maybe();
        if (st != null) {
            st.warnings.item(st, player, stack);
        }
    }

    /** Opens the parcel in {@code slot}; replies to the player. Returns true on success. */
    public static boolean unpackSlot(ServerState st, ServerPlayer player, int slot, boolean actionBar) {
        st.assertServerThread();
        Translations t = Texts.lang(player);
        ItemStack parcel = player.getInventory().getItem(slot);
        Parcels.Opened o = Parcels.open(st, parcel, player.server.registryAccess());
        Component msg = Texts.tr(t, o.messageKey(), o.args());
        if (!o.ok()) {
            player.displayClientMessage(msg.copy().withStyle(ChatFormatting.RED), actionBar);
            return false;
        }
        if (player.getInventory().getItem(slot) != parcel) {
            Parcels.abort(st, parcel, "slot changed");
            return false;
        }
        player.getInventory().setItem(slot, o.stack());
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        player.displayClientMessage(msg.copy().withStyle(ChatFormatting.GREEN), actionBar);
        return true;
    }
}
