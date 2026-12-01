package com.reiko45.ageofdragons.entity;

import java.util.Arrays;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Client-side state of a dragon's fire breath: a stream of flame "puffs" (drawn as real fire by
 * {@code DragonFlameRenderer}, not vanilla particles).
 *
 * <p>While the dragon breathes, puffs leave the mouth a few times per tick. Each one then flies on its own in a
 * straight line through the world, from where and in the direction the mouth faced when it left, rising as it goes.
 * So the stream travels out of the mouth, bends into an arc when the head sweeps, and detaches and burns out when
 * the breath stops. Two kinds of flame make up the stream: a narrow, fast <b>core</b> of streaks, and <b>billows</b>
 * that bloom further out with their flames licking upward. Each flame lives a slightly different time, so the end
 * of the stream is ragged rather than a flat edge.
 *
 * <p>Times are in ticks. The render time between ticks N-1 and N is {@code N - 1 + partialTick}.
 */
public class DragonFlameStream {
    /** Ticks a flame takes to fly the full stream length (the damage front moves at the same speed). */
    public static final int LIFETIME = DragonFireBreath.FRONT_TICKS;
    /** Longest a single flame can live: flames live 0.75-1.15 x LIFETIME, which makes the stream's end ragged. */
    public static final float MAX_LIFETIME = LIFETIME * 1.15F;
    private static final int CAPACITY = 160;
    private static final int PUFFS_PER_TICK = 3;
    /** Share of flames that billow out (the rest form the narrow core). */
    private static final float BILLOW_SHARE = 0.4F;
    private static final double SPREAD = Math.toRadians(4.0);
    /** Width of the stream as it leaves the mouth, in blocks, for a dragon of scale 1. */
    public static final float MOUTH_RADIUS = 0.2F;
    /** Final width of the stream: tan of its half-angle (before spread). */
    public static final float WIDTH_TAN = (float) Math.tan(Math.toRadians(11.0));
    /** How high the end of the stream has risen, as a fraction of its length (hot gas rises); billows rise more. */
    private static final float RISE = 0.08F;
    private static final float BILLOW_RISE = 0.16F;
    /** Ticks after the last render before the mouth position is estimated instead. */
    private static final int MOUTH_STALE_TICKS = 5;

    private final double[] ox = new double[CAPACITY];
    private final double[] oy = new double[CAPACITY];
    private final double[] oz = new double[CAPACITY];
    private final float[] dx = new float[CAPACITY];
    private final float[] dy = new float[CAPACITY];
    private final float[] dz = new float[CAPACITY];
    private final float[] birth = new float[CAPACITY];
    private final float[] length = new float[CAPACITY];
    private final float[] startRadius = new float[CAPACITY];
    private final float[] seed = new float[CAPACITY];
    private final float[] life = new float[CAPACITY];
    private final boolean[] billow = new boolean[CAPACITY];
    private int next;
    private int time;
    private long rng = 0x9E3779B97F4A7C15L;

    private Vec3 renderedMouth;
    private Vec3 renderedForward;
    private int renderedAt = Integer.MIN_VALUE;
    private Vec3 lastEmitMouth;

    public DragonFlameStream() {
        Arrays.fill(this.birth, -1.0E9F);
    }

    /** Called by the renderer every frame with the mouth bone's world position and forward direction. */
    public void setRenderedMouth(Vec3 position, Vec3 forward) {
        this.renderedMouth = position;
        this.renderedForward = forward;
        this.renderedAt = this.time;
    }

    public void tick(DragonEntity dragon) {
        this.time++;
        if (!dragon.isBreathing()) {
            this.lastEmitMouth = null;
            return;
        }
        Vec3 mouth;
        Vec3 forward;
        if (this.renderedMouth != null && this.time - this.renderedAt <= MOUTH_STALE_TICKS) {
            mouth = this.renderedMouth;
            forward = this.renderedForward;
        } else {
            mouth = dragon.getBreath().mouthPosition();
            forward = dragon.getViewVector(1.0F);
        }
        Vec3 from = this.lastEmitMouth != null ? this.lastEmitMouth : mouth;
        float streamLength = (float) dragon.getBreath().length();
        float mouthRadius = MOUTH_RADIUS * dragon.getScale();
        for (int k = 1; k <= PUFFS_PER_TICK; k++) {
            float f = k / (float) PUFFS_PER_TICK;
            Vec3 origin = from.lerp(mouth, f);
            this.emit(origin, this.jitter(forward), this.time - 1 + f, streamLength, mouthRadius);
        }
        this.lastEmitMouth = mouth;
    }

