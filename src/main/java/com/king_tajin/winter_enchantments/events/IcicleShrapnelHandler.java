package com.king_tajin.winter_enchantments.events;

import com.king_tajin.winter_enchantments.WinterEnchantments;
import com.king_tajin.winter_enchantments.util.IcicleSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class IcicleShrapnelHandler {

    private static final ResourceKey<DamageType> ICICLE_SHRAPNEL = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(WinterEnchantments.MODID, "icicle_shrapnel")
    );

    private static final double RADIUS = 4.0;
    private static final double LINKED_ICICLE_RANGE = 2.0;
    private static final int SLOWNESS_DURATION = 100;
    private static final int SLOWNESS_AMPLIFIER = 2;
    private static final int FROZEN_TICKS = 300;

    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof FallingBlockEntity fallingBlock)) {
            return;
        }

        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }

        if (!IcicleSpawner.isSpawnedIcicle(fallingBlock)) {
            return;
        }

        BlockState state = fallingBlock.getBlockState();
        if (!state.is(Blocks.ICICLE)) {
            return;
        }

        if (state.getValue(SpeleothemBlock.THICKNESS) != SpeleothemThickness.TIP) {
            return;
        }

        if (fallingBlock.getRemovalReason() != Entity.RemovalReason.DISCARDED) {
            return;
        }

        BlockPos pos = fallingBlock.blockPosition();
        if (serverLevel.getBlockState(pos).is(Blocks.ICICLE)) {
            return;
        }

        discardLinkedIcicles(serverLevel, pos, fallingBlock);
        spawnIcyExplosionParticles(serverLevel, pos);
        playExplosionSounds(serverLevel, pos);
        damageNearbyEntities(serverLevel, pos, fallingBlock, findOwner(serverLevel, fallingBlock));
    }

    private static @Nullable Entity findOwner(ServerLevel level, FallingBlockEntity source) {
        Optional<UUID> ownerId = IcicleSpawner.getOwnerId(source);
        return ownerId.map(level::getEntity).orElse(null);
    }

    private static void discardLinkedIcicles(ServerLevel level, BlockPos pos, FallingBlockEntity source) {
        AABB area = new AABB(pos).inflate(LINKED_ICICLE_RANGE);
        List<FallingBlockEntity> nearby = level.getEntitiesOfClass(FallingBlockEntity.class, area);

        for (FallingBlockEntity other : nearby) {
            if (other == source || other.isRemoved() || other.isPassenger()) {
                continue;
            }

            BlockState otherState = other.getBlockState();
            if (otherState.is(Blocks.ICICLE) && otherState.getValue(SpeleothemBlock.THICKNESS) == SpeleothemThickness.FRUSTUM) {
                other.discard();
            }
        }
    }

    private static void playExplosionSounds(ServerLevel level, BlockPos pos) {
        level.playSeededSound(null, pos.getX(), pos.getY(), pos.getZ(),
                SoundEvents.GLASS.breakSound().orElseThrow(), SoundSource.BLOCKS, 1.5F, 0.4F, level.getRandom().nextLong());

        level.playSeededSound(null, pos.getX(), pos.getY(), pos.getZ(),
                SoundEvents.PLAYER_HURT_FREEZE, SoundSource.BLOCKS, 0.8F, 0.8F, level.getRandom().nextLong());
    }

    private static void damageNearbyEntities(ServerLevel level, BlockPos pos, FallingBlockEntity source, @Nullable Entity owner) {
        AABB area = new AABB(pos).inflate(RADIUS);
        List<LivingEntity> nearbyEntities = level.getEntitiesOfClass(LivingEntity.class, area);

        DamageSource damageSource = new DamageSource(
                level.registryAccess()
                        .lookupOrThrow(Registries.DAMAGE_TYPE)
                        .getOrThrow(ICICLE_SHRAPNEL),
                source,
                owner
        );

        for (LivingEntity entity : nearbyEntities) {
            if (entity == owner) {
                continue;
            }

            double distance = entity.position().distanceTo(Vec3.atCenterOf(pos));
            if (distance > RADIUS) {
                continue;
            }

            float damage = (float) ((12.0 * (1.0 - distance / RADIUS)) + 3);

            entity.hurtServer(level, damageSource, damage);

            entity.addEffect(new MobEffectInstance(
                    MobEffects.SLOWNESS,
                    SLOWNESS_DURATION,
                    SLOWNESS_AMPLIFIER,
                    false,
                    true,
                    true
            ));

            entity.setTicksFrozen(FROZEN_TICKS);
        }
    }

    private static void spawnIcyExplosionParticles(ServerLevel level, BlockPos pos) {
        for (int i = 0; i < 15; i++) {
            double offsetX = (level.getRandom().nextDouble() - 0.5) * 3.5;
            double offsetY = level.getRandom().nextDouble() * 2.5;
            double offsetZ = (level.getRandom().nextDouble() - 0.5) * 3.5;

            level.sendParticles(
                    ParticleTypes.END_ROD,
                    pos.getX() + 0.5 + offsetX,
                    pos.getY() + 0.5 + offsetY,
                    pos.getZ() + 0.5 + offsetZ,
                    1,
                    0, 0, 0,
                    0.25
            );
        }

        for (int i = 0; i < 40; i++) {
            double offsetX = (level.getRandom().nextDouble() - 0.5) * 2.5;
            double offsetY = (level.getRandom().nextDouble() - 0.5) * 2.5;
            double offsetZ = (level.getRandom().nextDouble() - 0.5) * 2.5;

            level.sendParticles(
                    ParticleTypes.SPLASH,
                    pos.getX() + 0.5 + offsetX,
                    pos.getY() + 0.5 + offsetY,
                    pos.getZ() + 0.5 + offsetZ,
                    1,
                    0, 0, 0,
                    0
            );
        }

        for (int i = 0; i < 40; i++) {
            double offsetX = (level.getRandom().nextDouble() - 0.5) * 2.5;
            double offsetY = level.getRandom().nextDouble() * 2.0;
            double offsetZ = (level.getRandom().nextDouble() - 0.5) * 2.5;

            level.sendParticles(
                    ParticleTypes.FALLING_WATER,
                    pos.getX() + 0.5 + offsetX,
                    pos.getY() + 0.5 + offsetY,
                    pos.getZ() + 0.5 + offsetZ,
                    1,
                    0, -0.1, 0,
                    0.1
            );
        }
    }
}