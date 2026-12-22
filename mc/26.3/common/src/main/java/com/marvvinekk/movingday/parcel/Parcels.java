package com.marvvinekk.movingday.parcel;

import com.marvvinekk.movingday.MovingDay;
import com.marvvinekk.movingday.core.i18n.Translations;
import com.marvvinekk.movingday.core.parcel.ParcelLedger;
import com.marvvinekk.movingday.core.parcel.PayloadStore;
import com.marvvinekk.movingday.mc.Nbt;
import com.marvvinekk.movingday.mc.Stacks;
import com.marvvinekk.movingday.service.ServerState;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DamageResistant;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.ItemLore;
import org.jetbrains.annotations.Nullable;

/**
 * Parcels (SPEC 4.6): a vanilla carrier item holding the full serialized data of one stack. One payload key on
 * every version ({@code movingday:parcel} inside {@code minecraft:custom_data}); the legacy key
 * {@code MovingDayParcel} is accepted on read (R2 A3).
 */
public final class Parcels {
    public static final String KEY = "movingday:parcel";
    public static final String LEGACY_KEY = "MovingDayParcel";
    public static final int FORMAT = 1;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
            .withZone(ZoneId.systemDefault());

    private Parcels() {
    }

    /** Parsed parcel payload. {@code item} is null when the payload lives only in the store. */
    public record Data(UUID uuid, String id, String mod, int count, int dataVersion, long createdAt, String batch,
                       String sha256, @Nullable CompoundTag item, boolean block) {
    }

    @Nullable
    private static CompoundTag payloadTag(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        CompoundTag root = data.copyTag();
        return root.getCompound(KEY).or(() -> root.getCompound(LEGACY_KEY)).orElse(null);
    }

    public static boolean isParcel(ItemStack stack) {
        return payloadTag(stack) != null;
    }

    @Nullable
    public static Data read(ItemStack stack) {
        CompoundTag p = payloadTag(stack);
        if (p == null) {
            return null;
        }
        // uuid stays an int array (the 1.20.5+ putUUID format), so parcels from older versions still read
        UUID uuid = p.read("uuid", UUIDUtil.CODEC).orElse(null);
        String id = p.getString("id").orElse(null);
        if (uuid == null || id == null) {
            return null;
        }
        return new Data(uuid, id, p.getStringOr("mod", ""), p.getIntOr("count", 0),
                p.getIntOr("dataVersion", 0), p.getLongOr("createdAt", 0L), p.getStringOr("batch", ""),
                p.getStringOr("sha256", ""), p.getCompound("item").orElse(null), p.getBooleanOr("block", false));
    }

    public static Item baseItem(ServerState st) {
        Identifier rl = Identifier.tryParse(st.settings().parcelBaseItem());
        Item item = rl == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(rl);
        return item == Items.AIR ? Items.STRUCTURE_BLOCK : item;
    }

