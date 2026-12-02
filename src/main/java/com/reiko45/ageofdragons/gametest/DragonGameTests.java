package com.reiko45.ageofdragons.gametest;

import com.reiko45.ageofdragons.AgeOfDragons;
import com.reiko45.ageofdragons.Config;
import com.reiko45.ageofdragons.entity.DragonEntity;
import com.reiko45.ageofdragons.entity.DragonFireBreath;
import com.reiko45.ageofdragons.entity.DragonFlameStream;
import com.reiko45.ageofdragons.entity.DragonTailMotion;
import com.reiko45.ageofdragons.entity.DragonTier;
import com.reiko45.ageofdragons.registry.ModEntities;
import com.reiko45.ageofdragons.registry.ModItems;
import com.reiko45.ageofdragons.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Run with {@code ./gradlew runGameTestServer}. All tests use a 15x10x15 stone-floored arena
 * ({@code data/age_of_dragons/structure/dragon_arena.nbt}).
 */
@GameTestHolder(AgeOfDragons.MODID)
@PrefixGameTestTemplate(false)
public final class DragonGameTests {
    private static final String ARENA = "dragon_arena";
    // Positions are relative to the structure block, which sits one block below the arena floor (floor = y 1).
    private static final BlockPos CENTER = new BlockPos(7, 2, 7);
    private static final double EPSILON = 1.0E-3;
    private static final float PLAYER_HEIGHT = 1.8F;

    private DragonGameTests() {
    }

    /**
     * Every tier gets exactly its configured stats, each tier is strictly bigger and tougher than the last, and even
     * tier 1 is taller than a player.
     */
    @GameTest(template = ARENA)
    public static void tierStatsScaleUp(GameTestHelper helper) {
        double lastHealth = 0;
        double lastDamage = 0;
        double lastWidth = 0;
        for (DragonTier tier : DragonTier.values()) {
            DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
            dragon.setNoAi(true);
            dragon.setTier(tier.level, true);

            assertClose(helper, tier.health, dragon.getMaxHealth(), "tier " + tier.level + " max health");
            assertClose(helper, tier.health, dragon.getHealth(), "tier " + tier.level + " starts at full health");
            assertClose(helper, tier.attackDamage, dragon.getAttributeValue(Attributes.ATTACK_DAMAGE), "tier " + tier.level + " attack damage");
            assertClose(helper, tier.armor, dragon.getAttributeValue(Attributes.ARMOR), "tier " + tier.level + " armor");
            assertClose(helper, tier.scale, dragon.getScale(), "tier " + tier.level + " scale");
            assertClose(helper, DragonEntity.BASE_WIDTH * tier.scale, dragon.getBbWidth(), "tier " + tier.level + " hitbox width");

            helper.assertTrue(dragon.getMaxHealth() > lastHealth, "tier " + tier.level + " should have more health than the tier below");
            helper.assertTrue(dragon.getAttributeValue(Attributes.ATTACK_DAMAGE) > lastDamage, "tier " + tier.level + " should hit harder");
            helper.assertTrue(dragon.getBbWidth() > lastWidth, "tier " + tier.level + " should be bigger");
            helper.assertTrue(dragon.getBbHeight() > PLAYER_HEIGHT, "tier " + tier.level + " should be taller than a player, is "
                    + dragon.getBbHeight());
            lastHealth = dragon.getMaxHealth();
            lastDamage = dragon.getAttributeValue(Attributes.ATTACK_DAMAGE);
            lastWidth = dragon.getBbWidth();
            dragon.discard();
        }
        helper.succeed();
    }

    /** Vanilla caps max health at 1024; tier 5 must really have 2000. */
    @GameTest(template = ARENA)
    public static void maxHealthCapRaised(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
        dragon.setNoAi(true);
        dragon.setTier(5, true);
        assertClose(helper, 2000.0, dragon.getMaxHealth(), "tier 5 max health above vanilla's 1024 cap");
        helper.succeed();
    }

