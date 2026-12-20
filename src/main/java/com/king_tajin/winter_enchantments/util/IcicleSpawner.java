package com.king_tajin.winter_enchantments.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

public final class IcicleSpawner {

    private static final float FALL_DAMAGE_PER_DISTANCE = 0.8f;
    private static final int MAX_FALL_DAMAGE = 50;
    private static final String ICICLE_TAG = "winter_enchantments_icicle";
    private static final String OWNER_TAG_PREFIX = "winter_enchantments_icicle_owner_";

    private IcicleSpawner() {
    }

    public record Icicle(FallingBlockEntity tip, FallingBlockEntity base) {
    }

    public static Optional<Icicle> spawn(ServerLevel level, BlockPos pos, double driftX, double driftZ, @Nullable Entity owner) {
        if (level.isOutsideBuildHeight(pos.getY()) || !level.getBlockState(pos).isAir()) {
            return Optional.empty();
        }

        BlockState icicleTip = Blocks.ICICLE.defaultBlockState()
                .setValue(SpeleothemBlock.TIP_DIRECTION, Direction.DOWN)
                .setValue(SpeleothemBlock.THICKNESS, SpeleothemThickness.TIP);

        BlockState icicleBase = Blocks.ICICLE.defaultBlockState()
                .setValue(SpeleothemBlock.TIP_DIRECTION, Direction.DOWN)
                .setValue(SpeleothemBlock.THICKNESS, SpeleothemThickness.FRUSTUM);

        FallingBlockEntity fallingTip = FallingBlockEntity.fall(level, pos, icicleTip);
        fallingTip.setHurtsEntities(FALL_DAMAGE_PER_DISTANCE, MAX_FALL_DAMAGE);
        fallingTip.disableDrop();
        fallingTip.setDeltaMovement(fallingTip.getDeltaMovement().add(driftX, 0, driftZ));
        markAsSpawned(fallingTip, owner);

        FallingBlockEntity fallingBase = FallingBlockEntity.fall(level, pos, icicleBase);
        fallingBase.setHurtsEntities(FALL_DAMAGE_PER_DISTANCE, MAX_FALL_DAMAGE);
        fallingBase.disableDrop();
        fallingBase.setDeltaMovement(fallingBase.getDeltaMovement().add(driftX, 0, driftZ));
        markAsSpawned(fallingBase, owner);

        fallingBase.startRiding(fallingTip);

        return Optional.of(new Icicle(fallingTip, fallingBase));
    }

    public static boolean isSpawnedIcicle(Entity entity) {
        return entity.entityTags().contains(ICICLE_TAG);
    }

    public static Optional<UUID> getOwnerId(Entity entity) {
        for (String tag : entity.entityTags()) {
            if (!tag.startsWith(OWNER_TAG_PREFIX)) {
                continue;
            }

            try {
                return Optional.of(UUID.fromString(tag.substring(OWNER_TAG_PREFIX.length())));
            } catch (IllegalArgumentException ignored) {
            }
        }

        return Optional.empty();
    }

    private static void markAsSpawned(FallingBlockEntity entity, @Nullable Entity owner) {
        entity.addTag(ICICLE_TAG);

        if (owner != null) {
            entity.addTag(OWNER_TAG_PREFIX + owner.getUUID());
        }
    }
}