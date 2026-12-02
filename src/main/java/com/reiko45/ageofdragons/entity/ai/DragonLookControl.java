package com.reiko45.ageofdragons.entity.ai;

import com.reiko45.ageofdragons.entity.DragonEntity;
import java.util.Optional;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.phys.Vec3;

/**
 * Head aiming for dragons. Vanilla aims the head pitch from the middle of the mob, but a dragon's mouth sits far in
 * front of and above its body on a long neck, and its fire comes out of the mouth. So the pitch here is aimed from the
 * mouth: a dragon looking at prey points its fire at it, even when the prey is close in under its head.
 */
public class DragonLookControl extends LookControl {
    private final DragonEntity dragon;

    public DragonLookControl(DragonEntity dragon) {
        super(dragon);
        this.dragon = dragon;
    }

    @Override
    protected Optional<Float> getXRotD() {
        Vec3 mouth = this.dragon.getBreath().mouthPosition();
        double dx = this.wantedX - mouth.x;
        double dy = this.wantedY - mouth.y;
        double dz = this.wantedZ - mouth.z;
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.dragon.getYHeadRot());
        // something behind the snout (under the neck) is looked at straight down rather than backwards
        double horizontal = dx * forward.x + dz * forward.z > 0.0 ? Math.sqrt(dx * dx + dz * dz) : 0.0;
        if (Math.abs(dy) < 1.0E-5 && horizontal < 1.0E-5) {
            return Optional.empty();
        }
        float pitch = (float) -(Mth.atan2(dy, horizontal) * Mth.RAD_TO_DEG);
        return Optional.of(Mth.clamp(pitch, -DragonEntity.MAX_HEAD_PITCH, DragonEntity.MAX_HEAD_PITCH));
    }
}
