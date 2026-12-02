package com.reiko45.ageofdragons.entity.ai;

import com.reiko45.ageofdragons.entity.DragonEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

/**
 * Ground combat: chase and bite (reach grows with the dragon's size), breathing fire when the target is in range
 * but out of reach and the dragon's head is pointing at it.
 */
public class DragonMeleeAttackGoal extends MeleeAttackGoal {
    private final DragonEntity dragon;

    public DragonMeleeAttackGoal(DragonEntity dragon, double speedModifier) {
        super(dragon, speedModifier, true);
        this.dragon = dragon;
    }

    @Override
    public boolean canUse() {
        return !this.dragon.isFlying() && super.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        return !this.dragon.isFlying() && super.canContinueToUse();
    }

    @Override
    public void tick() {
        super.tick();
        LivingEntity target = this.dragon.getTarget();
        if (target != null) {
            // vanilla's melee goal caps head pitch at 30 degrees; let the dragon look down at prey under its head
            this.dragon.getLookControl().setLookAt(target, 30.0F, DragonEntity.MAX_HEAD_PITCH);
        }
        if (target == null || !this.dragon.getBreath().isReady() || this.dragon.isWithinMeleeAttackRange(target)) {
            return;
        }
        double reach = this.dragon.getBreath().length() + this.dragon.getBbWidth() * 0.5;
        if (this.dragon.distanceTo(target) <= reach && this.dragon.hasLineOfSight(target) && this.dragon.getBreath().isFacing(target)
                && this.dragon.getRandom().nextInt(15) == 0) {
            this.dragon.getBreath().start();
        }
    }
}
