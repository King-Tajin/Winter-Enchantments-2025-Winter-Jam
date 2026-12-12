package com.king_tajin.winter_enchantments.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;

import java.util.Optional;

public final class IcicleSpawner {

    private static final float FALL_DAMAGE_PER_DISTANCE = 0.8f;
    private static final int MAX_FALL_DAMAGE = 50;

    private IcicleSpawner() {
    }

    public record Icicle(FallingBlockEntity tip, FallingBlockEntity base) {
    }

    public static Optional<Icicle> spawn(ServerLevel level, BlockPos pos, double driftX, double driftZ) {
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

        FallingBlockEntity fallingBase = FallingBlockEntity.fall(level, pos, icicleBase);
        fallingBase.setHurtsEntities(FALL_DAMAGE_PER_DISTANCE, MAX_FALL_DAMAGE);
        fallingBase.disableDrop();
        fallingBase.setDeltaMovement(fallingBase.getDeltaMovement().add(driftX, 0, driftZ));

        fallingBase.startRiding(fallingTip);

        return Optional.of(new Icicle(fallingTip, fallingBase));
    }
}