package com.reiko45.ageofdragons.entity.ai;

import com.reiko45.ageofdragons.entity.DragonEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.phys.Vec3;

/**
 * Normal ground movement while walking; direct 3D steering with inertia while flying (no air pathfinding: dragons
 * climb when they bump into terrain).
 */
public class DragonMoveControl extends MoveControl {
    private final DragonEntity dragon;

    public DragonMoveControl(DragonEntity dragon) {
        super(dragon);
        this.dragon = dragon;
    }

    @Override
    public void tick() {
        if (!this.dragon.isFlying()) {
            super.tick();
            return;
        }
        Vec3 motion = this.dragon.getDeltaMovement();
        if (this.operation != Operation.MOVE_TO) {
            // Hover: bleed off speed and bob gently.
            double bob = Math.sin(this.dragon.tickCount * 0.1) * 0.01;
            this.dragon.setDeltaMovement(motion.x * 0.85, motion.y * 0.85 + bob, motion.z * 0.85);
            return;
        }

        Vec3 toWanted = new Vec3(this.wantedX - this.dragon.getX(), this.wantedY - this.dragon.getY(), this.wantedZ - this.dragon.getZ());
        double distance = toWanted.length();
        double arriveRadius = Math.max(1.0, this.dragon.getBbWidth() * 0.5);
        if (distance < arriveRadius) {
            this.operation = Operation.WAIT;
            this.dragon.setDeltaMovement(motion.scale(0.7));
            return;
        }

        double speed = this.dragon.getAttributeValue(Attributes.FLYING_SPEED) * this.speedModifier;
        // Ease off near the destination so the dragon doesn't overshoot.
        speed *= Mth.clamp(distance / (arriveRadius * 4.0), 0.35, 1.0);
        Vec3 desired = toWanted.scale(speed / distance);
        Vec3 next = motion.add(desired.subtract(motion).scale(0.15));
        if (this.dragon.horizontalCollision) {
            next = next.add(0.0, 0.15, 0.0);
        }
        this.dragon.setDeltaMovement(next);

        if (toWanted.horizontalDistanceSqr() > 0.01) {
            float yaw = (float) (Mth.atan2(toWanted.z, toWanted.x) * Mth.RAD_TO_DEG) - 90.0F;
            float turnRate = 14.0F - 1.6F * this.dragon.getTier(); // big dragons turn slower
            this.dragon.setYRot(this.rotlerp(this.dragon.getYRot(), yaw, turnRate));
            this.dragon.yBodyRot = this.dragon.getYRot();
        }
    }
}