    private void emit(Vec3 origin, Vec3 direction, float bornAt, float streamLength, float mouthRadius) {
        int i = this.next;
        this.next = (this.next + 1) % CAPACITY;
        this.ox[i] = origin.x;
        this.oy[i] = origin.y;
        this.oz[i] = origin.z;
        this.dx[i] = (float) direction.x;
        this.dy[i] = (float) direction.y;
        this.dz[i] = (float) direction.z;
        this.birth[i] = bornAt;
        this.length[i] = streamLength;
        this.startRadius[i] = mouthRadius;
        this.seed[i] = this.nextFloat();
        this.life[i] = LIFETIME * 0.75F + (MAX_LIFETIME - LIFETIME * 0.75F) * this.nextFloat();
        this.billow[i] = this.nextFloat() < BILLOW_SHARE;
    }

    /** Tilts the direction by a small random angle so the stream isn't a perfect cone. */
    private Vec3 jitter(Vec3 forward) {
        Vec3 f = forward.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : forward.normalize();
        Vec3 side = Math.abs(f.y) > 0.95 ? new Vec3(1, 0, 0) : f.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(f).normalize();
        double angle = this.nextFloat() * SPREAD;
        double around = this.nextFloat() * Math.PI * 2.0;
        Vec3 offset = side.scale(Math.cos(around)).add(up.scale(Math.sin(around))).scale(Math.tan(angle));
        return f.add(offset).normalize();
    }

    private float nextFloat() {
        this.rng ^= this.rng << 13;
        this.rng ^= this.rng >>> 7;
        this.rng ^= this.rng << 17;
        return (this.rng >>> 40) / (float) (1L << 24);
    }

    // ------------------------------------------------------------------ reading puffs (renderer, tests)

    public int capacity() {
        return CAPACITY;
    }

    /** Render time for a partial tick: between the previous tick and this one. */
    public float renderTime(float partialTick) {
        return this.time - 1 + partialTick;
    }

    /** Age of puff {@code i} at {@code now}, in ticks; alive while it is in [0, its lifetime). */
    public float age(int i, float now) {
        return now - this.birth[i];
    }

    public boolean isAlive(int i, float now) {
        float a = this.age(i, now);
        return a >= 0.0F && a < this.life[i];
    }

    public boolean isBillow(int i) {
        return this.billow[i];
    }

    public boolean hasLivePuffs(float now) {
        for (int i = 0; i < CAPACITY; i++) {
            if (this.isAlive(i, now)) {
                return true;
            }
        }
        return false;
    }

    /** Fraction of its life puff {@code i} has lived, 0..1. */
    public float progress(int i, float now) {
        return Mth.clamp(this.age(i, now) / this.life[i], 0.0F, 1.0F);
    }

    /** How far along the stream puff {@code i} is, as a fraction of the stream length (all flames fly equally fast). */
    private float travel(int i, float now) {
        return Math.max(0.0F, this.age(i, now)) / LIFETIME;
    }

    /** World position of puff {@code i} at {@code now}. */
    public Vec3 position(int i, float now) {
        float t = this.travel(i, now);
        double travelled = this.length[i] * t;
        double rise = this.length[i] * (this.billow[i] ? BILLOW_RISE : RISE) * t * t;
        return new Vec3(this.ox[i] + this.dx[i] * travelled, this.oy[i] + this.dy[i] * travelled + rise,
                this.oz[i] + this.dz[i] * travelled);
    }

    /** Direction puff {@code i} is moving at {@code now} (including the upward drift). */
    public Vec3 velocityDirection(int i, float now) {
        float t = this.travel(i, now);
        Vec3 v = new Vec3(this.dx[i], this.dy[i] + 2.0 * (this.billow[i] ? BILLOW_RISE : RISE) * t, this.dz[i]);
        return v.normalize();
    }

    /**
     * Radius of puff {@code i} at {@code now}. Core flames stay narrow; billows only bloom once they are a quarter of the
     * way out and grow to the stream's full width. Both shrink away over the last part of their life.
     */
    public float radius(int i, float now) {
        float p = this.progress(i, now);
        float t = this.travel(i, now);
        float full = Math.max(this.startRadius[i], this.length[i] * WIDTH_TAN);
        float jitter = 0.8F + 0.4F * this.seed[i];
        float r;
        if (this.billow[i]) {
            float bloom = Mth.clamp((t - 0.2F) / 0.25F, 0.0F, 1.0F);
            r = Mth.lerp((float) Math.pow(t, 0.7), this.startRadius[i] * 1.5F, full * 1.1F) * bloom;
        } else {
            r = Mth.lerp((float) Math.pow(t, 0.8), this.startRadius[i], full * 0.45F);
        }
        r *= jitter;
        return p > 0.75F ? r * (1.0F - p) / 0.25F : r;
    }

    public float seed(int i) {
        return this.seed[i];
    }

    public float streamLength(int i) {
        return this.length[i];
    }
}
