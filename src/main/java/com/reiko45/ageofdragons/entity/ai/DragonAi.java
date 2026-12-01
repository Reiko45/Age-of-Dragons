package com.reiko45.ageofdragons.entity.ai;

import com.reiko45.ageofdragons.entity.DragonEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Small helpers shared by the dragon flight goals. */
public final class DragonAi {
    private DragonAi() {
    }

    /**
     * Top surface of the first solid block or fluid below {@code startY} (scans at most 96 blocks). Works under
     * ceilings (the Nether), unlike heightmaps.
     */
    public static double groundBelow(Level level, double x, double startY, double z) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, startY, z).mutable();
        int minY = Math.max(level.getMinBuildHeight(), pos.getY() - 96);
        while (pos.getY() > minY) {
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || !level.getFluidState(pos).isEmpty()) {
                return pos.getY() + 1.0;
            }
            pos.move(0, -1, 0);
        }
        return minY;
    }

    /** Whether the column below is fluid (no landing there). */
    public static boolean isFluidBelow(Level level, double x, double groundY, double z) {
        return !level.getFluidState(BlockPos.containing(x, groundY - 1.0, z)).isEmpty();
    }

    /** A flight height above the ground at (x, z): higher in the open, lower under a ceiling. */
    public static double cruiseHeight(DragonEntity dragon, double x, double z, double minAboveGround, double maxAboveGround) {
        Level level = dragon.level();
        double ground = groundBelow(level, x, dragon.getY() + 12.0, z);
        double above = minAboveGround + dragon.getRandom().nextDouble() * (maxAboveGround - minAboveGround);
        if (level.dimensionType().hasCeiling()) {
            above = Math.min(above, 6.0);
        }
        double y = ground + above + dragon.getBbHeight() * 0.5;
        return Math.min(y, level.getMaxBuildHeight() - dragon.getBbHeight() - 2.0);
    }
}
