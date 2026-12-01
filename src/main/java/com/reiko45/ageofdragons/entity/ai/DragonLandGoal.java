package com.reiko45.ageofdragons.entity.ai;

import com.reiko45.ageofdragons.entity.DragonEntity;
import java.util.EnumSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/** Brings a flying dragon back down: after a long idle flight, or to fight a grounded target on foot. */
public class DragonLandGoal extends Goal {
    private final DragonEntity dragon;
    private double landX;
    private double landY;
    private double landZ;
    private int ticks;

    public DragonLandGoal(DragonEntity dragon) {
        this.dragon = dragon;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!this.dragon.isFlying()) {
            return false;
        }
        int flight = this.dragon.getFlightTicks();
        LivingEntity target = this.dragon.getTarget();
        if (target == null || !target.isAlive()) {
            return flight > 1200 || (flight > 300 && this.dragon.getRandom().nextInt(200) == 0);
        }
        return flight > 400 && target.onGround() && this.dragon.getRandom().nextInt(160) == 0;
    }

    @Override
    public void start() {
        this.ticks = 0;
        LivingEntity target = this.dragon.getTarget();
        double x = this.dragon.getX();
        double z = this.dragon.getZ();
        if (target != null) {
            // Land a little short of the target.
            double offset = this.dragon.getBbWidth() + 2.0;
            double dx = this.dragon.getX() - target.getX();
            double dz = this.dragon.getZ() - target.getZ();
            double len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
            x = target.getX() + dx / len * offset;
            z = target.getZ() + dz / len * offset;
        }
        this.landX = x;
        this.landZ = z;
        this.landY = DragonAi.groundBelow(this.dragon.level(), x, this.dragon.getY(), z);
    }

    @Override
    public boolean canContinueToUse() {
        return this.dragon.isFlying() && this.ticks < 300
                && !DragonAi.isFluidBelow(this.dragon.level(), this.landX, this.landY, this.landZ);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        this.ticks++;
        this.dragon.getMoveControl().setWantedPosition(this.landX, this.landY, this.landZ, 0.8);
        double ground = DragonAi.groundBelow(this.dragon.level(), this.dragon.getX(), this.dragon.getY() + 1.0, this.dragon.getZ());
        if (this.dragon.onGround() || this.dragon.getY() - ground < 1.5) {
            this.dragon.setFlying(false);
        }
    }
}
