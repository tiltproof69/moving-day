package com.marvvinekk.movingday.pack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

/**
 * Detects anything a block drops while Moving Day removes it (SPEC 4.5 step 5, R2 R1). Two sources: the loaders'
 * entity-join events (anywhere in the level, while the watch is open) and a before/after diff of item entities
 * around the block (catches entities added to sections that are not tracked yet). The whole watch runs
 * synchronously on the server thread, so nothing else can spawn entities meanwhile.
 */
public final class DropWatch implements AutoCloseable {
    private static DropWatch active;

    private final ServerLevel level;
    private final AABB box;
    private final Set<UUID> before = new HashSet<>();
    private final List<Entity> caught = new ArrayList<>();

    private DropWatch(ServerLevel level, BlockPos pos) {
        this.level = level;
        this.box = new AABB(pos).inflate(4);
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, DropWatch::isDrop)) {
            before.add(e.getUUID());
        }
    }

    public static DropWatch begin(ServerLevel level, BlockPos pos) {
        if (active != null) {
            throw new IllegalStateException("drop watch already open");
        }
        active = new DropWatch(level, pos);
        return active;
    }

    static boolean isDrop(Entity e) {
        return e instanceof ItemEntity || e instanceof ExperienceOrb;
    }

    /** Loader hook: entity joined a level. */
    public static void onEntityJoin(Entity entity) {
        DropWatch w = active;
        if (w != null && isDrop(entity) && entity.getLevel() == w.level && !w.caught.contains(entity)) {
            w.caught.add(entity);
        }
    }

    /** Everything dropped so far. */
    public List<Entity> drops() {
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, DropWatch::isDrop)) {
            if (!before.contains(e.getUUID()) && !caught.contains(e)) {
                caught.add(e);
            }
        }
        return caught;
    }

    /** Removes every dropped entity (used when the block is rolled back). */
    public void discardDrops() {
        for (Entity e : drops()) {
            e.discard();
        }
    }

    @Override
    public void close() {
        if (active == this) {
            active = null;
        }
    }
}
