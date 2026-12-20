package com.king_tajin.winter_enchantments.util;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Predicate;

public final class TimedBlockTracker {

    private final Map<ResourceKey<Level>, Map<BlockPos, Long>> entries = new HashMap<>();
    private final Predicate<BlockState> removable;

    public TimedBlockTracker(Predicate<BlockState> removable) {
        this.removable = removable;
    }

    public void track(Level level, BlockPos pos, long removalTime) {
        entries.computeIfAbsent(level.dimension(), _ -> new HashMap<>())
                .put(pos.immutable(), removalTime);
    }

    public void tick(ServerLevel level) {
        long currentTime = level.getGameTime();
        sweep(level, entry -> currentTime >= entry.getValue());
    }

    public void unloadChunk(ServerLevel level, ChunkPos chunkPos) {
        sweep(level, entry -> ChunkPos.containing(entry.getKey()).equals(chunkPos));
    }

    public void clear(ServerLevel level) {
        entries.remove(level.dimension());
    }

    private void sweep(ServerLevel level, Predicate<Map.Entry<BlockPos, Long>> selector) {
        ResourceKey<Level> dimension = level.dimension();
        Map<BlockPos, Long> levelEntries = entries.get(dimension);

        if (levelEntries == null) {
            return;
        }

        Iterator<Map.Entry<BlockPos, Long>> iterator = levelEntries.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<BlockPos, Long> entry = iterator.next();

            if (!selector.test(entry)) {
                continue;
            }

            BlockPos pos = entry.getKey();
            if (removable.test(level.getBlockState(pos))) {
                level.removeBlock(pos, false);
            }

            iterator.remove();
        }

        if (levelEntries.isEmpty()) {
            entries.remove(dimension);
        }
    }
}