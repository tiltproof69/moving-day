package com.marvvinekk.movingday.core.plan;

/**
 * One thing that leaves the pack. {@code blocks}/{@code items} are null when not set (defaults apply:
 * block entity → pack, plain block → warn, item → parcel).
 *
 * @param source where the entry came from ("local" or "remote")
 */
public record LeavingEntry(Match match, String removedIn, String reason, String message, BlockAction blocks,
                           ItemAction items, String replacement, String source) {
    public static final String LOCAL = "local";
    public static final String REMOTE = "remote";

    public LeavingEntry withSource(String newSource) {
        return new LeavingEntry(match, removedIn, reason, message, blocks, items, replacement, newSource);
    }

    public LeavingEntry withItems(ItemAction newItems) {
        return new LeavingEntry(match, removedIn, reason, message, blocks, newItems, replacement, source);
    }

    /** Item action with the default applied. */
    public ItemAction effectiveItems() {
        return items == null ? ItemAction.PARCEL : items;
    }

    /** Block action with the default applied. */
    public BlockAction effectiveBlocks(boolean hasBlockEntity) {
        if (blocks != null) {
            return blocks;
        }
        return hasBlockEntity ? BlockAction.PACK : BlockAction.WARN;
    }
}
