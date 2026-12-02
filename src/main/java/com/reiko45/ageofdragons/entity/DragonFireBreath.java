package com.reiko45.ageofdragons.entity;

import com.reiko45.ageofdragons.Config;
import com.reiko45.ageofdragons.registry.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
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
 * Server-side fire breath: a stream of fire from the dragon's mouth. Damage, length, duration and cooldown come from
 * the dragon's tier. The fire is drawn on the client by the flame stream ({@link DragonFlameStream}); no particles
 * are sent. Damage follows what is drawn: the fire goes where the head points (never toward a target the head isn't
 * facing), the flame front travels out at the same speed, and it burns inside the same narrow cone.
 */
public class DragonFireBreath {
    /** Ticks between damage pulses. Matches vanilla's hurt-immunity window so every pulse lands. */
    public static final int DAMAGE_INTERVAL = 10;
    /** Half-angle of the burning cone, in degrees: the drawn stream's width including its spread. */
    public static final double CONE_HALF_ANGLE = 15.0;
    /** Ticks for the flame front to travel the whole breath length (also each drawn flame's lifetime). */
    public static final int FRONT_TICKS = 16;
    private static final double CONE_TAN = Math.tan(Math.toRadians(CONE_HALF_ANGLE));
    /** A breath only starts when the head points within this many degrees of the target. */
    public static final double FACING_DEGREES = 12.0;

    private final DragonEntity dragon;
    private int ticksLeft;
    private int elapsed;
    private int cooldown;

    public DragonFireBreath(DragonEntity dragon) {
        this.dragon = dragon;
    }

    public boolean isReady() {
        return this.cooldown <= 0 && !this.dragon.isBreathing() && !this.dragon.isRoaring();
    }

    /** How far the fire stream reaches, in blocks. */
    public double length() {
        return this.dragon.stats().breathLength.get();
    }

    /** How far the flame front has travelled so far in this breath (it grows to {@link #length()}). */
    public double reach() {
        return this.length() * Math.min(1.0, this.elapsed / (double) FRONT_TICKS);
    }

    /** Starts a breath. Callers should check {@link #isReady()} first. */
    public void start() {
        Config.TierStats stats = this.dragon.stats();
        this.ticksLeft = stats.breathDuration.get();
        this.elapsed = 0;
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
        this.elapsed++;
        if (!(this.dragon.level() instanceof ServerLevel level)) {
            return;
        }

        Vec3 origin = this.mouthPosition();
        Vec3 dir = this.direction();
        double range = this.reach();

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

    /**
     * The way the fire goes: where the dragon's head points (its look direction), exactly like the drawn stream, which
     * pours out of the head's mouth bone. The fire never bends toward a target the head isn't facing.
     */
    public Vec3 direction() {
        return this.dragon.getViewVector(1.0F);
    }

    /** Whether the dragon's head points at {@code target} closely enough for its fire to hit it. */
    public boolean isFacing(LivingEntity target) {
        Vec3 origin = this.mouthPosition();
        Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
        if (toTarget.lengthSqr() < 1.0E-6) {
            return true;
        }
        double radius = this.streamRadius(toTarget.length()) + target.getBbWidth() * 0.5;
        double angle = Math.toDegrees(Math.acos(Mth.clamp(toTarget.normalize().dot(this.direction()), -1.0, 1.0)));
        double allowed = Math.max(FACING_DEGREES, Math.toDegrees(Math.atan2(radius, toTarget.length())));
        return angle <= allowed;
    }

    /** Radius of the burning stream at {@code distance} blocks from the mouth. */
    private double streamRadius(double distance) {
        return DragonFlameStream.MOUTH_RADIUS * this.dragon.getScale() + Math.max(0.0, distance) * CONE_TAN;
    }

    private void damageCone(ServerLevel level, Vec3 origin, Vec3 dir, double range) {
        Config.TierStats stats = this.dragon.stats();
        float damage = (float) stats.breathDamage.get().doubleValue();
        int burnTicks = (2 + this.dragon.getTier()) * 20;
        DamageSource source = this.dragon.damageSources().source(ModDamageTypes.DRAGON_FIRE, this.dragon);
        AABB area = new AABB(origin, origin.add(dir.scale(range))).inflate(this.streamRadius(range) + 2.0);

        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != this.dragon && e.isAlive() && !e.isSpectator())) {
            if (!this.inFlames(origin, dir, range, victim) || !this.hasClearPath(level, origin, victim)) {
                continue;
            }
            if (victim.hurt(source, damage) || victim.isOnFire()) {
                victim.igniteForTicks(Math.max(victim.getRemainingFireTicks(), burnTicks));
            }
        }
    }

    /**
     * Whether {@code victim} is inside the fire: within how far the flames have reached along the stream, and no further
     * from its centre line than the stream is wide there (plus the victim's own size).
     */
    private boolean inFlames(Vec3 origin, Vec3 dir, double range, LivingEntity victim) {
        Vec3 toVictim = victim.getBoundingBox().getCenter().subtract(origin);
        double along = toVictim.dot(dir);
        double size = victim.getBbWidth() * 0.5 + victim.getBbHeight() * 0.25;
        if (along < -size || along > range + size) {
            return false;
        }
        double offAxis = toVictim.subtract(dir.scale(along)).length();
        return offAxis <= this.streamRadius(along) + size;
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
