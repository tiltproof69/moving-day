package com.marvvinekk.movingday.core.plan;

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

    public ItemAction effectiveItems() {
        return items == null ? ItemAction.PARCEL : items;
    }

    public BlockAction effectiveBlocks(boolean hasBlockEntity) {
        if (blocks != null) {
            return blocks;
        }
        return hasBlockEntity ? BlockAction.PACK : BlockAction.WARN;
    }
}
