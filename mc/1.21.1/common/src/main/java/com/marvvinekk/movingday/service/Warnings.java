package com.marvvinekk.movingday.service;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.plan.ItemAction;
import com.marvvinekk.movingday.core.plan.LeavingEntry;
import com.marvvinekk.movingday.core.plan.Match;
import com.marvvinekk.movingday.core.plan.Plan;
import com.marvvinekk.movingday.mc.Texts;
import com.marvvinekk.movingday.parcel.Parcels;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** "Leaving soon" card on login and rate-limited action-bar warnings (SPEC 4.3). */
public final class Warnings {
    private static final long ACTION_BAR_COOLDOWN_TICKS = 60;
    private static final int MAX_CARD_LINES = 5;

    private final Map<UUID, Long> lastCard = new HashMap<>();
    private final Map<UUID, Long> lastActionBar = new HashMap<>();

    /** Sends the card if any leaving entry applies and the cooldown passed. */
    public void loginCard(ServerState st, ServerPlayer player) {
        Plan plan = st.plans.effective();
        if (plan.leaving().isEmpty() || !plan.reminders().onLogin()) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastCard.get(player.getUUID());
        long cooldown = plan.reminders().cooldownMinutes() * 60_000L;
        if (last != null && now - last < cooldown) {
            return;
        }
        lastCard.put(player.getUUID(), now);
        player.sendSystemMessage(card(plan, Texts.lang(player)));
    }

    public static MutableComponent card(Plan plan, Translations t) {
        MutableComponent c = Texts.prefix();
        if (plan.pack() != null && plan.pack().name() != null) {
            c.append(Texts.tr(t, "movingday.card.title_pack", plan.pack().name()).withStyle(ChatFormatting.YELLOW));
        } else {
            c.append(Texts.tr(t, "movingday.card.title").withStyle(ChatFormatting.YELLOW));
        }
        List<LeavingEntry> entries = plan.leaving();
        for (int i = 0; i < entries.size() && i < MAX_CARD_LINES; i++) {
            LeavingEntry e = entries.get(i);
            c.append("\n").append(entryLine(e, t));
        }
        if (entries.size() > MAX_CARD_LINES) {
            c.append("\n").append(Texts.tr(t, "movingday.card.more", (long) (entries.size() - MAX_CARD_LINES))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (plan.notice() != null) {
            c.append("\n").append(Component.literal(plan.notice()).withStyle(ChatFormatting.ITALIC));
        }
        c.append("\n")
                .append(Texts.button(Texts.tr(t, "movingday.card.what"), "/movingday scan me",
                        Texts.tr(t, "movingday.card.what.hover")))
                .append(" ")
                .append(Texts.button(Texts.tr(t, "movingday.card.pack"), "/movingday pack me",
                        Texts.tr(t, "movingday.card.pack.hover")));
        return c;
    }

    public static MutableComponent entryLine(LeavingEntry e, Translations t) {
        MutableComponent line = Component.literal(" • ").append(Component.literal(describe(e.match())).withStyle(ChatFormatting.WHITE));
        if (e.removedIn() != null) {
            line.append(" ").append(Texts.tr(t, "movingday.card.leaves_in", e.removedIn()));
        } else {
            line.append(" ").append(Texts.tr(t, "movingday.card.leaves_soon"));
        }
        String why = e.message() != null ? e.message() : e.reason();
        if (why != null) {
            line.append(Component.literal(" — " + why).withStyle(ChatFormatting.GRAY));
        }
        if (e.items() == ItemAction.SWAP && e.replacement() != null) {
            line.append(" ").append(Texts.tr(t, "movingday.card.swap", e.replacement()).withStyle(ChatFormatting.GRAY));
        }
        return line;
    }

    /** Human description of a match: the mod's display name, or the id. */
    public static String describe(Match m) {
        return m.kind() == Match.Kind.MOD ? MovingDay.platform().modName(m.value()) : m.value();
    }

    private boolean rateLimited(ServerPlayer player, long ticks) {
        Long last = lastActionBar.get(player.getUUID());
        if (last != null && ticks - last < ACTION_BAR_COOLDOWN_TICKS) {
            return true;
        }
        lastActionBar.put(player.getUUID(), ticks);
        return false;
    }

    /** Right-click / place / break on a leaving block. */
    public void block(ServerState st, ServerPlayer player, BlockState state) {
        LeavingEntry e = Leaving.forBlock(st.plans.index(), state);
        if (e == null || rateLimited(player, st.ticks())) {
            return;
        }
        Translations t = Texts.lang(player);
        String name = Parcels.name(new ItemStack(state.getBlock().asItem()));
        player.displayClientMessage((e.removedIn() == null ? Texts.tr(t, "movingday.warn.block_soon", name)
                : Texts.tr(t, "movingday.warn.block", name, e.removedIn())).withStyle(ChatFormatting.GOLD), true);
    }

    /** Using, picking up or crafting a leaving item. */
    public void item(ServerState st, ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty() || Parcels.isParcel(stack)) {
            return;
        }
        LeavingEntry e = Leaving.forItem(st.plans.index(), stack);
        if (e == null || e.effectiveItems() == ItemAction.KEEP || rateLimited(player, st.ticks())) {
            return;
        }
        Translations t = Texts.lang(player);
        player.displayClientMessage((e.removedIn() == null ? Texts.tr(t, "movingday.warn.item_soon", Parcels.name(stack))
                : Texts.tr(t, "movingday.warn.item", Parcels.name(stack), e.removedIn())).withStyle(ChatFormatting.GOLD), true);
    }

    public void forget(ServerPlayer player) {
        lastActionBar.remove(player.getUUID());
    }
}
