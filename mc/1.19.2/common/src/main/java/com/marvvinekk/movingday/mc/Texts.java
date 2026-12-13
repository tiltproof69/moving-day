package com.marvvinekk.movingday.mc;

import com.marvvinekk.movingday.core.i18n.Translations;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server-side translated chat text (R2 A8/A9). Every message is a
 * {@code translatable(<template in the player's language>, args)} (1.19.2 has no {@code translatableWithFallback}):
 * every client shows the server-side template.
 */
public final class Texts {
    private Texts() {
    }

    public static Translations lang(ServerPlayer player) {
        return Translations.forLanguage(player == null ? null : com.marvvinekk.movingday.MovingDay.platform().language(player));
    }

    public static Translations lang(CommandSourceStack source) {
        return lang(source.getPlayer());
    }

    /** Translated component; arguments may be components or plain values. */
    public static MutableComponent tr(Translations t, String key, Object... args) {
        Object[] a = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object o = args[i];
            a[i] = o instanceof Component || o == null ? (o == null ? "" : o)
                    : o instanceof Long || o instanceof Integer ? t.number(((Number) o).longValue()) : String.valueOf(o);
        }
        // 1.19.2 has no translatableWithFallback (1.19.4). A translatable component whose key is the template itself
        // shows the same text: a missing key is used as the format string, with the same %s substitution.
        return Component.translatable(t.template(key), a);
    }

    /** Plural-aware variant: picks {@code key.one/.few/.many/.other} for {@code n}; {@code n} is the first argument. */
    public static MutableComponent plural(Translations t, String key, long n, Object... more) {
        String cat = t.category(n);
        String k = key + "." + cat;
        if (!t.has(k)) {
            k = t.has(key + ".other") ? key + ".other" : key;
        }
        Object[] args = new Object[more.length + 1];
        args[0] = t.number(n);
        System.arraycopy(more, 0, args, 1, more.length);
        return tr(t, k, args);
    }

    /** Plain server-translated string (for item names/lore that must survive without the mod). */
    public static String str(Translations t, String key, Object... args) {
        return t.get(key, args);
    }

    public static MutableComponent prefix() {
        return Component.literal("[Moving Day] ").withStyle(ChatFormatting.GOLD);
    }

    /** A clickable button such as {@code [Confirm]}. The command must start with '/'. */
    public static MutableComponent button(Component label, String command, Component hover) {
        if (!command.startsWith("/")) {
            throw new IllegalArgumentException("click commands must start with /");
        }
        return Component.literal("[").append(label).append("]").withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
    }

    /** A button that only puts text into the chat box (used where the player must type something). */
    public static MutableComponent suggest(Component label, String command, Component hover) {
        return Component.literal("[").append(label).append("]").withStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
    }

    /** Clickable coordinates: ops teleport, others copy them. */
    public static MutableComponent coords(Translations t, String dimension, BlockPos pos, boolean op) {
        String text = pos.getX() + " " + pos.getY() + " " + pos.getZ();
        ClickEvent click = op
                ? new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/execute in " + dimension + " run tp @s " + pos.getX() + " " + (pos.getY() + 1) + " " + pos.getZ())
                : new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, text);
        Component hover = tr(t, op ? "movingday.ui.click_teleport" : "movingday.ui.click_copy");
        return Component.literal(text).withStyle(Style.EMPTY.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(click).withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
    }

    public static MutableComponent hover(MutableComponent text, Component hover) {
        return text.withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
    }
}
