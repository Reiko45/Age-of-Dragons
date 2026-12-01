package com.reiko45.ageofdragons.entity.ai;

import com.reiko45.ageofdragons.entity.DragonEntity;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.phys.AABB;

/**
 * Like {@link NearestAttackableTargetGoal}, but searches the full follow range vertically. Vanilla only looks 4 blocks
 * up and down, so a flying dragon would never notice prey on the ground.
 */
public class DragonTargetGoal<T extends LivingEntity> extends NearestAttackableTargetGoal<T> {
    public DragonTargetGoal(DragonEntity dragon, Class<T> targetType, int randomInterval, @Nullable Predicate<LivingEntity> predicate) {
        super(dragon, targetType, randomInterval, true, false, predicate);
    }

    @Override
    protected AABB getTargetSearchArea(double targetDistance) {
        return this.mob.getBoundingBox().inflate(targetDistance, targetDistance, targetDistance);
    }
}
