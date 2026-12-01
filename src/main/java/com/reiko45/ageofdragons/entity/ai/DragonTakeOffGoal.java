package com.reiko45.ageofdragons.entity.ai;

import com.reiko45.ageofdragons.entity.DragonEntity;
import java.util.EnumSet;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;

/**
 * Takes off when the target is above the dragon, far away or unreachable on foot, and now and then just to fly.
 */
public class DragonTakeOffGoal extends Goal {
    private final DragonEntity dragon;
    private int pathCheckCooldown;

    public DragonTakeOffGoal(DragonEntity dragon) {
        this.dragon = dragon;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        if (this.dragon.isFlying() || this.dragon.isPassenger() || this.dragon.isVehicle()) {
            return false;
        }
        if (!this.dragon.onGround() && !this.dragon.isInWater()) {
            return false;
        }
        LivingEntity target = this.dragon.getTarget();
        if (target == null || !target.isAlive()) {
            return this.dragon.getRandom().nextInt(1200) == 0;
        }
        if (target.getY() - this.dragon.getY() > 3.0 + this.dragon.getBbHeight() * 0.5) {
            return true; // target is up on something (or flying)
        }
        if (this.dragon.distanceTo(target) > 24.0) {
            return this.dragon.getRandom().nextInt(20) == 0;
        }
        if (!this.dragon.isWithinMeleeAttackRange(target) && --this.pathCheckCooldown <= 0) {
            this.pathCheckCooldown = 20;
            Path path = this.dragon.getNavigation().createPath(target, 0);
            if (path == null || !path.canReach()) {
                return true;
            }
        }
        return this.dragon.getRandom().nextInt(500) == 0;
    }

    @Override
    public boolean canContinueToUse() {
        return false;
    }

    @Override
    public void start() {
        this.dragon.setFlying(true);
        this.dragon.setDeltaMovement(this.dragon.getDeltaMovement().add(0.0, 0.7, 0.0));
        this.dragon.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.0F + 0.5F * this.dragon.getTier(), this.dragon.tierPitch());
    }
}