    /** Display name that survives without the mod's language file. */
    public static String name(ItemStack stack) {
        String s = stack.getHoverName().getString();
        if (s.equals(stack.getItem().getDescriptionId())) {
            String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            StringBuilder sb = new StringBuilder();
            for (String w : path.split("[_/]")) {
                if (!w.isEmpty()) {
                    sb.append(sb.length() == 0 ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
                }
            }
            return sb.toString();
        }
        return s;
    }

    /**
     * Creates one parcel for {@code original} (count ≤ min(maxStackSize, 64), caller splits). Order (R2 A2):
     * payload file (insurance copy, temp → fsync → rename) → ledger SEALED (fsync) → the item.
     */
    public static ItemStack create(ServerState st, ItemStack original, String batch, Translations t, boolean block,
                                   HolderLookup.Provider registries) throws IOException {
        if (original.isEmpty() || isParcel(original)) {
            throw new IllegalArgumentException("nothing to parcel");
        }
        UUID uuid = UUID.randomUUID();
        CompoundTag item = Stacks.save(original, registries);
        int dataVersion = Stacks.currentDataVersion();
        CompoundTag file = new CompoundTag();
        file.putInt("dataVersion", dataVersion);
        file.put("item", item);
        byte[] bytes = Nbt.toBytes(file);
        boolean external = bytes.length > st.settings().parcelInlineLimitBytes();
        String sha = st.store.write(uuid, bytes);
        String id = Stacks.id(original);
        st.ledger.seal(uuid, id, original.getCount(), batch, sha, external);
        return build(st, uuid, original, id, dataVersion, Instant.now().toEpochMilli(), batch, sha,
                external ? null : item, block, t);
    }

    private static ItemStack build(ServerState st, UUID uuid, ItemStack original, String id, int dataVersion,
                                   long createdAt, String batch, String sha, @Nullable CompoundTag item, boolean block,
                                   Translations t) {
        String mod = id.contains(":") ? id.substring(0, id.indexOf(':')) : "minecraft";
        CompoundTag payload = new CompoundTag();
        payload.putInt("v", FORMAT);
        payload.store("uuid", UUIDUtil.CODEC, uuid);
        payload.putString("id", id);
        payload.putString("mod", mod);
        payload.putInt("count", original.getCount());
        payload.putInt("dataVersion", dataVersion);
        payload.putLong("createdAt", createdAt);
        payload.putString("batch", batch == null ? "" : batch);
        payload.putString("sha256", sha);
        if (block) {
            payload.putBoolean("block", true);
        }
        if (item != null) {
            payload.put("item", item);
        }
        CompoundTag root = new CompoundTag();
        root.put(KEY, payload);

        ItemStack p = new ItemStack(baseItem(st), 1);
        p.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        String modName = MovingDay.platform().modName(mod);
        Style plain = Style.EMPTY.withItalic(false);
        p.set(DataComponents.CUSTOM_NAME, Component.literal(
                t.get("movingday.parcel.name", name(original), t.number(original.getCount()))).withStyle(plain));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.literal(t.get("movingday.parcel.lore.from", modName)).withStyle(plain.withColor(0xAAAAAA)));
        if (block) {
            lore.add(Component.literal(t.get("movingday.parcel.lore.block")).withStyle(plain.withColor(0xAAAAAA)));
        }
        lore.add(Component.literal(t.get("movingday.parcel.lore.packed", DATE.format(Instant.ofEpochMilli(createdAt))))
                .withStyle(plain.withColor(0xAAAAAA)));
        lore.add(Component.literal(t.get("movingday.parcel.lore.opens", modName)).withStyle(plain.withColor(0xFFAA00)));
        p.set(DataComponents.LORE, new ItemLore(lore));
        p.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        p.set(DataComponents.MAX_STACK_SIZE, 1);
        p.set(DataComponents.RARITY, Rarity.EPIC);
        // 26.x look (SPEC 4.6, R2 A4): fire and lava proof, renders as a bundle without a resource pack, no tooltip noise
        p.set(DataComponents.DAMAGE_RESISTANT, new DamageResistant(
                st.server.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypeTags.IS_FIRE)));
        p.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("bundle"));
        p.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT
                .withHidden(DataComponents.DAMAGE_RESISTANT, true)
                .withHidden(DataComponents.MAX_STACK_SIZE, true));
        return p;
    }

    /** Result of an unpack attempt; {@code stack} is non-empty only on success. */
    public record Opened(ItemStack stack, String messageKey, Object... args) {
        public boolean ok() {
            return !stack.isEmpty();
        }
    }

    /**
     * Two-phase unpack (R2 A2/A7): ledger OPENING (fsync) → strict decode → caller swaps the item in the same
     * tick → OPENED after the next world saves. On any error the parcel stays sealed.
     */
    public static Opened open(ServerState st, ItemStack parcel, HolderLookup.Provider registries) {
        Data d = read(parcel);
        if (d == null) {
            return new Opened(ItemStack.EMPTY, "movingday.unpack.not_parcel");
        }
        String modName = MovingDay.platform().modName(d.mod());
        ParcelLedger.OpenCheck check = st.ledger.canOpen(d.uuid());
        switch (check) {
            case UNKNOWN:
                return new Opened(ItemStack.EMPTY, "movingday.unpack.unknown", d.uuid().toString());
            case ALREADY_OPENING:
                return new Opened(ItemStack.EMPTY, "movingday.unpack.opening");
            case ALREADY_OPENED:
                return new Opened(ItemStack.EMPTY, "movingday.unpack.opened", d.uuid().toString());
            default:
                break;
        }
        Identifier rl = Identifier.tryParse(d.id());
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
            return new Opened(ItemStack.EMPTY, "movingday.unpack.mod_missing", modName);
        }
        CompoundTag item = d.item();
        int dataVersion = d.dataVersion();
        if (item == null) {
            try {
                CompoundTag file = Nbt.fromBytes(st.store.read(d.uuid(), d.sha256()));
                item = file.getCompoundOrEmpty("item");
                dataVersion = file.getIntOr("dataVersion", 0);
            } catch (PayloadStore.PayloadException e) {
                return new Opened(ItemStack.EMPTY, "movingday.unpack.store_broken", e.getMessage());
            } catch (IOException e) {
                return new Opened(ItemStack.EMPTY, "movingday.unpack.store_broken", e.toString());
            }
        }
        try {
            if (!st.ledger.beginOpen(d.uuid())) {
                return new Opened(ItemStack.EMPTY, "movingday.unpack.opening");
            }
        } catch (IOException e) {
            return new Opened(ItemStack.EMPTY, "movingday.unpack.ledger_error", e.toString());
        }
        Stacks.Decoded decoded = Stacks.decodeStrict(item, dataVersion, registries);
        String error = decoded.error();
        if (error == null && !Stacks.id(decoded.stack()).equals(d.id())) {
            error = "item id changed to " + Stacks.id(decoded.stack());
        }
        if (error == null && decoded.stack().getCount() != d.count()) {
            error = "count " + decoded.stack().getCount() + " instead of " + d.count();
        }
        if (error != null) {
            try {
                st.ledger.abortOpen(d.uuid(), error);
            } catch (IOException e) {
                MovingDay.LOG.error("Moving Day: cannot record failed unpack of {}", d.uuid(), e);
            }
            return new Opened(ItemStack.EMPTY, "movingday.unpack.decode_failed", error);
        }
        return new Opened(decoded.stack(), "movingday.unpack.done", name(decoded.stack()),
                (long) decoded.stack().getCount());
    }

    /**
     * Decodes a parcel's payload without touching the ledger (inspection, crash-harness counting). Returns the
     * decoded stack or an error; never changes anything.
     */
    public static Stacks.Decoded peek(ServerState st, ItemStack parcel, HolderLookup.Provider registries) {
        Data d = read(parcel);
        if (d == null) {
            return new Stacks.Decoded(ItemStack.EMPTY, "not a parcel");
        }
        CompoundTag item = d.item();
        int dataVersion = d.dataVersion();
        if (item == null) {
            try {
                CompoundTag file = Nbt.fromBytes(st.store.read(d.uuid(), d.sha256()));
                item = file.getCompoundOrEmpty("item");
                dataVersion = file.getIntOr("dataVersion", 0);
            } catch (IOException e) {
                return new Stacks.Decoded(ItemStack.EMPTY, "payload: " + e.getMessage());
            }
        }
        return Stacks.decodeStrict(item, dataVersion, registries);
    }

    /** Undoes {@link #open} when the item could not be handed over (back to SEALED). */
    public static void abort(ServerState st, ItemStack parcel, String reason) {
        Data d = read(parcel);
        if (d != null) {
            try {
                st.ledger.abortOpen(d.uuid(), reason);
            } catch (IOException e) {
                MovingDay.LOG.error("Moving Day: cannot record failed unpack of {}", d.uuid(), e);
            }
        }
    }

    /**
     * Op recovery (R2 A2): rebuilds a parcel item from the payload store. Only for SEALED ledger entries (a parcel
     * that was opened must be resealed explicitly first), so the same contents cannot exist twice by accident.
     */
    @Nullable
    public static ItemStack recover(ServerState st, UUID uuid, Translations t, HolderLookup.Provider registries)
            throws IOException {
        ParcelLedger.Entry e = st.ledger.get(uuid);
        if (e == null || st.ledger.canOpen(uuid) != ParcelLedger.OpenCheck.OK) {
            return null;
        }
        CompoundTag file = Nbt.fromBytes(st.store.read(uuid, e.sha256()));
        CompoundTag item = file.getCompoundOrEmpty("item");
        Stacks.Decoded decoded = Stacks.decodeStrict(item, file.getIntOr("dataVersion", 0), registries);
        ItemStack shown = decoded.ok() ? decoded.stack() : new ItemStack(Items.BARRIER, Math.max(1, e.count()));
        if (!decoded.ok()) {
            shown.set(DataComponents.CUSTOM_NAME, Component.literal(e.itemId()));
        }
        return build(st, uuid, shown, e.itemId(), file.getIntOr("dataVersion", 0), e.created().toEpochMilli(), e.batch(),
                e.sha256(), e.external() ? null : item, false, t);
    }
}
