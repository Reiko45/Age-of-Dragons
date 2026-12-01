package com.reiko45.ageofdragons.entity;

import com.reiko45.ageofdragons.Config;
import com.reiko45.ageofdragons.registry.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/**
 * Server-side fire breath: a cone of flame from the dragon's mouth. Damage, range, duration and cooldown come from
 * the dragon's tier.
 */
public class DragonFireBreath {
    /** Ticks between damage pulses. Matches vanilla's hurt-immunity window so every pulse lands. */
    public static final int DAMAGE_INTERVAL = 10;
    /** Half-angle of the flame cone, in degrees. The rendered fire jet (DragonFlameLayer) uses the same cone. */
    public static final double CONE_HALF_ANGLE = 28.0;
    private static final double CONE_COS = Math.cos(Math.toRadians(CONE_HALF_ANGLE));

    private final DragonEntity dragon;
    private int ticksLeft;
    private int cooldown;

    public DragonFireBreath(DragonEntity dragon) {
        this.dragon = dragon;
    }

    public boolean isReady() {
        return this.cooldown <= 0 && !this.dragon.isBreathing();
    }

    public double range() {
        return this.dragon.stats().breathRange.get();
    }

    /** Starts a breath. Callers should check {@link #isReady()} first. */
    public void start() {
        Config.TierStats stats = this.dragon.stats();
        this.ticksLeft = stats.breathDuration.get();
        this.cooldown = stats.breathCooldown.get() + this.ticksLeft;
        this.dragon.setBreathing(true);
        this.dragon.playSound(SoundEvents.BLAZE_SHOOT, 1.0F + 0.4F * this.dragon.getTier(), this.dragon.tierPitch() * 0.8F);
    }

    public void stop() {
        this.ticksLeft = 0;
        this.dragon.setBreathing(false);
    }

