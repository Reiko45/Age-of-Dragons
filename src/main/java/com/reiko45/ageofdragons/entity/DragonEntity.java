package com.reiko45.ageofdragons.entity;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.Config;
import com.reiko45.ageofdragons.entity.ai.DragonFlyAttackGoal;
import com.reiko45.ageofdragons.entity.ai.DragonFlyWanderGoal;
import com.reiko45.ageofdragons.entity.ai.DragonLandGoal;
import com.reiko45.ageofdragons.entity.ai.DragonLookControl;
import com.reiko45.ageofdragons.entity.ai.DragonMeleeAttackGoal;
import com.reiko45.ageofdragons.entity.ai.DragonMoveControl;
import com.reiko45.ageofdragons.entity.ai.DragonTakeOffGoal;
import com.reiko45.ageofdragons.entity.ai.DragonTargetGoal;
import com.reiko45.ageofdragons.registry.ModSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A wild, hostile, fire-breathing dragon. One entity type covers all five tiers: the tier is synced entity data and
 * every tier-dependent stat (health, damage, armor, size, speed, breath) is applied as attribute base values in
 * {@link #setTier(int, boolean)}. Size uses vanilla's {@code scale} attribute, which scales the hitbox and (through
 * GeckoLib) the rendered model.
 */
public class DragonEntity extends Monster implements GeoEntity {
    public static final float BASE_WIDTH = 1.6F;
    public static final float BASE_HEIGHT = 1.3F;

    public static final String TAG_TIER = "Tier";
    public static final String TAG_GROWTH = "GrowthPoints";
    public static final String TAG_HAS_GROWN = "HasGrown";
    public static final String TAG_FLYING = "Flying";

