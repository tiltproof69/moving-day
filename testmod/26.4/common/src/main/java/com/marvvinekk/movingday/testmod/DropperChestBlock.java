package com.marvvinekk.movingday.testmod;

/**
 * A container that always spills a stick when it is removed, whatever the update flags (SPEC 7.1). On 26.x flag 256
 * skips {@code preRemoveSideEffects} and neighbour hooks need flag 1, so the spill lives in
 * {@link TestChestBlockEntity#setRemoved()}, which runs on every removal.
 */
public class DropperChestBlock extends TestChestBlock {
    public DropperChestBlock(Properties properties) {
        super(properties);
    }
}
