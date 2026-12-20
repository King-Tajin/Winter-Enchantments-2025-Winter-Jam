package com.king_tajin.winter_enchantments.events;

import com.king_tajin.winter_enchantments.WinterEnchantments;
import com.king_tajin.winter_enchantments.util.TimedBlockTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class FrostTrapEnchantmentHandler {

    private static final ResourceKey<Enchantment> FROST_TRAP =
            ResourceKey.create(Registries.ENCHANTMENT,
                    Identifier.fromNamespaceAndPath(WinterEnchantments.MODID, "frost_trap"));

    private static final String FROST_TRAP_TAG = "winter_enchantments_frost_trap";
    private static final TimedBlockTracker trapTracker = new TimedBlockTracker(
            state -> state.is(Blocks.PACKED_ICE) || state.is(Blocks.POWDER_SNOW)
    );
    private static final int REMOVAL_TIME_TICKS = 900;
    private static final int REMOVAL_TIME_VARIANCE = 50;
    private static final Random random = new Random();
    private static final int TRAIL_MAX_TICKS = 12;
    private static final double TRAIL_MIN_SPEED_SQR = 0.0025;
    private static final Map<ResourceKey<Level>, Map<UUID, Integer>> trackedArrows = new HashMap<>();

    public static void onArrowShoot(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();

        if (!(entity instanceof Projectile projectile)) {
            return;
        }

        if (event.getLevel().isClientSide()) {
            return;
        }

        if (projectile.entityTags().contains(FROST_TRAP_TAG)) {
            return;
        }

        Entity owner = projectile.getOwner();
        if (!(owner instanceof Player shooter)) {
            return;
        }

        ItemStack bow = projectile.getWeaponItem();
        if (bow == null || bow.isEmpty()) {
            return;
        }

        try {
            Holder<Enchantment> holder = shooter.level().registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(FROST_TRAP);

            int level = bow.getEnchantmentLevel(holder);

            if (level > 0) {
                ServerLevel serverLevel = (ServerLevel) event.getLevel();
                Vec3 shooterPos = shooter.position().add(0, shooter.getEyeHeight(), 0);

                serverLevel.playSound(
                        null,
                        shooter.blockPosition(),
                        SoundEvents.ENDER_DRAGON_FLAP,
                        SoundSource.PLAYERS,
                        0.8f,
                        1.5f
                );

                serverLevel.playSound(
                        null,
                        shooter.blockPosition(),
                        SoundEvents.PLAYER_HURT_FREEZE,
                        SoundSource.PLAYERS,
                        0.5f,
                        1.8f
                );

                trackArrow(serverLevel, projectile.getUUID());

                for (int i = 1; i < 12; i++) {
                    double offsetX = (shooter.getRandom().nextDouble() - 0.5) * 1.5;
                    double offsetY = (shooter.getRandom().nextDouble() - 0.5) * 1.5;
                    double offsetZ = (shooter.getRandom().nextDouble() - 0.5) * 1.5;

                    serverLevel.sendParticles(
                            ParticleTypes.SNOWFLAKE,
                            shooterPos.x + offsetX,
                            shooterPos.y + offsetY,
                            shooterPos.z + offsetZ,
                            1,
                            0, 0.05, 0,
                            0.05
                    );
                }

                projectile.addTag(FROST_TRAP_TAG);
            }
        } catch (Exception ignored) {}
    }

    public static void onProjectileHit(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();

        if (!projectile.entityTags().contains(FROST_TRAP_TAG)) {
            return;
        }

        if (!projectile.level().isClientSide()) {
            untrack((ServerLevel) projectile.level(), projectile.getUUID());
        }

        if (!(event.getRayTraceResult() instanceof EntityHitResult entityHit)) {
            return;
        }

        if (!(entityHit.getEntity() instanceof Player hitPlayer)) {
            return;
        }

        if (projectile.level().isClientSide()) {
            return;
        }

        ServerLevel serverLevel = (ServerLevel) projectile.level();
        BlockPos center = hitPlayer.blockPosition();

        serverLevel.playSound(
                null,
                center,
                SoundEvents.GLASS.breakSound().orElseThrow().value(),
                SoundSource.PLAYERS,
                2.5f,
                0.5f
        );

        serverLevel.playSound(
                null,
                center,
                SoundEvents.POWDER_SNOW.placeSound().orElseThrow().value(),
                SoundSource.PLAYERS,
                3.0f,
                0.7f
        );

        createFrostTrap(serverLevel, center);

        projectile.removeTag(FROST_TRAP_TAG);
    }

    private static void createFrostTrap(ServerLevel level, BlockPos center) {
        long currentTime = level.getGameTime();

        for (int x = -5; x <= 5; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -5; z <= 5; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    double distance = Math.sqrt(x * x + y * y + z * z);

                    if (distance <= 5) {
                        BlockState currentState = level.getBlockState(pos);

                        if (currentState.isAir() || currentState.canBeReplaced()) {
                            int removalDelay = REMOVAL_TIME_TICKS + random.nextInt(REMOVAL_TIME_VARIANCE * 2 + 1) - REMOVAL_TIME_VARIANCE;

                            if (distance >= 5 - 2) {
                                level.setBlock(pos, Blocks.PACKED_ICE.defaultBlockState(), 3);
                            } else {
                                level.setBlock(pos, Blocks.POWDER_SNOW.defaultBlockState(), 3);
                            }

                            trapTracker.track(level, pos, currentTime + removalDelay);
                        }
                    }
                }
            }
        }
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            trapTracker.tick(level);
            tickTrails(level);
        }
    }

    private static void tickTrails(ServerLevel level) {
        Map<UUID, Integer> arrows = trackedArrows.get(level.dimension());
        if (arrows == null || arrows.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<UUID, Integer>> iterator = arrows.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Integer> entry = iterator.next();
            Entity entity = level.getEntity(entry.getKey());

            if (entity == null || entity.isRemoved()
                    || entity.getDeltaMovement().lengthSqr() < TRAIL_MIN_SPEED_SQR
                    || entry.getValue() >= TRAIL_MAX_TICKS) {
                iterator.remove();
                continue;
            }

            level.sendParticles(
                    ParticleTypes.SONIC_BOOM,
                    entity.getX(),
                    entity.getY(),
                    entity.getZ(),
                    1,
                    0, 0, 0,
                    0
            );
            entry.setValue(entry.getValue() + 1);
        }

        if (arrows.isEmpty()) {
            trackedArrows.remove(level.dimension());
        }
    }

    private static void trackArrow(ServerLevel level, UUID id) {
        trackedArrows.computeIfAbsent(level.dimension(), _ -> new HashMap<>()).put(id, 0);
    }

    private static void untrack(ServerLevel level, UUID id) {
        Map<UUID, Integer> arrows = trackedArrows.get(level.dimension());
        if (arrows != null) {
            arrows.remove(id);
        }
    }

    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            trapTracker.unloadChunk(level, event.getChunk().getPos());
        }
    }

    public static void onWorldUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            trapTracker.clear(level);
            trackedArrows.remove(level.dimension());
        }
    }
}