    /** {@code /summon age_of_dragons:dragon ~ ~ ~ {Tier:4}} gives a full-health tier 4. */
    @GameTest(template = ARENA)
    public static void summonWithTierNbt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Vec3 pos = helper.absoluteVec(Vec3.atBottomCenterOf(CENTER));
        CompoundTag tag = new CompoundTag();
        tag.putString("id", AgeOfDragons.MODID + ":dragon");
        tag.putInt(DragonEntity.TAG_TIER, 4);
        tag.putBoolean("NoAI", true);
        Entity entity = EntityType.loadEntityRecursive(tag, level, e -> {
            e.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
            return e;
        });
        helper.assertTrue(entity instanceof DragonEntity, "summoned entity should be a dragon");
        level.addFreshEntity(entity);
        DragonEntity dragon = (DragonEntity) entity;
        helper.assertTrue(dragon.getTier() == 4, "summoned dragon should be tier 4, was " + dragon.getTier());
        assertClose(helper, DragonTier.ELDER.health, dragon.getHealth(), "summoned tier 4 health");
        helper.succeed();
    }

    /** The tier 5 spawn egg spawns a full-health tier 5, whatever tier the random roll picked first. */
    @GameTest(template = ARENA)
    public static void spawnEggSetsTier(GameTestHelper helper) {
        ItemStack egg = new ItemStack(ModItems.SPAWN_EGGS.get(4).get());
        DragonEntity dragon = ModEntities.DRAGON.get().spawn(helper.getLevel(), egg, null, helper.absolutePos(CENTER),
                MobSpawnType.SPAWN_EGG, true, false);
        helper.assertTrue(dragon != null, "egg should spawn a dragon");
        dragon.setNoAi(true);
        helper.assertTrue(dragon.getTier() == 5, "egg dragon should be tier 5, was " + dragon.getTier());
        assertClose(helper, DragonTier.ANCIENT.health, dragon.getHealth(), "egg tier 5 health");
        helper.succeed();
    }

    /** Enough growth points take a tier 1 dragon to tier 2 at full health, and it becomes persistent. */
    @GameTest(template = ARENA)
    public static void growthLevelsUp(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
        dragon.setNoAi(true);
        dragon.setTier(1, true);
        dragon.hurt(helper.getLevel().damageSources().generic(), 50.0F);
        int needed = Config.pointsToLeaveTier(1);

        dragon.addGrowth(needed - 1);
        helper.assertTrue(dragon.getTier() == 1, "one point short should stay tier 1");
        helper.assertTrue(dragon.getGrowthPoints() == needed - 1, "growth points should be " + (needed - 1) + ", are " + dragon.getGrowthPoints());
        helper.assertTrue(dragon.hasRoomFor(2), "arena should have room for tier 2 at " + dragon.position());
        dragon.addGrowth(1);
        helper.assertTrue(dragon.getTier() == 2, "dragon should have grown to tier 2, is " + dragon.getTier());
        assertClose(helper, DragonTier.DRAKE.health, dragon.getHealth(), "grown dragon heals to tier 2 max");
        helper.assertTrue(dragon.hasGrown() && !dragon.removeWhenFarAway(1000.0), "grown dragons should not despawn");
        helper.succeed();
    }

    /** Kills feed growth: killing a pig gives points equal to its max health. */
    @GameTest(template = ARENA)
    public static void killsGiveGrowth(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), new BlockPos(3, 2, 7));
        dragon.setNoAi(true);
        dragon.setTier(1, true);
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(7, 2, 7));
        int expected = (int) Math.ceil(pig.getMaxHealth());
        pig.hurt(dragon.damageSources().mobAttack(dragon), 1000.0F);
        helper.assertTrue(!pig.isAlive(), "pig should be dead");
        helper.assertTrue(dragon.getGrowthPoints() == expected, "kill should give " + expected + " growth, got " + dragon.getGrowthPoints());
        helper.succeed();
    }

    /**
     * Fire goes where the head points: a pig straight ahead burns, while a pig off to the side stays untouched even
     * though it is the dragon's target and well within the breath's length (the bug where unseen mobs still burned).
     */
    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void fireBreathBurnsOnlyWhatItFaces(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), new BlockPos(2, 2, 7));
        dragon.setNoAi(true);
        dragon.setTier(1, true);
        Pig ahead = helper.spawn(EntityType.PIG, new BlockPos(11, 2, 7));
        Pig aside = helper.spawn(EntityType.PIG, new BlockPos(7, 2, 13));
        ahead.setNoAi(true);
        aside.setNoAi(true);
        // head points +X and down at the pig ahead
        dragon.setYRot(-90.0F);
        dragon.setYHeadRot(-90.0F);
        dragon.yBodyRot = -90.0F;
        Vec3 toAhead = ahead.getBoundingBox().getCenter().subtract(dragon.getBreath().mouthPosition());
        dragon.setXRot((float) -Math.toDegrees(Math.atan2(toAhead.y, toAhead.horizontalDistance())));
        helper.assertTrue(dragon.getBreath().isFacing(ahead), "the dragon should be facing the pig ahead");
        helper.assertTrue(!dragon.getBreath().isFacing(aside), "the dragon should not be facing the pig aside");
        double asideDistance = aside.position().distanceTo(dragon.getBreath().mouthPosition());
        helper.assertTrue(asideDistance < dragon.getBreath().length(), "the pig aside should be within the breath's length");

        dragon.setTarget(aside); // targeting the pig aside must not bend the fire toward it
        float aheadHealth = ahead.getHealth();
        float asideHealth = aside.getHealth();
        dragon.getBreath().start();
        helper.assertTrue(dragon.isBreathing(), "dragon should be breathing");
        helper.runAfterDelay(DragonFireBreath.FRONT_TICKS + 2L * DragonFireBreath.DAMAGE_INTERVAL, () -> {
            helper.assertTrue(ahead.getHealth() < aheadHealth || !ahead.isAlive(), "the pig ahead should be burned");
            helper.assertTrue(ahead.isOnFire() || !ahead.isAlive(), "the pig ahead should be on fire");
            helper.assertTrue(aside.getHealth() == asideHealth && !aside.isOnFire(),
                    "the pig aside should not be touched by fire the dragon isn't pointing at");
            helper.succeed();
        });
    }

    /**
     * A dragon can point its fire at prey below it: standing, at a pig close in under its snout, and hovering, at a pig
     * on the ground ahead. Both need the head tilted well past vanilla's 30-40 degree limit.
     */
    @GameTest(template = ARENA)
    public static void headTurnsDownToFacePreyBelow(GameTestHelper helper) {
        DragonEntity standing = helper.spawn(ModEntities.DRAGON.get(), new BlockPos(3, 2, 3));
        DragonEntity hovering = helper.spawn(ModEntities.DRAGON.get(), new BlockPos(2, 6, 11));
        Pig underSnout = helper.spawn(EntityType.PIG, new BlockPos(11, 2, 3));
        Pig onGround = helper.spawn(EntityType.PIG, new BlockPos(12, 2, 11));
        for (DragonEntity dragon : new DragonEntity[] {standing, hovering}) {
            dragon.setNoAi(true);
            dragon.setNoGravity(true);
            dragon.setTier(3, true);
            dragon.setYRot(-90.0F);
            dragon.setYHeadRot(-90.0F);
            dragon.yBodyRot = -90.0F;
            dragon.setXRot(0.0F);
        }
        underSnout.setNoAi(true);
        onGround.setNoAi(true);
        helper.assertTrue(!standing.getBreath().isFacing(underSnout) && !hovering.getBreath().isFacing(onGround),
                "with level heads, neither dragon should be facing its pig yet");
        for (int i = 0; i < 20; i++) {
            standing.getLookControl().setLookAt(underSnout, 30.0F, DragonEntity.MAX_HEAD_PITCH);
            standing.getLookControl().tick();
            hovering.getLookControl().setLookAt(onGround, 30.0F, DragonEntity.MAX_HEAD_PITCH);
            hovering.getLookControl().tick();
        }
        helper.assertTrue(standing.getXRot() > 40.0F, "the standing dragon should look steeply down, got " + standing.getXRot());
        helper.assertTrue(hovering.getXRot() > 40.0F, "the hovering dragon should look steeply down, got " + hovering.getXRot());
        helper.assertTrue(standing.getBreath().isFacing(underSnout), "the standing dragon should face the pig under its snout");
        helper.assertTrue(hovering.getBreath().isFacing(onGround), "the hovering dragon should face the pig below it");
        helper.assertTrue(!standing.getBreath().isFacing(onGround) && !hovering.getBreath().isFacing(underSnout),
                "each dragon should only face its own pig");
        helper.succeed();
    }

    /**
     * The procedural tail never jumps: over 6000 ticks of standing, walking, turning, flying, hovering, climbing and
     * diving (long enough for the phase to wrap), each frame continues exactly where the last one ended, no segment
     * moves more than 12 degrees in a tick, and the tail really moves.
     */
    @GameTest(template = ARENA)
    public static void tailMotionIsContinuous(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
        dragon.setNoAi(true);
        dragon.setTier(3, true);
        DragonTailMotion tail = dragon.getTailMotion();
        Vec3 start = dragon.position();
        int n = DragonTailMotion.SEGMENTS;
        float[] prevYaw = new float[n];
        float[] prevLift = new float[n];
        float maxStep = 0.0F;
        float maxYaw = 0.0F;
        float bodyYaw = 0.0F;
        for (int t = 0; t < 6000; t++) {
            int stage = (t / 500) % 4; // stand, walk, fly, hover
            dragon.setFlying(stage >= 2);
            dragon.walkAnimation.setSpeed(stage == 1 ? 0.5F + 0.3F * Mth.sin(t * 0.05F) : 0.0F);
            float turnRate = stage == 0 ? 0.0F : 10.0F * Mth.sin(t * 0.03F);
            dragon.yBodyRotO = bodyYaw;
            bodyYaw += turnRate;
            dragon.yBodyRot = bodyYaw;
            double speed = stage == 2 ? 0.5 : stage == 1 ? 0.15 : 0.0;
            double climb = stage >= 2 ? 0.3 * Mth.sin(t * 0.02F) : 0.0;
            dragon.xo = start.x;
            dragon.yo = start.y;
            dragon.zo = start.z;
            dragon.setPosRaw(start.x + speed, start.y + climb, start.z);
            tail.tick(dragon);
            for (int i = 0; i < n; i++) {
                float yaw = tail.segmentYaw(i, 1.0F);
                float lift = tail.segmentLift(i, 1.0F);
                helper.assertTrue(Float.isFinite(yaw) && Float.isFinite(lift), "tail angle is not finite at tick " + t);
                if (t > 0) {
                    // the start of this tick's interpolation must equal the end of the last one (no frame-to-frame jump)
                    helper.assertTrue(Math.abs(tail.segmentYaw(i, 0.0F) - prevYaw[i]) < 0.05F
                            && Math.abs(tail.segmentLift(i, 0.0F) - prevLift[i]) < 0.05F,
                            "tail segment " + i + " jumps at tick " + t);
                    maxStep = Math.max(maxStep, Math.max(Math.abs(yaw - prevYaw[i]), Math.abs(lift - prevLift[i])));
                }
                maxYaw = Math.max(maxYaw, Math.abs(yaw));
                prevYaw[i] = yaw;
                prevLift[i] = lift;
            }
        }
        dragon.setPosRaw(start.x, start.y, start.z);
        helper.assertTrue(maxStep < 12.0F, "tail moved " + maxStep + " degrees in one tick");
        helper.assertTrue(maxYaw > 5.0F, "tail barely moves: max " + maxYaw + " degrees");
        helper.succeed();
    }

    /** The flame front travels out of the mouth: the burning reach starts near zero and grows to the full length. */
    @GameTest(template = ARENA)
    public static void breathFrontTravels(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
        dragon.setNoAi(true);
        dragon.setTier(2, true);
        DragonFireBreath breath = dragon.getBreath();
        breath.start();
        double length = breath.length();
        helper.assertTrue(Math.abs(length - DragonTier.DRAKE.breathLength) < EPSILON, "tier 2 breath length should be "
                + DragonTier.DRAKE.breathLength + ", is " + length);
        double last = breath.reach();
        helper.assertTrue(last < length * 0.1, "the flame front should start at the mouth, reach is " + last);
        for (int t = 1; t <= DragonFireBreath.FRONT_TICKS + 4; t++) {
            breath.tick();
            double reach = breath.reach();
            helper.assertTrue(reach >= last && reach <= length + EPSILON, "reach should grow to the length, tick " + t + ": " + reach);
            last = reach;
        }
        helper.assertTrue(Math.abs(last - length) < EPSILON, "the flame front should reach the full length, is " + last);
        breath.stop();
        helper.succeed();
    }

    /**
     * The drawn fire stream flows away from the mouth (every flame moves further out each tick, positions stay finite)
     * and burns out completely within a flame's lifetime after the breath stops.
     */
    @GameTest(template = ARENA)
    public static void flameStreamFlowsAndDies(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
        dragon.setNoAi(true);
        dragon.setTier(3, true);
        DragonFlameStream stream = dragon.getFlameStream();
        dragon.setBreathing(true);
        Vec3 mouth = dragon.getBreath().mouthPosition();
        for (int t = 0; t < 30; t++) {
            stream.tick(dragon);
            float before = stream.renderTime(0.0F);
            float after = stream.renderTime(1.0F);
            for (int i = 0; i < stream.capacity(); i++) {
                if (!stream.isAlive(i, before) || !stream.isAlive(i, after)) {
                    continue;
                }
                Vec3 a = stream.position(i, before);
                Vec3 b = stream.position(i, after);
                helper.assertTrue(Double.isFinite(b.x) && Double.isFinite(b.y) && Double.isFinite(b.z), "flame position is not finite");
                helper.assertTrue(b.distanceTo(mouth) > a.distanceTo(mouth), "flame " + i + " should move away from the mouth");
                helper.assertTrue(stream.radius(i, after) <= stream.streamLength(i), "flame is too wide");
            }
        }
        helper.assertTrue(stream.hasLivePuffs(stream.renderTime(1.0F)), "there should be fire while breathing");
        dragon.setBreathing(false);
        for (int t = 0; t <= Math.ceil(DragonFlameStream.MAX_LIFETIME); t++) {
            stream.tick(dragon);
        }
        helper.assertTrue(!stream.hasLivePuffs(stream.renderTime(1.0F)), "the fire should burn out after the breath stops");
        helper.succeed();
    }

    /** A dragon roars when it spots a player, and doesn't roar again straight away when it re-targets them. */
    @GameTest(template = ARENA)
    public static void roarsWhenItSpotsAPlayer(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
        dragon.setNoAi(true);
        helper.assertTrue(dragon.getRoarCooldown() == 0, "a new dragon should be ready to roar");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        dragon.setTarget(player);
        helper.assertTrue(dragon.getRoarCooldown() == DragonEntity.ROAR_COOLDOWN, "spotting a player should make the dragon roar");
        dragon.tick();
        int cooling = dragon.getRoarCooldown();
        dragon.setTarget(null);
        dragon.setTarget(player);
        helper.assertTrue(dragon.getRoarCooldown() == cooling, "the dragon shouldn't roar again while its roar cools down");
        helper.succeed();
    }

    /**
     * A dragon never roars and breathes fire at once (the roar rears its head back, which would throw the fire off
     * where it is looking): no roar starts mid-breath, no breath starts mid-roar, and a forced roar (growing up) ends
     * the breath.
     */
    @GameTest(template = ARENA)
    public static void noRoaringWhileBreathing(GameTestHelper helper) {
        DragonEntity dragon = helper.spawn(ModEntities.DRAGON.get(), CENTER);
        dragon.setNoAi(true);
        dragon.setTier(2, true);
        dragon.getBreath().start();
        dragon.roar(false);
        helper.assertTrue(dragon.isBreathing() && !dragon.isRoaring() && dragon.getRoarCooldown() == 0,
                "a dragon shouldn't roar in the middle of a breath");
        dragon.roar(true);
        helper.assertTrue(dragon.isRoaring() && !dragon.isBreathing(), "a forced roar should end the breath");

        DragonEntity other = helper.spawn(ModEntities.DRAGON.get(), new BlockPos(3, 2, 3));
        other.setNoAi(true);
        other.setTier(2, true);
        helper.assertTrue(other.getBreath().isReady(), "a fresh dragon should be ready to breathe");
        other.roar(false);
        helper.assertTrue(other.isRoaring() && !other.getBreath().isReady(), "a dragon shouldn't breathe while it is roaring");
        helper.runAfterDelay(DragonEntity.ROAR_TICKS + 1, () -> {
            helper.assertTrue(!other.isRoaring() && other.getBreath().isReady(),
                    "the dragon should be able to breathe again once its roar is over (" + DragonEntity.ROAR_TICKS + " ticks)");
            helper.succeed();
        });
    }

    /**
     * The roar is turned down: for every tier its volume is above 0 and below 1 (so Minecraft never plays it at full
     * blast), bigger dragons are a little louder, and it follows the roarVolume config.
     */
    @GameTest(template = ARENA)
    public static void roarVolumeIsTurnedDown(GameTestHelper helper) {
        float last = 0.0F;
        for (DragonTier tier : DragonTier.values()) {
            float volume = DragonEntity.roarVolume(tier.level);
            helper.assertTrue(volume > 0.0F && volume < 1.0F, "tier " + tier.level + " roar volume should be between 0 and 1, is " + volume);
            helper.assertTrue(volume > last, "tier " + tier.level + " should roar a little louder than the tier below");
            double expected = Config.ROAR_VOLUME.get() * (0.8 + 0.1 * tier.level);
            assertClose(helper, expected, volume, "tier " + tier.level + " roar volume");
            last = volume;
        }
        helper.assertTrue(Math.abs(ModSounds.DRAGON_ROAR.get().getRange(0.5F) - ModSounds.ROAR_RANGE) < EPSILON,
                "a quiet roar should still be heard " + ModSounds.ROAR_RANGE + " blocks away");
        helper.succeed();
    }

    private static void assertClose(GameTestHelper helper, double expected, double actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < EPSILON, what + ": expected " + expected + " but was " + actual);
    }
}