    public void tick() {
        if (this.cooldown > 0) {
            this.cooldown--;
        }
        if (!this.dragon.isBreathing()) {
            return;
        }
        if (this.ticksLeft-- <= 0 || !this.dragon.isAlive()) {
            this.stop();
            return;
        }
        if (!(this.dragon.level() instanceof ServerLevel level)) {
            return;
        }

        Vec3 origin = this.mouthPosition();
        Vec3 dir = this.direction(origin);
        double range = this.range();
        this.spawnParticles(level, origin, dir, range);

        if (this.ticksLeft % 6 == 0) {
            level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE,
                    0.6F + 0.2F * this.dragon.getTier(), 0.6F + this.dragon.getRandom().nextFloat() * 0.3F);
        }
        if (this.ticksLeft % DAMAGE_INTERVAL == 0) {
            this.damageCone(level, origin, dir, range);
            this.igniteBlocks(level, origin, dir, range);
        }
    }

    /**
     * Roughly where the jaws are in the breath pose: well in front of the body (the neck and head reach about 1.45
     * hitbox-widths forward) at about the top of the hitbox. Measured from the dragon models; scales with size.
     */
    public Vec3 mouthPosition() {
        Vec3 look = Vec3.directionFromRotation(0.0F, this.dragon.getYHeadRot());
        return this.dragon.position()
                .add(0.0, this.dragon.getBbHeight() * 1.0, 0.0)
                .add(look.scale(this.dragon.getBbWidth() * 1.45));
    }

    /** Aims at the current target when there is one, otherwise along the head's facing. */
    private Vec3 direction(Vec3 origin) {
        LivingEntity target = this.dragon.getTarget();
        if (target != null && target.isAlive()) {
            Vec3 aim = target.getBoundingBox().getCenter().subtract(origin);
            if (aim.lengthSqr() > 1.0E-4) {
                return aim.normalize();
            }
        }
        return this.dragon.getViewVector(1.0F);
    }

    private void spawnParticles(ServerLevel level, Vec3 origin, Vec3 dir, double range) {
        ParticleOptions flame = this.dragon.getTier() >= 5 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME;
        // The fire itself is rendered as a jet (DragonFlameLayer); these are just stray sparks around it.
        int count = 2 + this.dragon.getTier();
        double speed = range / 16.0;
        for (int i = 0; i < count; i++) {
            double spread = 0.18;
            double vx = dir.x + (this.dragon.getRandom().nextDouble() - 0.5) * spread;
            double vy = dir.y + (this.dragon.getRandom().nextDouble() - 0.5) * spread;
            double vz = dir.z + (this.dragon.getRandom().nextDouble() - 0.5) * spread;
            // count = 0 makes (vx, vy, vz) the particle's velocity, scaled by speed.
            level.sendParticles(flame, origin.x, origin.y, origin.z, 0, vx, vy, vz, speed * (0.7 + this.dragon.getRandom().nextDouble() * 0.6));
        }
        if (this.dragon.getRandom().nextInt(3) == 0) {
            Vec3 p = origin.add(dir.scale(range * this.dragon.getRandom().nextDouble()));
            level.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 1, 0.3, 0.3, 0.3, 0.01);
        }
    }

    private void damageCone(ServerLevel level, Vec3 origin, Vec3 dir, double range) {
        Config.TierStats stats = this.dragon.stats();
        float damage = (float) stats.breathDamage.get().doubleValue();
        int burnTicks = (2 + this.dragon.getTier()) * 20;
        DamageSource source = this.dragon.damageSources().source(ModDamageTypes.DRAGON_FIRE, this.dragon);
        AABB area = new AABB(origin, origin.add(dir.scale(range))).inflate(range * 0.5);

        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != this.dragon && e.isAlive() && !e.isSpectator())) {
            Vec3 toVictim = victim.getBoundingBox().getCenter().subtract(origin);
            double distance = toVictim.length();
            double reach = range + victim.getBbWidth() * 0.5;
            if (distance > reach) {
                continue;
            }
            // Inside the cone, or so close that the cone hasn't opened up yet.
            boolean inCone = distance < 1.0E-3 || toVictim.scale(1.0 / distance).dot(dir) >= CONE_COS
                    || distance < victim.getBbWidth() + 1.0;
            if (!inCone || !this.hasClearPath(level, origin, victim)) {
                continue;
            }
            if (victim.hurt(source, damage) || victim.isOnFire()) {
                victim.igniteForTicks(Math.max(victim.getRemainingFireTicks(), burnTicks));
            }
        }
    }

    private boolean hasClearPath(ServerLevel level, Vec3 origin, LivingEntity victim) {
        Vec3 to = victim.getBoundingBox().getCenter();
        HitResult hit = level.clip(new ClipContext(origin, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.dragon));
        return hit.getType() == HitResult.Type.MISS;
    }

    private void igniteBlocks(ServerLevel level, Vec3 origin, Vec3 dir, double range) {
        if (!Config.BREATH_SETS_FIRES.get() || !EventHooks.canEntityGrief(level, this.dragon)) {
            return;
        }
        for (int i = 0; i < 1 + this.dragon.getTier() / 2; i++) {
            float yaw = (this.dragon.getRandom().nextFloat() - 0.5F) * 0.3F;
            float pitch = (this.dragon.getRandom().nextFloat() - 0.5F) * 0.3F;
            Vec3 jitter = dir.add(yaw, pitch, -yaw).normalize();
            Vec3 end = origin.add(jitter.scale(range));
            BlockHitResult hit = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this.dragon));
            if (hit.getType() != HitResult.Type.BLOCK) {
                continue;
            }
            BlockPos firePos = hit.getBlockPos().relative(hit.getDirection());
            if (level.isEmptyBlock(firePos) && BaseFireBlock.canBePlacedAt(level, firePos, hit.getDirection())) {
                level.setBlockAndUpdate(firePos, BaseFireBlock.getState(level, firePos));
            }
        }
    }

    /** Exposed for gametests. */
    public int cooldown() {
        return this.cooldown;
    }
}