    private static final EntityDataAccessor<Integer> DATA_TIER = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_FLYING = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_BREATHING = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.BOOLEAN);

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.dragon.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.dragon.walk");
    private static final RawAnimation FLY = RawAnimation.begin().thenLoop("animation.dragon.fly");
    private static final RawAnimation HOVER = RawAnimation.begin().thenLoop("animation.dragon.hover");
    private static final RawAnimation BREATH = RawAnimation.begin().thenLoop("animation.dragon.breath");
    private static final RawAnimation BITE = RawAnimation.begin().thenPlay("animation.dragon.bite");
    private static final RawAnimation ROAR = RawAnimation.begin().thenPlay("animation.dragon.roar");

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final DragonFireBreath breath = new DragonFireBreath(this);
    /** Client-side procedural tail animation (see {@link DragonTailMotion}). */
    private final DragonTailMotion tailMotion = new DragonTailMotion();

    private int growthPoints;
    private boolean hasGrown;
    /** Client-side: the fire stream being breathed (drawn by DragonFlameRenderer). */
    private final DragonFlameStream flameStream = new DragonFlameStream();
    /** Ticks spent in the current flight; used by the landing goal. */
    private int flightTicks;
    /** Server-side: ticks until the dragon may roar again. */
    private int roarCooldown;
    /**
     * Client-side: how far (0..1) the drawn head is locked onto where the dragon looks, cancelling the tilt the body and
     * neck get from the current pose. Eases in while the dragon breathes fire (see DragonModel).
     */
    private float breathAim;
    private float breathAimO;

    public DragonEntity(EntityType<? extends DragonEntity> type, Level level) {
        super(type, level);
        this.moveControl = new DragonMoveControl(this);
        this.lookControl = new DragonLookControl(this);
        this.setPathfindingMalus(PathType.DANGER_FIRE, 0.0F);
        this.setPathfindingMalus(PathType.DAMAGE_FIRE, 0.0F);
        this.setPathfindingMalus(PathType.LAVA, 8.0F);
        this.setPathfindingMalus(PathType.WATER, -1.0F);
    }

    /**
     * Natural spawns only happen where a dragon of tier 1's size fits (the entity type's own box is smaller than
     * any real dragon, since the scale attribute sizes them up).
     */
    public static boolean checkDragonSpawnRules(EntityType<DragonEntity> type, ServerLevelAccessor level, MobSpawnType spawnType,
                                                BlockPos pos, RandomSource random) {
        if (!Monster.checkAnyLightMonsterSpawnRules(type, level, spawnType, pos, random)) {
            return false;
        }
        float tier1 = (float) Config.tier(DragonTier.MIN).scale.get().doubleValue();
        return level.noCollision(type.getDimensions().scale(tier1).makeBoundingBox(Vec3.atBottomCenterOf(pos)));
    }

    /**
     * Animation tempo for a dragon of this size: 1.0 at tier 1's default size, slower for bigger dragons (a 4x
     * larger dragon steps and flaps at half the rate), so huge dragons move with weight instead of scurrying.
     */
    public static float motionTempo(float scale) {
        return Mth.sqrt((float) DragonTier.WHELP.scale / Math.max(0.25F, scale));
    }

    public static AttributeSupplier.Builder createAttributes() {
        DragonTier t = DragonTier.WHELP;
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, t.health)
                .add(Attributes.ATTACK_DAMAGE, t.attackDamage)
                .add(Attributes.ATTACK_KNOCKBACK, 1.0)
                .add(Attributes.ARMOR, t.armor)
                .add(Attributes.ARMOR_TOUGHNESS, t.armorToughness)
                .add(Attributes.KNOCKBACK_RESISTANCE, t.knockbackResistance)
                .add(Attributes.MOVEMENT_SPEED, t.movementSpeed)
                .add(Attributes.FLYING_SPEED, t.flyingSpeed)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    // ------------------------------------------------------------------ AI

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new DragonTakeOffGoal(this));
        this.goalSelector.addGoal(2, new DragonLandGoal(this));
        this.goalSelector.addGoal(3, new DragonFlyAttackGoal(this));
        this.goalSelector.addGoal(3, new DragonMeleeAttackGoal(this, 1.2));
        this.goalSelector.addGoal(5, new DragonFlyWanderGoal(this));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return !DragonEntity.this.isFlying() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !DragonEntity.this.isFlying() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, DragonEntity.class));
        this.targetSelector.addGoal(2, new DragonTargetGoal<>(this, Player.class, 10, null));
        this.targetSelector.addGoal(3, new DragonTargetGoal<>(this, Animal.class, 40, animal -> Config.HUNT_ANIMALS.get()));
    }

    // ------------------------------------------------------------------ synced data

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_TIER, 0); // 0 = not chosen yet (rolled in finalizeSpawn)
        builder.define(DATA_FLYING, false);
        builder.define(DATA_BREATHING, false);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_TIER.equals(key)) {
            this.refreshDimensions();
        }
    }

    public int getTier() {
        return DragonTier.clamp(this.entityData.get(DATA_TIER));
    }

    private boolean isTierAssigned() {
        return this.entityData.get(DATA_TIER) != 0;
    }

    public boolean isFlying() {
        return this.entityData.get(DATA_FLYING);
    }

    public void setFlying(boolean flying) {
        if (flying != this.isFlying()) {
            this.entityData.set(DATA_FLYING, flying);
            this.flightTicks = 0;
        }
        this.setNoGravity(flying);
        if (flying) {
            this.getNavigation().stop();
        }
    }

    public int getFlightTicks() {
        return this.flightTicks;
    }

    public boolean isBreathing() {
        return this.entityData.get(DATA_BREATHING);
    }

    public void setBreathing(boolean breathing) {
        this.entityData.set(DATA_BREATHING, breathing);
    }

    public DragonFireBreath getBreath() {
        return this.breath;
    }

    public DragonFlameStream getFlameStream() {
        return this.flameStream;
    }

    /** How much per tick the drawn head locks onto (or lets go of) the look direction when a breath starts (or ends). */
    private static final float BREATH_AIM_SPEED = 0.25F;

    /** Client-side: how far the drawn head is locked onto the look direction, 0..1 (see {@link #breathAim}). */
    public float getBreathAim(float partialTick) {
        return Mth.lerp(partialTick, this.breathAimO, this.breathAim);
    }

    public DragonTailMotion getTailMotion() {
        return this.tailMotion;
    }

    public Config.TierStats stats() {
        return Config.tier(this.getTier());
    }

    // ------------------------------------------------------------------ tiers

    /**
     * Sets the tier and applies that tier's stats from the config.
     *
     * @param heal whether to refill health to the new maximum
     */
    public void setTier(int tier, boolean heal) {
        tier = DragonTier.clamp(tier);
        this.entityData.set(DATA_TIER, tier);
        Config.TierStats s = Config.tier(tier);
        setBase(Attributes.MAX_HEALTH, s.health.get());
        setBase(Attributes.ATTACK_DAMAGE, s.attackDamage.get());
        setBase(Attributes.ARMOR, s.armor.get());
        setBase(Attributes.ARMOR_TOUGHNESS, s.armorToughness.get());
        setBase(Attributes.KNOCKBACK_RESISTANCE, s.knockbackResistance.get());
        setBase(Attributes.MOVEMENT_SPEED, s.movementSpeed.get());
        setBase(Attributes.FLYING_SPEED, s.flyingSpeed.get());
        setBase(Attributes.SCALE, s.scale.get());
        setBase(Attributes.STEP_HEIGHT, Math.max(1.0, s.scale.get() * 0.8));
        this.refreshDimensions();
        if (heal) {
            this.setHealth(this.getMaxHealth());
        } else if (this.getHealth() > this.getMaxHealth()) {
            this.setHealth(this.getMaxHealth());
        }
    }

    private void setBase(Holder<Attribute> attribute, double value) {
        AttributeInstance instance = this.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("entity." + AgeOfDragons.MODID + ".dragon." + DragonTier.of(this.getTier()).id);
    }

    @Override
    @SuppressWarnings("deprecation") // override-only API: NeoForge wraps external calls in EventHooks.finalizeMobSpawn
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType,
                                        @Nullable SpawnGroupData spawnGroupData) {
        int tier = this.isTierAssigned() ? this.getTier() : this.largestTierThatFits(level, this.rollTier(level, difficulty));
        this.setTier(tier, true);
        return super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
    }

    private int rollTier(ServerLevelAccessor level, DifficultyInstance difficulty) {
        RandomSource random = this.getRandom();
        int minTier = level.getLevel().dimension() == Level.NETHER ? Config.NETHER_MIN_TIER.get() : DragonTier.MIN;
        int total = 0;
        for (int t = minTier; t <= DragonTier.MAX; t++) {
            total += Config.spawnWeight(t);
        }
        int tier = minTier;
        if (total > 0) {
            int roll = random.nextInt(total);
            for (int t = minTier; t <= DragonTier.MAX; t++) {
                roll -= Config.spawnWeight(t);
                if (roll < 0) {
                    tier = t;
                    break;
                }
            }
        }
        if (Config.DIFFICULTY_TIER_BONUS.get() && random.nextFloat() < difficulty.getSpecialMultiplier() * 0.25F) {
            tier++;
        }
        return DragonTier.clamp(tier);
    }

    /** Steps the tier down until the scaled hitbox fits where the dragon is standing. */
    private int largestTierThatFits(LevelAccessor level, int tier) {
        for (int t = tier; t > DragonTier.MIN; t--) {
            if (level.noCollision(this, this.boxForTier(t))) {
                return t;
            }
        }
        return DragonTier.MIN;
    }

    /** Whether the dragon's hitbox at {@code tier} would fit where it is now. */
    public boolean hasRoomFor(int tier) {
        return this.level().noCollision(this, this.boxForTier(tier));
    }

    private AABB boxForTier(int tier) {
        return this.getType().getDimensions().scale((float) Config.tier(tier).scale.get().doubleValue()).makeBoundingBox(this.position());
    }

    // ------------------------------------------------------------------ growth

    public int getGrowthPoints() {
        return this.growthPoints;
    }

    public boolean hasGrown() {
        return this.hasGrown;
    }

    /** Adds growth points and grows through as many tiers as they pay for (if there is room to grow). */
    public void addGrowth(int points) {
        if (!Config.GROWTH_ENABLED.get() || points <= 0) {
            return;
        }
        this.growthPoints += points;
        int needed = Config.pointsToLeaveTier(this.getTier());
        while (needed > 0 && this.growthPoints >= needed && this.hasRoomFor(this.getTier() + 1)) {
            this.growthPoints -= needed;
            this.growUp();
            needed = Config.pointsToLeaveTier(this.getTier());
        }
        if (needed < 0) {
            this.growthPoints = 0;
        }
    }

    private void growUp() {
        this.setTier(this.getTier() + 1, true);
        this.hasGrown = true;
        this.setPersistenceRequired();
        if (this.level() instanceof ServerLevel server) {
            this.roar(true);
            server.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + this.getBbHeight() * 0.5, this.getZ(),
                    60, this.getBbWidth() * 0.6, this.getBbHeight() * 0.4, this.getBbWidth() * 0.6, 0.05);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + this.getBbHeight() * 0.5, this.getZ(),
                    30, this.getBbWidth() * 0.6, this.getBbHeight() * 0.4, this.getBbWidth() * 0.6, 0.02);
        }
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        boolean result = super.killedEntity(level, victim);
        double points = victim.getMaxHealth();
        if (victim instanceof Player) {
            points *= Config.PLAYER_KILL_GROWTH_MULTIPLIER.get();
        }
        this.addGrowth((int) Math.ceil(points));
        return result;
    }

    // ------------------------------------------------------------------ ticking & movement

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.breathAimO = this.breathAim;
            this.breathAim = Mth.approach(this.breathAim, this.isBreathing() ? 1.0F : 0.0F, BREATH_AIM_SPEED);
            this.tailMotion.tick(this);
            this.flameStream.tick(this);
        } else {
            this.breath.tick();
            if (this.roarCooldown > 0) {
                this.roarCooldown--;
            }
            if (this.isFlying()) {
                this.flightTicks++;
                this.fallDistance = 0.0F;
            }
            int interval = Config.PASSIVE_GROWTH_INTERVAL.get();
            if (interval > 0 && this.tickCount % interval == 0) {
                this.addGrowth(1);
            }
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // Flying dragons that touch down in water or lava take off again instead of sinking.
        if (!this.level().isClientSide && !this.isFlying() && (this.isInWater() || this.isInLava()) && this.getTarget() != null) {
            this.setFlying(true);
        }
    }

    @Override
    public void travel(Vec3 travelVector) {
        if (this.isFlying()) {
            if (this.isControlledByLocalInstance()) {
                this.move(MoverType.SELF, this.getDeltaMovement());
                this.setDeltaMovement(this.getDeltaMovement().scale(0.96));
            }
            this.calculateEntityAnimation(false);
        } else {
            super.travel(travelVector);
        }
    }

    /**
     * The neck, tail and wings reach far outside the torso-sized hitbox, so render-culling uses a much bigger box;
     * otherwise a dragon would vanish whenever its body is just off screen.
     */
    @Override
    public AABB getBoundingBoxForCulling() {
        double reach = this.getBbWidth() * 2.2;
        if (this.level().isClientSide && this.flameStream.hasLivePuffs(this.flameStream.renderTime(1.0F))) {
            reach = Math.max(reach, this.breath.length() + 4.0); // keep a long fire stream on screen
        }
        return this.getBoundingBox().inflate(reach, this.getBbHeight() * 1.2, reach);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        this.triggerAnim("action", "bite");
        return super.doHurtTarget(target);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return this.getTier() < 4 && !this.hasGrown && super.removeWhenFarAway(distanceToClosestPlayer);
    }

    @Override
    protected int getBaseExperienceReward() {
        return this.stats().experience.get();
    }

    @Override
    public int getMaxHeadYRot() {
        return 60;
    }

    /**
     * How far a dragon can tilt its head up or down, in degrees. Vanilla mobs stop at 30-40, but a dragon flying above
     * its prey has to look well down to breathe fire at it (the fire goes where the head points).
     */
    public static final float MAX_HEAD_PITCH = 80.0F;

    @Override
    public int getMaxHeadXRot() {
        return (int) MAX_HEAD_PITCH;
    }

    // ------------------------------------------------------------------ sounds

    /** Ticks between roars. */
    public static final int ROAR_COOLDOWN = 160;
    /** How long the roar animation (head reared back, jaws wide) lasts. No fire breath meanwhile. */
    public static final int ROAR_TICKS = 40;

    /**
     * Roars: plays the dragon roar with the roar animation (head up, jaws wide, wings flared). Bigger dragons roar
     * deeper and a little louder. Does nothing while the roar is cooling down, unless {@code force}.
     */
    public void roar(boolean force) {
        if (this.level().isClientSide || (!force && (this.roarCooldown > 0 || this.isBreathing()))) {
            return;
        }
        // a dragon can't roar and breathe fire at once (the roar rears its head back)
        this.breath.stop();
        this.roarCooldown = ROAR_COOLDOWN;
        this.triggerAnim("action", "roar");
        float pitch = 1.2F - 0.1F * this.getTier() + (this.random.nextFloat() - 0.5F) * 0.06F;
        this.level().playSound(null, this.getX(), this.getEyeY(), this.getZ(), ModSounds.DRAGON_ROAR.get(), SoundSource.HOSTILE,
                roarVolume(this.getTier()), pitch);
    }

    /**
     * Volume of a tier's roar: the {@code roarVolume} config, a little louder for bigger dragons, never above 1 (Minecraft
     * clamps the gain at 1). The hearing range doesn't depend on it: the roar fades out over 80 blocks
     * (sounds.json {@code attenuation_distance}) and is sent to everyone within 80 (ModSounds).
     */
    public static float roarVolume(int tier) {
        double volume = Config.ROAR_VOLUME.get() * (0.8 + 0.1 * DragonTier.clamp(tier));
        return (float) Math.min(1.0, volume);
    }

    public int getRoarCooldown() {
        return this.roarCooldown;
    }

    /** Server-side: whether the roar animation is still playing. */
    public boolean isRoaring() {
        return this.roarCooldown > ROAR_COOLDOWN - ROAR_TICKS;
    }

    /** A dragon roars when it spots a player and starts hunting them. */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        LivingEntity previous = this.getTarget();
        super.setTarget(target);
        if (target instanceof Player && target != previous && this.isAlive()) {
            this.roar(false);
        }
    }

    /** The idle sound is the roar too (less often than vanilla mobs' ambient sounds). */
    @Override
    public void playAmbientSound() {
        this.roar(false);
    }

    public float tierPitch() {
        // Bigger dragons sound deeper.
        return 1.35F - 0.15F * this.getTier() + (this.random.nextFloat() - 0.5F) * 0.1F;
    }

    @Override
    public float getVoicePitch() {
        return this.tierPitch();
    }

    @Override
    protected float getSoundVolume() {
        return 0.8F + 0.4F * this.getTier();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.DRAGON_ROAR.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENDER_DRAGON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RAVAGER_DEATH;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 500;
    }

    // ------------------------------------------------------------------ save data

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_TIER, this.getTier());
        tag.putInt(TAG_GROWTH, this.growthPoints);
        tag.putBoolean(TAG_HAS_GROWN, this.hasGrown);
        tag.putBoolean(TAG_FLYING, this.isFlying());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_TIER)) {
            boolean wasAssigned = this.isTierAssigned();
            int oldTier = this.getTier();
            int newTier = DragonTier.clamp(tag.getInt(TAG_TIER));
            // Heal when an existing dragon's tier is changed (spawn eggs, /data) or when no health was given (/summon).
            boolean heal = (wasAssigned && newTier != oldTier) || !tag.contains("Health");
            this.setTier(newTier, heal);
        }
        this.growthPoints = tag.getInt(TAG_GROWTH);
        this.hasGrown = tag.getBoolean(TAG_HAS_GROWN);
        this.setFlying(tag.getBoolean(TAG_FLYING));
    }

    // ------------------------------------------------------------------ GeckoLib

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 6, state -> {
            state.getController().setAnimationSpeed(motionTempo(this.getScale()));
            if (this.isFlying()) {
                return state.setAndContinue(this.tailMotion.isHovering() ? HOVER : FLY);
            }
            return state.setAndContinue(state.isMoving() ? WALK : IDLE);
        }));
        controllers.add(new AnimationController<>(this, "breath", 4,
                state -> this.isBreathing() ? state.setAndContinue(BREATH) : PlayState.STOP));
        controllers.add(new AnimationController<>(this, "action", 2, state -> PlayState.STOP)
                .triggerableAnim("bite", BITE)
                .triggerableAnim("roar", ROAR));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }
}
