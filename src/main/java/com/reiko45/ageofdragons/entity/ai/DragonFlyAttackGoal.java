package com.reiko45.ageofdragons.entity.ai;

import com.reiko45.ageofdragons.entity.DragonEntity;
import java.util.EnumSet;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * Air combat: circle the target; now and then stop to hover, turn to face it and breathe fire; then dive in for a
 * bite and climb away. (Fire goes where the head points, so the dragon has to face its prey to burn it.)
 */
public class DragonFlyAttackGoal extends Goal {
    private enum Phase { CIRCLE, BREATHE, SWOOP, CLIMB }

    /** Longest a dragon spends turning to face its prey before giving up and circling again. */
    private static final int MAX_AIM_TICKS = 40;

    private final DragonEntity dragon;
    private Phase phase = Phase.CIRCLE;
    private int phaseTicks;
    private int swoopDelay;
    private double angle;
    private int direction = 1;
    private boolean breathed;

    public DragonFlyAttackGoal(DragonEntity dragon) {
        this.dragon = dragon;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.dragon.getTarget();
        return this.dragon.isFlying() && target != null && target.isAlive() && this.dragon.canAttack(target);
    }

    @Override
    public boolean canContinueToUse() {
        return this.canUse();
    }

    @Override
    public void start() {
        LivingEntity target = this.dragon.getTarget();
        this.angle = target == null ? 0.0 : Mth.atan2(this.dragon.getZ() - target.getZ(), this.dragon.getX() - target.getX());
        this.direction = this.dragon.getRandom().nextBoolean() ? 1 : -1;
        this.setPhase(Phase.CIRCLE);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    private void setPhase(Phase phase) {
        this.phase = phase;
        this.phaseTicks = 0;
        if (phase == Phase.CIRCLE) {
            this.swoopDelay = 80 + this.dragon.getRandom().nextInt(100);
        }
    }

    @Override
    public void tick() {
        LivingEntity target = this.dragon.getTarget();
        if (target == null) {
            return;
        }
        this.phaseTicks++;
        this.dragon.getLookControl().setLookAt(target, 30.0F, DragonEntity.MAX_HEAD_PITCH);
        double width = this.dragon.getBbWidth();

        switch (this.phase) {
            case CIRCLE -> {
                double radius = Math.max(6.0, this.dragon.getBreath().length() * 0.55) + width;
                double flySpeed = this.dragon.getAttributeValue(Attributes.FLYING_SPEED);
                this.angle += this.direction * flySpeed / radius;
                double x = target.getX() + Math.cos(this.angle) * radius;
                double z = target.getZ() + Math.sin(this.angle) * radius;
                double ground = DragonAi.groundBelow(this.dragon.level(), x, Math.max(target.getY(), this.dragon.getY()) + 8.0, z);
                double y = Math.max(target.getY() + 3.0 + this.dragon.getBbHeight(), ground + 2.0 + this.dragon.getBbHeight());
                this.dragon.getMoveControl().setWantedPosition(x, y, z, 1.0);

                double distance = this.dragon.distanceTo(target);
                if (this.dragon.getBreath().isReady() && distance <= this.dragon.getBreath().length() + width
                        && this.dragon.hasLineOfSight(target) && this.dragon.getRandom().nextInt(10) == 0) {
                    this.breathed = false;
                    this.setPhase(Phase.BREATHE);
                } else if (this.phaseTicks > this.swoopDelay && !this.dragon.isBreathing()) {
                    this.setPhase(Phase.SWOOP);
                }
            }
            case BREATHE -> {
                // hover in place, above the prey, and turn the whole body to face it
                double y = Math.max(this.dragon.getY(), target.getY() + 2.0 + this.dragon.getBbHeight() * 0.5);
                this.dragon.getMoveControl().setWantedPosition(this.dragon.getX(), y, this.dragon.getZ(), 0.6);
                float yaw = (float) (Mth.atan2(target.getZ() - this.dragon.getZ(), target.getX() - this.dragon.getX()) * Mth.RAD_TO_DEG) - 90.0F;
                float turnRate = 14.0F - 1.6F * this.dragon.getTier();
                this.dragon.setYRot(Mth.approachDegrees(this.dragon.getYRot(), yaw, turnRate));
                this.dragon.yBodyRot = this.dragon.getYRot();
                if (!this.breathed && this.dragon.getBreath().isReady() && this.dragon.getBreath().isFacing(target)) {
                    this.dragon.getBreath().start();
                    this.breathed = true;
                }
                boolean done = this.breathed && !this.dragon.isBreathing();
                if (done || (!this.breathed && this.phaseTicks > MAX_AIM_TICKS)) {
                    this.angle = Mth.atan2(this.dragon.getZ() - target.getZ(), this.dragon.getX() - target.getX());
                    this.setPhase(Phase.CIRCLE);
                }
            }
            case SWOOP -> {
                this.dragon.getMoveControl().setWantedPosition(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 1.5);
                if (this.dragon.isWithinMeleeAttackRange(target)) {
                    this.dragon.doHurtTarget(target);
                    this.setPhase(Phase.CLIMB);
                } else if (this.phaseTicks > 80) {
                    this.setPhase(Phase.CLIMB);
                }
            }
            case CLIMB -> {
                Vec3 away = new Vec3(this.dragon.getX() - target.getX(), 0.0, this.dragon.getZ() - target.getZ());
                away = away.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : away.normalize();
                double x = this.dragon.getX() + away.x * (8.0 + width);
                double z = this.dragon.getZ() + away.z * (8.0 + width);
                double y = target.getY() + 8.0 + this.dragon.getBbHeight();
                this.dragon.getMoveControl().setWantedPosition(x, y, z, 1.2);
                if (this.phaseTicks > 30) {
                    this.angle = Mth.atan2(this.dragon.getZ() - target.getZ(), this.dragon.getX() - target.getX());
                    this.setPhase(Phase.CIRCLE);
                }
            }
        }
    }
}
