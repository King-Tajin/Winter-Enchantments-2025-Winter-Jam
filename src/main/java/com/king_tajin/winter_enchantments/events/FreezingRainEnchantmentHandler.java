package com.king_tajin.winter_enchantments.events;

import com.king_tajin.winter_enchantments.WinterEnchantments;
import com.king_tajin.winter_enchantments.util.IcicleSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import org.jspecify.annotations.Nullable;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FreezingRainEnchantmentHandler {

    private static final ResourceKey<Enchantment> FREEZING_RAIN = ResourceKey.create(
            Registries.ENCHANTMENT,
            Identifier.fromNamespaceAndPath(WinterEnchantments.MODID, "freezing_rain")
    );

    private static final Identifier TRIDENT_ID = Identifier.fromNamespaceAndPath("minecraft", "trident");

    private static final Map<UUID, ResourceKey<Level>> freezingRainTridents = new ConcurrentHashMap<>();
    private static final Map<Integer, ResourceKey<Level>> trackedIcicles = new ConcurrentHashMap<>();
    private static final int MAX_DROP_HEIGHT = 8;
    private static final int MIN_DROP_HEIGHT = 2;

    public static void onTridentThrown(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();

        if (!isTrident(entity)) {
            return;
        }

        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }

        if (!(entity instanceof Projectile projectile)) {
            return;
        }

        if (!(projectile.getOwner() instanceof Player thrower)) {
            return;
        }

        ItemStack tridentStack = projectile.getWeaponItem();
        if (tridentStack == null || tridentStack.isEmpty()) {
            tridentStack = thrower.getMainHandItem();
        }
        if (tridentStack.isEmpty()) {
            tridentStack = thrower.getOffhandItem();
        }

        if (hasFreezingRain(serverLevel, tridentStack)) {
            freezingRainTridents.put(projectile.getUUID(), serverLevel.dimension());
        }
    }

    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();

        if (!freezingRainTridents.containsKey(projectile.getUUID())) {
            return;
        }

        if (!(projectile.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        if (!(event.getRayTraceResult() instanceof EntityHitResult entityHit)) {
            return;
        }

        if (!(entityHit.getEntity() instanceof LivingEntity target)) {
            return;
        }

        freezingRainTridents.remove(projectile.getUUID());

        if (!serverLevel.isRaining()) {
            return;
        }

        if (!serverLevel.canSeeSky(target.blockPosition())) {
            return;
        }

        summonIcicle(serverLevel, target, projectile.getOwner());
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        if (trackedIcicles.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<Integer, ResourceKey<Level>>> iterator = trackedIcicles.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<Integer, ResourceKey<Level>> entry = iterator.next();

            if (!entry.getValue().equals(level.dimension())) {
                continue;
            }

            Entity entity = level.getEntity(entry.getKey());

            if (!(entity instanceof FallingBlockEntity fallingBlock) || fallingBlock.isRemoved()) {
                iterator.remove();
                continue;
            }

            level.sendParticles(
                    ParticleTypes.FALLING_WATER,
                    fallingBlock.getX(),
                    fallingBlock.getY(),
                    fallingBlock.getZ(),
                    3,
                    0.25,
                    0.4,
                    0.25,
                    0.02
            );

            level.sendParticles(
                    ParticleTypes.SPLASH,
                    fallingBlock.getX(),
                    fallingBlock.getY(),
                    fallingBlock.getZ(),
                    2,
                    0.3,
                    0.3,
                    0.3,
                    0.0
            );

            level.sendParticles(
                    ParticleTypes.SNOWFLAKE,
                    fallingBlock.getX(),
                    fallingBlock.getY(),
                    fallingBlock.getZ(),
                    1,
                    0.2,
                    0.3,
                    0.2,
                    0.02
            );

            if (fallingBlock.onGround()) {
                iterator.remove();
                fallingBlock.discard();
            }
        }
    }

    public static void onEntityRemoved(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();

        if (isTrident(entity)) {
            freezingRainTridents.remove(entity.getUUID());
        } else if (entity instanceof FallingBlockEntity) {
            trackedIcicles.remove(entity.getId());
        }
    }

    public static void onWorldUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        freezingRainTridents.values().removeIf(dimension -> dimension.equals(level.dimension()));
        trackedIcicles.values().removeIf(dimension -> dimension.equals(level.dimension()));
    }

    private static boolean isTrident(Entity entity) {
        return EntityType.getKey(entity.getType()).equals(TRIDENT_ID);
    }

    private static boolean hasFreezingRain(ServerLevel level, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        try {
            Holder<Enchantment> holder = level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(FREEZING_RAIN);

            return stack.getEnchantmentLevel(holder) > 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void summonIcicle(ServerLevel level, LivingEntity target, @Nullable Entity owner) {
        BlockPos targetPos = target.blockPosition();

        int height = 0;
        for (int y = 1; y <= MAX_DROP_HEIGHT; y++) {
            if (!level.getBlockState(targetPos.above(y)).isAir()) {
                break;
            }
            height = y;
        }

        if (height < MIN_DROP_HEIGHT) {
            return;
        }

        BlockPos spawnPos = targetPos.above(height);

        Optional<IcicleSpawner.Icicle> spawned = IcicleSpawner.spawn(level, spawnPos, 0, 0, owner);
        if (spawned.isEmpty()) {
            return;
        }

        IcicleSpawner.Icicle icicle = spawned.get();
        icicle.tip().setPos(target.getX(), icicle.tip().getY(), target.getZ());
        icicle.base().setPos(target.getX(), icicle.base().getY(), target.getZ());

        trackedIcicles.put(icicle.tip().getId(), level.dimension());
        trackedIcicles.put(icicle.base().getId(), level.dimension());

        playSummonEffects(level, target, spawnPos);
    }

    private static void playSummonEffects(ServerLevel level, LivingEntity target, BlockPos spawnPos) {
        double x = target.getX();
        double z = target.getZ();
        double topY = spawnPos.getY() + 0.5;

        level.playSound(
                null,
                target.blockPosition(),
                SoundEvents.PLAYER_HURT_FREEZE,
                SoundSource.PLAYERS,
                0.8f,
                1.4f
        );

        level.playSound(
                null,
                target.blockPosition(),
                SoundEvents.TRIDENT_THROW,
                SoundSource.PLAYERS,
                0.5f,
                0.6f
        );

        level.sendParticles(
                ParticleTypes.CLOUD,
                x,
                topY,
                z,
                25,
                1.3,
                0.2,
                1.3,
                0.02
        );

        level.sendParticles(
                ParticleTypes.RAIN,
                x,
                topY - 0.5,
                z,
                30,
                1.6,
                0.4,
                1.6,
                0.0
        );

        for (double y = target.getY(); y < topY; y += 0.5) {
            level.sendParticles(
                    ParticleTypes.FALLING_WATER,
                    x,
                    y,
                    z,
                    4,
                    0.6,
                    0.1,
                    0.6,
                    0.0
            );
        }

        level.sendParticles(
                ParticleTypes.SNOWFLAKE,
                x,
                topY - 1.0,
                z,
                15,
                1.2,
                0.6,
                1.2,
                0.03
        );
    }
}