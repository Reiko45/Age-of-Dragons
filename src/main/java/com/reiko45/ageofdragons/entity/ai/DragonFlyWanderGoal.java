package com.reiko45.ageofdragons.entity.ai;

import com.reiko45.ageofdragons.entity.DragonEntity;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;

/** Lazy circling flight when there is nothing to fight. */
public class DragonFlyWanderGoal extends Goal {
    private final DragonEntity dragon;
    private double x;
    private double y;
    private double z;
    private int ticks;

    public DragonFlyWanderGoal(DragonEntity dragon) {
        this.dragon = dragon;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return this.dragon.isFlying() && this.dragon.getTarget() == null
                && (!this.dragon.getMoveControl().hasWanted() || this.dragon.getRandom().nextInt(20) == 0);
    }

    @Override
    public void start() {
        this.ticks = 0;
        double range = 16.0 + this.dragon.getBbWidth() * 4.0;
        this.x = this.dragon.getX() + (this.dragon.getRandom().nextDouble() * 2.0 - 1.0) * range;
        this.z = this.dragon.getZ() + (this.dragon.getRandom().nextDouble() * 2.0 - 1.0) * range;
        this.y = DragonAi.cruiseHeight(this.dragon, this.x, this.z, 8.0, 20.0);
        this.dragon.getMoveControl().setWantedPosition(this.x, this.y, this.z, 0.8);
    }

    @Override
    public boolean canContinueToUse() {
        return this.dragon.isFlying() && this.dragon.getTarget() == null && this.ticks < 200
                && this.dragon.getMoveControl().hasWanted();
    }

    @Override
    public void tick() {
        this.ticks++;
    }
}
