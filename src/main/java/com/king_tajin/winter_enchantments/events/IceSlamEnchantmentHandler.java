package com.king_tajin.winter_enchantments.events;

import com.king_tajin.winter_enchantments.WinterEnchantments;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import java.util.List;

public class IceSlamEnchantmentHandler {

    private static final ResourceKey<Enchantment> ICE_SLAM = ResourceKey.create(
            Registries.ENCHANTMENT,
            Identifier.fromNamespaceAndPath(WinterEnchantments.MODID, "ice_slam")
    );

    private static final double EFFECT_RADIUS = 2.25;
    private static final double SNOW_RADIUS = 3.0;
    private static final int[] SLOWNESS_DURATION = {50, 75};
    private static final int[] SLOWNESS_AMPLIFIER = {0, 1};
    private static final int[] FROZEN_TICKS = {325, 480};
    private static final int SCAN_UP = 1;
    private static final int SCAN_DOWN = 2;
    private static final int RING_POINTS = 28;

    public static void onLivingDamage(LivingDamageEvent.Post event) {
        if (!event.getSource().is(DamageTypes.MACE_SMASH)) {
            return;
        }

        if (!(event.getSource().getEntity() instanceof Player attacker)) {
            return;
        }

        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }

        ItemStack weapon = attacker.getMainHandItem();
        if (weapon.isEmpty()) {
            return;
        }

        int enchantLevel = getEnchantLevel(level, weapon);
        if (enchantLevel <= 0) {
            return;
        }

        int index = Math.min(enchantLevel, SLOWNESS_DURATION.length) - 1;
        Vec3 center = target.position();

        freezeNearbyEntities(level, attacker, center, index);
        placeSnow(level, target.blockPosition());
        playEffects(level, center);
    }

    private static int getEnchantLevel(ServerLevel level, ItemStack weapon) {
        try {
            Holder<Enchantment> holder = level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(ICE_SLAM);

            return weapon.getEnchantmentLevel(holder);
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static void freezeNearbyEntities(ServerLevel level, Player attacker, Vec3 center, int index) {
        AABB area = new AABB(
                center.x - EFFECT_RADIUS, center.y - EFFECT_RADIUS, center.z - EFFECT_RADIUS,
                center.x + EFFECT_RADIUS, center.y + EFFECT_RADIUS, center.z + EFFECT_RADIUS
        );

        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class, area);

        for (LivingEntity entity : nearby) {
            if (entity == attacker) {
                continue;
            }

            if (entity.position().distanceTo(center) > EFFECT_RADIUS) {
                continue;
            }

            entity.addEffect(new MobEffectInstance(
                    MobEffects.SLOWNESS,
                    SLOWNESS_DURATION[index],
                    SLOWNESS_AMPLIFIER[index],
                    false,
                    true,
                    true
            ));

            entity.setTicksFrozen(Math.max(entity.getTicksFrozen(), FROZEN_TICKS[index]));
        }
    }

    private static void placeSnow(ServerLevel level, BlockPos origin) {
        RandomSource random = level.getRandom();
        int reach = (int) Math.ceil(SNOW_RADIUS);

        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);

                if (distance > SNOW_RADIUS) {
                    continue;
                }

                if (random.nextDouble() > coverageChance(distance)) {
                    continue;
                }

                placeSnowColumn(level, origin.offset(dx, 0, dz), layersFor(distance, random));
            }
        }
    }

    private static double coverageChance(double distance) {
        if (distance <= 1.75) {
            return 1.0;
        }

        return Math.max(0.0, 1.0 - (distance - 1.75) * 0.65);
    }

    private static int layersFor(double distance, RandomSource random) {
        if (distance <= 1.25) {
            return random.nextDouble() < 0.4 ? 3 : 2;
        }

        if (distance <= 2.0) {
            return random.nextDouble() < 0.35 ? 2 : 1;
        }

        return random.nextDouble() < 0.15 ? 2 : 1;
    }

    private static void placeSnowColumn(ServerLevel level, BlockPos column, int layers) {
        for (int y = SCAN_UP; y >= -SCAN_DOWN; y--) {
            BlockPos pos = column.above(y);
            BlockState state = level.getBlockState(pos);

            int existingLayers = state.is(Blocks.SNOW) ? state.getValue(BlockStateProperties.LAYERS) : 0;

            if (existingLayers >= layers) {
                return;
            }

            boolean replaceable = existingLayers > 0
                    || state.isAir()
                    || (state.canBeReplaced() && state.getFluidState().isEmpty());

            if (!replaceable) {
                continue;
            }

            BlockState snow = Blocks.SNOW.defaultBlockState().setValue(BlockStateProperties.LAYERS, layers);

            if (!snow.canSurvive(level, pos)) {
                continue;
            }

            level.setBlock(pos, snow, 3);
            return;
        }
    }

    private static void playEffects(ServerLevel level, Vec3 center) {
        BlockPos pos = BlockPos.containing(center);

        level.playSound(
                null,
                pos,
                SoundEvents.PLAYER_HURT_FREEZE,
                SoundSource.PLAYERS,
                1.0f,
                0.8f
        );

        level.playSound(
                null,
                pos,
                SoundEvents.GLASS.breakSound().orElseThrow().value(),
                SoundSource.PLAYERS,
                1.5f,
                0.6f
        );

        level.playSound(
                null,
                pos,
                SoundEvents.POWDER_SNOW.placeSound().orElseThrow().value(),
                SoundSource.PLAYERS,
                1.5f,
                0.7f
        );

        for (int i = 0; i < RING_POINTS; i++) {
            double angle = i * (2.0 * Math.PI / RING_POINTS);
            double dirX = Math.cos(angle);
            double dirZ = Math.sin(angle);

            level.sendParticles(
                    ParticleTypes.SNOWFLAKE,
                    center.x + dirX * 0.4,
                    center.y + 0.1,
                    center.z + dirZ * 0.4,
                    0,
                    dirX, 0.05, dirZ,
                    0.35
            );

            level.sendParticles(
                    ParticleTypes.CLOUD,
                    center.x + dirX * 0.4,
                    center.y + 0.1,
                    center.z + dirZ * 0.4,
                    0,
                    dirX, 0.02, dirZ,
                    0.25
            );
        }

        level.sendParticles(
                ParticleTypes.SNOWFLAKE,
                center.x,
                center.y + 0.5,
                center.z,
                40,
                1.5, 0.5, 1.5,
                0.05
        );

        level.sendParticles(
                ParticleTypes.END_ROD,
                center.x,
                center.y + 0.3,
                center.z,
                12,
                1.2, 0.3, 1.2,
                0.1
        );
    }
}