package com.marvvinekk.movingday.pack;

import com.marvvinekk.movingday.core.json.Json;
import com.marvvinekk.movingday.core.report.BatchSummary;
import com.marvvinekk.movingday.mc.Texts;
import com.marvvinekk.movingday.service.ServerState;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /movingday pack me} and auto mode on join (SPEC 4.5 "Items", 4.9): leaving stacks in the inventory
 * (armour and offhand included) and the ender chest are replaced in their own slot by their parcel or
 * replacement. Parcels from nested containers go to the inventory; if it is full they are dropped at the player
 * as guarded item entities (cannot burn, explode or despawn).
 */
public final class PlayerPacker {
    private PlayerPacker() {
    }

    public record Outcome(int parcels, int swaps, long parcelledItems, long swappedItems, int dropped, String batch,
                          int failures) {
        public boolean any() {
            return parcels + swaps > 0;
        }
    }

    public static Outcome pack(ServerState st, ServerPlayer player, String scope) throws IOException {
        st.assertServerThread();
        HolderLookup.Provider reg = player.level().getServer().registryAccess();
        if (!hasWork(st, player, reg)) {
            return new Outcome(0, 0, 0, 0, 0, null, 0);
        }
        Batch b = new Batch(st, scope, player, player.getGameProfile().name(), false, Texts.lang(player));
        ItemProcessor proc = new ItemProcessor(st, b.index, b.id, b.t, reg, false);
        List<ItemStack> outside = new ArrayList<>();
        processContainer(player.getInventory(), proc, outside);
        processContainer(player.getEnderChestInventory(), proc, outside);
        int dropped = 0;
        for (ItemStack s : outside) {
            player.getInventory().add(s);
            if (!s.isEmpty()) {
                Crates.dropGuarded(player.level(), player.blockPosition(), s);
                dropped++;
            }
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        List<Object> ids = new ArrayList<>();
        for (UUID u : proc.parcelIds) {
            ids.add(u.toString());
        }
        b.record(Json.obj("type", "items", "player", player.getUUID().toString(), "parcels", ids,
                "swaps", (long) proc.swaps, "parcelledItems", proc.parcelledItems, "swappedItems", proc.swappedItems,
                "dropped", dropped == 0 ? null : (long) dropped, "failures", proc.failures == 0 ? null : (long) proc.failures));
        b.itemParcels = proc.parcels;
        b.itemSwaps = proc.swaps;
        BatchSummary summary = b.finish();
        return new Outcome(proc.parcels, proc.swaps, proc.parcelledItems, proc.swappedItems, dropped, summary.batchId(),
                proc.failures);
    }

    /** Dry run: would anything change? */
    public static boolean hasWork(ServerState st, ServerPlayer player, HolderLookup.Provider reg) {
        ItemProcessor dry = new ItemProcessor(st, st.plans.index(), "dry", Texts.lang(player), reg, true);
        for (Container c : List.of(player.getInventory(), player.getEnderChestInventory())) {
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack s = c.getItem(i);
                if (!s.isEmpty() && dry.process(s, 0).changed(s)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void processContainer(Container c, ItemProcessor proc, List<ItemStack> outside) {
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.isEmpty()) {
                continue;
            }
            ItemProcessor.Out o = proc.process(s, 0);
            if (o.changed(s)) {
                c.setItem(i, o.inPlace());
                outside.addAll(o.outside());
            }
        }
        c.setChanged();
    }
}
