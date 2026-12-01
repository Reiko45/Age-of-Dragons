package com.reiko45.ageofdragons.entity;

import net.minecraft.util.Mth;

/**
 * Procedural tail animation, ticked on the client and applied to the {@code tail1..tail4} bones by the model.
 *
 * <p>The tail is not keyframed: a looping animation always shows its seam and its repetition. Instead:
 * <ul>
 *   <li>a wave travels down the tail, driven by an <b>accumulated</b> phase, so changing speed never makes it jump;</li>
 *   <li>a second, slower wave at an incommensurate ratio (0.61) is mixed in, so the motion never visibly repeats;</li>
 *   <li>speed and amplitude blend smoothly between standing, walking and flying, and bigger dragons sway slower;</li>
 *   <li>secondary motion: the tail swings out when the dragon turns and trails behind when it climbs or dives.</li>
 * </ul>
 * All angles are in degrees.
 */
public class DragonTailMotion {
    public static final int SEGMENTS = 4;

    /** One full sway every 3.2 seconds for a standing dragon of tier 1's default size. */
    private static final float IDLE_RATE = Mth.TWO_PI / 64.0F;
    private static final float SECONDARY = 0.61F;
    /** Phase wraps after 100 turns: a whole number of cycles for every wave below (x1, x0.61, x0.5), so no jump. */
    private static final float WRAP = Mth.TWO_PI * 100.0F;
    /** Horizontal speed (blocks per tick) below which a flying dragon counts as hovering. */
    private static final float HOVER_SPEED = 0.1F;

    private float phase;
    private float phaseO;
    private float amount = 1.0F;
    private float amountO = 1.0F;
    private float turnYaw;
    private float turnYawO;
    private float lift;
    private float liftO;
    private float horizontalSpeed;
    private boolean hovering;
    private boolean started;

    public void tick(DragonEntity dragon) {
        this.phaseO = this.phase;
        this.amountO = this.amount;
        this.turnYawO = this.turnYaw;
        this.liftO = this.lift;

        // Client-side motion isn't reliably synced for mobs, so measure it from the position change.
        double dx = dragon.getX() - dragon.xo;
        double dy = dragon.getY() - dragon.yo;
        double dz = dragon.getZ() - dragon.zo;
        this.horizontalSpeed += ((float) Math.sqrt(dx * dx + dz * dz) - this.horizontalSpeed) * 0.25F;
        boolean flying = dragon.isFlying();
        this.hovering = flying && this.horizontalSpeed < HOVER_SPEED;
        float walk = flying ? 0.0F : Mth.clamp(dragon.walkAnimation.speed(), 0.0F, 1.0F);

        // Speed of the sway: faster when walking or flying, slower for bigger dragons.
        float size = DragonEntity.motionTempo(dragon.getScale());
        float rate = flying ? (this.hovering ? 2.2F : 1.8F) : 1.0F + 2.5F * walk;
        this.phase += IDLE_RATE * size * rate;
        if (this.phase > WRAP) {
            this.phase -= WRAP;
            this.phaseO -= WRAP;
        }

        float amountTarget = flying ? 0.6F : 1.0F + 1.2F * walk;
        this.amount += (amountTarget - this.amount) * 0.08F;

        // The tail swings out opposite to turns and settles back.
        float turn = this.started ? Mth.wrapDegrees(dragon.yBodyRot - dragon.yBodyRotO) : 0.0F;
        float turnTarget = Mth.clamp(-turn * 3.0F, -35.0F, 35.0F);
        this.turnYaw += (turnTarget - this.turnYaw) * 0.12F;

        // Held straight out in flight, hanging while hovering, trailing behind when climbing or diving.
        float liftTarget = flying ? (this.hovering ? -12.0F : 8.0F) : 0.0F;
        if (this.started) {
            liftTarget += Mth.clamp((float) -dy * 50.0F, -15.0F, 15.0F);
        }
        this.lift += (liftTarget - this.lift) * 0.1F;
        this.started = true;
    }

    /** Whether the dragon is flying but barely moving (used to pick the hover animation). */
    public boolean isHovering() {
        return this.hovering;
    }

    /** Side-to-side angle of tail segment {@code i} (0 = base), relative to its rest pose. */
    public float segmentYaw(int i, float partialTick) {
        float p = Mth.lerp(partialTick, this.phaseO, this.phase);
        float a = Mth.lerp(partialTick, this.amountO, this.amount);
        float turn = Mth.lerp(partialTick, this.turnYawO, this.turnYaw);
        float wave = Mth.sin(p - 0.9F * i) + 0.35F * Mth.sin(SECONDARY * p + 1.3F - 0.6F * i);
        return a * (3.0F + 2.5F * i) * wave + turn * (0.5F + 0.25F * i);
    }

    /** Up/down angle of tail segment {@code i} relative to its rest pose; positive lifts the tail. */
    public float segmentLift(int i, float partialTick) {
        float p = Mth.lerp(partialTick, this.phaseO, this.phase);
        float a = Mth.lerp(partialTick, this.amountO, this.amount);
        float l = Mth.lerp(partialTick, this.liftO, this.lift);
        float drift = a * 1.5F * Mth.sin(0.5F * p + 0.7F - 0.5F * i);
        return (i == 0 ? l : l * 0.3F) + drift;
    }
}
